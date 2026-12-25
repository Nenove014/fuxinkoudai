package com.fengshao.school.i18n

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.fengshao.school.data.log.AppLog as Log
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream

/**
 * 随 APK 内置的 ML Kit 离线翻译模型（中英 / 中泰）。
 *
 * ML Kit 把模型放在 noBackupFilesDir/com.google.mlkit.translate.models/<model>/。
 * 这里在切换语言时把 assets 里的原始模型包（gvt1 下载的 zip）解压到对应目录，
 * 之后 ML Kit 的 downloadModelIfNeeded() 直接命中本地模型，无需联网。
 */
object ModelBundler {
    private const val TAG = "ModelBundler"
    private const val MODELS_DIR = "com.google.mlkit.translate.models"
    private const val ASSET_DIR = "i18n/models"
    private const val BUFFER = 64 * 1024

    // ML Kit 运行时需要的模型目录名，以及完整性标记文件（相对模型目录）
    private val MODELS = linkedMapOf(
        "en_zh" to "translate_zhen/translation_model.pb",
        "en_th" to "translate_then/translation_model.pb",
    )

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()

    private var app: Context? = null
    private var ready = false
    private var running = false
    private val waiters = ArrayList<(Boolean) -> Unit>()

    private fun modelsDir(context: Context) = File(context.noBackupFilesDir, MODELS_DIR)

    private fun modelReady(dir: File, model: String): Boolean {
        val marker = MODELS[model] ?: return false
        return File(dir, "$model/$marker").isFile
    }

    private fun allReady(dir: File): Boolean = MODELS.keys.all { modelReady(dir, it) }

    /**
     * 确保内置模型已释放到本地目录；完成后在主线程回调（参数 true=模型就绪）。
     * 这里只解压 APK 内置的模型包，不做任何联网下载。
     */
    fun ensure(context: Context, onReady: (Boolean) -> Unit) {
        val ctx = context.applicationContext
        app = ctx
        if (ready || allReady(modelsDir(ctx))) {
            ready = true
            onReady(true)
            return
        }
        waiters.add(onReady)
        if (running) return
        running = true
        worker.execute {
            val ok = runCatching { extractMissing(ctx) }
                .onFailure { Log.w(TAG, "extract bundled models failed: ${it.message}") }
                .isSuccess
            handler.post {
                running = false
                ready = ok
                val callbacks = ArrayList(waiters)
                waiters.clear()
                callbacks.forEach { it(ok) }
            }
        }
    }

    private fun extractMissing(ctx: Context) {
        val dir = modelsDir(ctx)
        dir.mkdirs()
        var extracted = 0
        for ((model, marker) in MODELS) {
            if (modelReady(dir, model)) continue
            val dest = File(dir, model)
            // 目标目录若是上次下载/解压的半成品，清掉重来
            if (dest.exists()) dest.deleteRecursively()
            val staging = File(dir, ".staging_$model")
            staging.deleteRecursively()
            staging.mkdirs()
            try {
                ZipInputStream(BufferedInputStream(ctx.assets.open("$ASSET_DIR/$model.zip"), BUFFER)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        val slash = name.indexOf('/')
                        if (slash >= 0 && !entry.isDirectory) {
                            val rel = name.substring(slash + 1)
                            if (rel.isNotEmpty()) {
                                val out = File(staging, rel)
                                // 防 zip 路径穿越
                                if (out.canonicalPath.startsWith(staging.canonicalPath + File.separator)) {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos -> zis.copyTo(fos, BUFFER) }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                if (!staging.renameTo(dest)) {
                    staging.copyRecursively(dest, overwrite = true)
                }
            } finally {
                if (staging.exists()) staging.deleteRecursively()
            }
            if (!File(dest, marker).isFile) {
                throw IllegalStateException("bundled model incomplete: $model")
            }
            extracted++
        }
        Log.i(TAG, "bundled models ready, extracted=$extracted")
    }
}
