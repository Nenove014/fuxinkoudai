package com.fengshao.school.i18n

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import com.fengshao.school.data.log.AppLog as Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

/**
 * 动态内容翻译（课程名、教师备注、学习通通知正文等运行时中文字符串）。
 *
 * 使用端侧 ML Kit 离线翻译（英文/泰语），不需要在 App 里放任何 API key。
 * 结果按语言+原文持久化缓存，切换语言后可复用；模型未下载完成前先显示原文，完成后自动刷新。
 *
 * 性能要点：
 * - 短句合批翻译（一次调用翻译多句），显著减少模型调用次数；
 * - 最多 4 路并发，长通知与短标签同时推进；
 * - 每段文本各自持有 Compose 状态，翻译完成只刷新用到该文本的 Text，不再整页重组；
 * - 缓存合并批量落盘，避免每翻一句就整份 SharedPreferences 写一次。
 */
object DynamicTranslator {
    private const val TAG = "DynamicTranslator"
    private const val PREFS = "dynamic_translation_cache"
    private const val MAX_PARALLEL = 4
    private const val BATCH_MAX_ITEMS = 8
    private const val BATCH_MAX_CHARS = 320
    private const val BATCH_MAX_ITEM_CHARS = 60
    private val CJK = Regex("[\\u4e00-\\u9fff]")

    private val versionState = MutableStateFlow(0)
    val version: MutableStateFlow<Int> get() = versionState
    private val translatingState = MutableStateFlow(false)
    val translating: MutableStateFlow<Boolean> get() = translatingState

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var targetLang: String? = null
    private var translator: Translator? = null
    private var modelReady = false
    private var modelFailed = false
    private var preparing = false
    private var inFlight = 0
    private val pending = LinkedHashSet<String>()
    // 批量结果行数对不上时退回单句翻译的文本，避免反复合批
    private val retrySingle = HashSet<String>()
    private val failed = HashSet<String>()
    private val cache = HashMap<String, String>()
    // 每个待翻译文本各自持有状态：只通知用到该文本的 Text 重组
    private val textStates = HashMap<String, MutableState<String?>>()

    // 缓存合并批量落盘（独立后台线程 + 400ms 去抖）
    private val persistLock = Any()
    private val persistBatch = LinkedHashMap<String, String>()
    private val persistThread = HandlerThread("i18n-persist").apply { start() }
    private val persistHandler = Handler(persistThread.looper)
    private val persistRunnable = Runnable {
        val batch: Map<String, String>
        synchronized(persistLock) {
            if (persistBatch.isEmpty()) return@Runnable
            batch = LinkedHashMap(persistBatch)
            persistBatch.clear()
        }
        runCatching {
            val edit = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            batch.forEach { (k, v) -> edit.putString(k, v) }
            edit.apply()
        }
    }

    fun init(context: Context) {
        app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.all.forEach { (k, v) ->
            if (k.contains('\u0001') && v is String) cache[k] = v
        }
    }

    /** 语言切换 / 页面重建后调用，重新判定目标语言并准备端侧模型。 */
    fun refresh(context: Context) {
        if (!::app.isInitialized) init(context)
        val lang = detectTargetLang(context)
        if (lang == targetLang && (lang == null || translator != null || preparing)) return
        targetLang = lang
        preparing = false
        runCatching { translator?.close() }
        translator = null
        modelReady = false
        modelFailed = false
        inFlight = 0
        failed.clear()
        retrySingle.clear()
        pending.clear()
        textStates.clear()
        if (lang == null) {
            translatingState.value = false
            bumpVersion()
            return
        }
        translatingState.value = true
        preparing = true
        // 模型随 APK 内置：只用本地模型包，解压失败也不触发任何联网下载
        ModelBundler.ensure(app) { ok ->
            if (targetLang != lang) return@ensure
            preparing = false
            if (ok) prepareModel(lang)
            else {
                Log.w(TAG, "bundled translate models unavailable, keep original text")
                modelFailed = true
                pending.clear()
                translatingState.value = false
            }
        }
    }

    private fun prepareModel(lang: String) {
        val builder = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.CHINESE)
            .setTargetLanguage(if (lang == "en") TranslateLanguage.ENGLISH else TranslateLanguage.THAI)
        val t = Translation.getClient(builder.build())
        translator = t
        translatingState.value = true
        t.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                if (targetLang == lang) {
                    modelReady = true
                    bumpVersion()
                    updateTranslating()
                    pump()
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "translate model download failed: ${e.message}")
                if (targetLang == lang) {
                    modelFailed = true
                    pending.clear()
                    updateTranslating()
                }
            }
    }

    private fun updateTranslating() {
        translatingState.value = translator != null && !modelFailed &&
            (!modelReady || inFlight > 0 || pending.isNotEmpty())
    }

    private fun detectTargetLang(context: Context): String? {
        // 优先看应用内语言设置，避免 Activity 重建时序导致旧语言残留
        val saved = AppLocale.currentTag(context)
        if (saved == "zh") return null
        if (saved == "en" || saved == "th") return saved
        val resLang = context.resources.configuration.locales[0].language
        val lang = if (resLang == "en" || resLang == "th") resLang else Locale.getDefault().language
        return if (lang == "en" || lang == "th") lang else null
    }

    /**
     * Compose 用取词入口：命中缓存直接返回；未命中时只订阅该文本自己的翻译状态，
     * 翻译完成后仅这一段文本重组。
     */
    @Composable
    fun displayState(text: String): String {
        if (!::app.isInitialized) return text
        val lang = targetLang ?: return text
        if (!CJK.containsMatchIn(text)) return text
        val key = "$lang\u0001$text"
        cache[key]?.let { return it }
        val state = remember(key) { stateFor(key) }
        val translated = state.value
        if (translated != null) return translated
        enqueue(text)
        return text
    }

    /** 取显示文案（非 Compose 场景）：中文环境下原样返回；英/泰环境先查缓存，未命中则排队翻译。 */
    fun display(text: String): String {
        if (!::app.isInitialized) return text
        val lang = targetLang ?: return text
        if (!CJK.containsMatchIn(text)) return text
        val key = "$lang\u0001$text"
        cache[key]?.let { return it }
        enqueue(text)
        return text
    }

    private fun stateFor(key: String): MutableState<String?> =
        textStates.getOrPut(key) { mutableStateOf(cache[key]) }

    private fun enqueue(text: String) {
        if (modelFailed || text in failed) return
        if (pending.add(text)) {
            updateTranslating()
            pump()
        }
    }

    private fun pump() {
        if (!modelReady) return
        val lang = targetLang ?: return
        val t = translator ?: return
        while (inFlight < MAX_PARALLEL) {
            val batch = takeBatch() ?: break
            inFlight++
            val single = batch.size == 1
            val joined = batch.joinToString("\n")
            t.translate(joined).addOnCompleteListener { task ->
                inFlight = (inFlight - 1).coerceAtLeast(0)
                if (task.isSuccessful) {
                    val result = task.result
                    if (!result.isNullOrBlank() && targetLang == lang) {
                        if (single) {
                            publish(lang, batch[0], result.trim())
                        } else {
                            val parts = result.split("\n")
                            if (parts.size == batch.size) {
                                batch.forEachIndexed { i, src ->
                                    val piece = parts[i].trim()
                                    if (piece.isNotBlank()) publish(lang, src, piece)
                                }
                            } else {
                                // 合批结果行数对不上：退回逐句翻译，保证每句都能拿到结果
                                batch.forEach { src ->
                                    if (retrySingle.add(src)) pending.add(src)
                                }
                            }
                        }
                    } else if (single) {
                        failed.add(batch[0])
                    }
                } else {
                    batch.forEach { failed.add(it) }
                    Log.w(TAG, "translate failed: ${task.exception?.message}")
                }
                updateTranslating()
                pump()
            }
        }
        updateTranslating()
    }

    /**
     * 取一批待翻译文本：短标签（按钮/小标题）优先，单行且较短的句子合并成一批，
     * 长文本与含换行的正文单独翻译。
     */
    private fun takeBatch(): List<String>? {
        val first = pending.firstOrNull { it.length <= 12 } ?: pending.firstOrNull() ?: return null
        pending.remove(first)
        if (first in retrySingle || first.length > BATCH_MAX_ITEM_CHARS || '\n' in first) {
            return listOf(first)
        }
        val batch = ArrayList<String>(BATCH_MAX_ITEMS)
        batch.add(first)
        var total = first.length
        val iter = pending.iterator()
        while (iter.hasNext() && batch.size < BATCH_MAX_ITEMS) {
            val s = iter.next()
            if (s in retrySingle || s.length > BATCH_MAX_ITEM_CHARS || '\n' in s) continue
            if (total + s.length > BATCH_MAX_CHARS) continue
            batch.add(s)
            total += s.length
            iter.remove()
        }
        return batch
    }

    private fun publish(lang: String, source: String, result: String) {
        if (result.isBlank()) return
        val key = "$lang\u0001$source"
        cache[key] = result
        textStates[key]?.value = result
        persistAsync(key, result)
    }

    private fun persistAsync(key: String, value: String) {
        synchronized(persistLock) { persistBatch[key] = value }
        persistHandler.removeCallbacks(persistRunnable)
        persistHandler.postDelayed(persistRunnable, 400)
    }

    private fun bumpVersion() {
        versionState.value = versionState.value + 1
    }
}
