package com.fengshao.school.data.pay

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.fengshao.school.data.log.AppLog as Log

/** 支付完成后把本 App 拉回前台（优先 startActivity，失败时退回 moveTaskToFront）。 */
object BringToForeground {

    private const val TAG = "BringToForeground"

    /**
     * @param activity 任意一个本 App 的 Activity（用它拿 packageManager / 发 PendingIntent）
     * @return true=已发起拉回动作（不代表一定成功，取决于 ROM 策略）
     */
    fun bring(activity: android.app.Activity, targetClass: Class<*>): Boolean {
        val ctx = activity.applicationContext
        val comp = ComponentName(ctx.packageName, targetClass.name)
        return runCatching {
            val intent = Intent().apply {
                setComponent(comp)
                // 复用已存在的实例，把它提到栈顶，不要新建一个页面
                addFlags(
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NEW_TASK
                )
            }
            if (Build.VERSION.SDK_INT >= 29) {
                android.app.PendingIntent.getActivity(
                    ctx, 0x5A01, intent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                        android.app.PendingIntent.FLAG_IMMUTABLE,
                ).send()
            } else {
                ctx.startActivity(intent)
            }
            true
        }.getOrElse { e ->
            Log.w(TAG, "startActivity 拉回失败(${e.message})，尝试 moveTaskToFront")
            bringByTaskMove(ctx)
        }
    }

    /** 兜底：直接把自己的 task 提到前台（需 REORDER_TASKS） */
    private fun bringByTaskMove(ctx: Context): Boolean = runCatching {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        // runningAppTasks 只返回本 App 自己的任务，取第一个可见的即可
        am.appTasks.firstOrNull()?.let { it.moveToFront(); true } ?: false
    }.getOrElse { e ->
        Log.w(TAG, "moveTaskToFront 也失败(${e.message})，请用户手动切回")
        false
    }
}
