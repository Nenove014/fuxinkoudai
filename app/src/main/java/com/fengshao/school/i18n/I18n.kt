package com.fengshao.school.i18n

import android.content.Context
import androidx.annotation.StringRes

/**
 * 轻量取词：按资源 id 取中文文案（仅保留简体中文资源）。
 */
object I18n {
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
    }

    /** Activity 重建后更新上下文 */
    fun updateContext(context: Context) {
        app = context.applicationContext
    }

    fun t(@StringRes id: Int): String =
        if (::app.isInitialized) app.getString(id) else ""

    /**
     * 内联取词：仅简体中文。
     * 三参签名中的 en / th 为历史多语言占位参数（调用点保持原样，勿改/勿删），当前只返回 zh。
     */
    @Suppress("UNUSED_PARAMETER")
    fun tri(zh: String, en: String, th: String): String = zh

    fun currentLang(): String = "zh"

    /** 人名显示：仅中文环境，原样返回 */
    fun personName(raw: String): String = raw.trim()
}
