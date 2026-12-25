package com.fengshao.school.i18n

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.LocaleList

/**
 * 应用内语言切换：
 * - 选中语言（""跟随系统 / zh / en / th）写入 SharedPreferences，作为唯一事实来源；
 * - attachBaseContext 按保存值包装本地化 Configuration，并 recreate 当前 Activity 立即生效；
 * - 跟随系统时沿用系统 Configuration（含系统 per-app language）。
 */
object AppLocale {
    private const val PREFS = "app_settings"
    private const val KEY = "app_language"

    fun currentTag(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
    }

    fun set(context: Context, tag: String?) {
        val value = tag?.trim()?.substringBefore('-')?.lowercase().orEmpty()
        val activity = findActivity(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, value).commit()
        activity?.recreate()
    }

    fun wrap(base: Context): Context {
        val tag = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        val config = Configuration(base.resources.configuration)
        val locales = localesFor(base, tag)
        config.setLocales(locales)
        return base.createConfigurationContext(config)
    }

    fun localized(context: Context): Context {
        val tag = currentTag(context)
        val config = Configuration(context.resources.configuration)
        config.setLocales(localesFor(context, tag))
        return context.createConfigurationContext(config)
    }

    private fun localesFor(context: Context, tag: String): LocaleList =
        if (tag.isBlank()) context.resources.configuration.locales
        else LocaleList.forLanguageTags(tag)

    private fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}
