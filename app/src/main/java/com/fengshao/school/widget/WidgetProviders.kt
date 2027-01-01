package com.fengshao.school.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.fengshao.school.data.log.AppLog as Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 桌面 Widget Provider 基类。
 * 2×2 = 核心信息；4×2 = 核心信息 + 今日课程概览（同一次数据计算，两种版式）。
 */
abstract class BaseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshInBackground(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        refreshInBackground(context)
    }

    override fun onEnabled(context: Context) {
        refreshInBackground(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WidgetAlarm.ACTION_TICK || intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED || intent.action == Intent.ACTION_DATE_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            refreshInBackground(context)
        } else {
            super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) {
        // 只有所有类型的小组件都不在了才撤掉共享闹钟，避免移除单个 2×2/4×2 误停其它小组件刷新
        if (!anyBound(context)) WidgetAlarm.cancel(context)
    }

    private fun refreshInBackground(context: Context) {
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // 小组件刷新异常绝不能外抛（会在开机/分钟级 TICK 上崩循环），失败静默放弃本轮
                runCatching { WidgetUpdater.updateAll(context.applicationContext) }
                    .onFailure { Log.w("WidgetProviders", "widget refresh failed", it) }
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        /** 当前桌面上是否有任何本 App 的 Widget（含全部 provider） */
        fun anyBound(context: Context): Boolean =
            listOf(
                Widget2x2Provider::class.java,
                Widget4x2Provider::class.java,
                GraduationWidgetProvider::class.java,
                BirthdayWidgetProvider::class.java,
                PickupWidgetProvider::class.java,
                ElecWidgetProvider::class.java,
                MoralWidgetProvider::class.java,
                DouyinWidgetProvider::class.java,
                DoubaoWidgetProvider::class.java,
                InsightWidgetProvider::class.java,
                WasherWidgetProvider::class.java,
            ).any { cls ->
                AppWidgetManager.getInstance(context)
                    ?.getAppWidgetIds(ComponentName(context, cls))?.isNotEmpty() == true
            }
    }
}

/** 2×2：小尺寸核心 Widget */
class Widget2x2Provider : BaseWidgetProvider()

/** 4×2：信息增强 Widget（核心信息 + 今日课程概览） */
class Widget4x2Provider : BaseWidgetProvider()
