package com.fengshao.school.data.guard

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 开发者模式运行时开关（默认关闭；一个安装包内切换，不需要重新编译/安装）。
 *
 * 在「我的 → 其他 → 关于福信通」连续点「版本」8 下切换开关；开关是 Compose 状态，
 * 切换后依赖它的界面自动热切换，无需重装。开关状态持久化在 SharedPreferences。
 */
object FullMode {
    private const val PREFS = "full_mode"
    private const val KEY_ENABLED = "enabled"

    @Volatile
    private var appCtx: Context? = null

    /** 满血版开关（Compose 状态：切换后读它的界面自动重组） */
    var enabled by mutableStateOf(false)
        private set

    fun init(context: Context) {
        val app = context.applicationContext
        appCtx = app
        enabled = runCatching {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
        }.getOrDefault(false)
    }

    fun setFullMode(on: Boolean) {
        enabled = on
        appCtx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean(KEY_ENABLED, on)?.apply()
    }

    /** 当前界面是否按满血版展示：只认运行时开关（默认残血版） */
    fun isFullMode(): Boolean = enabled
}
