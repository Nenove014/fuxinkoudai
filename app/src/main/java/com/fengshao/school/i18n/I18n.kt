package com.fengshao.school.i18n

import android.content.Context
import androidx.annotation.StringRes

/**
 * 轻量多语言取词：按资源 id 取当前应用语言的文案。
 * 语言资源在 res/values、values-en、values-th；切换语言由 AppCompatDelegate 触发 Activity 重建。
 */
object I18n {
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
    }

    /** 语言切换 / Activity 重建后更新为本地化后的 Context */
    fun updateContext(context: Context) {
        app = AppLocale.localized(context.applicationContext)
    }

    fun t(@StringRes id: Int): String =
        if (::app.isInitialized) app.getString(id) else ""

    /** 当前应用语言：zh / en / th（优先读应用内保存值，跟随系统时取系统语言） */
    private fun langCode(): String {
        if (!::app.isInitialized) return "zh"
        val tag = AppLocale.currentTag(app)
        val code = if (tag.isNotBlank()) tag else app.resources.configuration.locales[0].language
        return when {
            code.startsWith("en") -> "en"
            code.startsWith("th") -> "th"
            else -> "zh"
        }
    }

    /**
     * 三语内联取词：小组件 / 通知等没有 Activity 资源上下文的场景使用。
     * 语言由 Application 初始化后的上下文决定，切换语言后下次刷新即生效。
     */
    fun tri(zh: String, en: String, th: String): String = when (langCode()) {
        "en" -> en
        "th" -> th
        else -> zh
    }

    fun currentLang(): String = langCode()

    private val CJK = Regex("[\\u4e00-\\u9fff]")
    private val pinyin by lazy {
        runCatching { android.icu.text.Transliterator.getInstance("Han-Latin") }.getOrNull()
    }

    /**
     * 人名显示：中文环境原样返回；英/泰环境用 ICU 拼音转写（去声调）。
     * 不交给机器翻译：短人名会被译慢、缓存等待，甚至出现重复字。
     */
    fun personName(raw: String): String {
        val name = raw.trim()
        if (name.isEmpty() || !CJK.containsMatchIn(name)) return name
        if (langCode() == "zh") return name
        if (android.os.Build.VERSION.SDK_INT < 29) return name
        val latin = runCatching { pinyin?.transliterate(name) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return name
        val plain = java.text.Normalizer.normalize(latin, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return plain.replace("-", " ").replace(Regex("\\s+"), " ").trim()
    }
}
