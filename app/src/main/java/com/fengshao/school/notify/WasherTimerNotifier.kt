package com.fengshao.school.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fengshao.school.MainActivity
import com.fengshao.school.R
import com.fengshao.school.data.log.AppLog as Log
import com.fengshao.school.data.local.WasherStore
import com.fengshao.school.i18n.I18n

/**
 * 洗衣机洗涤进行中的常驻倒计时通知。
 *
 * 用 timer 类别 + 倒计时秒表（chronometer countDown），系统状态栏/灵动岛
 * （HyperOS 焦点区）会像时钟倒计时一样显示剩余时间；通知栏里带进度条。
 * 与「洗完提醒」分渠道，用户可单独关。
 *
 * 注意：系统秒表到 0 之后不会停住，会继续往下走成负数，
 * 所以到点必须撤通知——倒计时结束清一次，另用闹钟兜底（进程被杀也能撤）。
 */
object WasherTimerNotifier {

    private const val CHANNEL_ID = "washer_timer"
    private const val NOTIFY_ID = 0x7A5D
    private const val RC_ALARM = 7401
    private const val ACTION_ALARM = "com.fengshao.school.WASHER_TIMER_END"

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            I18n.tri("洗衣进行中", "Washing in progress", "กำลังซักผ้า"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = I18n.tri("洗涤期间常驻显示剩余时间，不打扰、无提示音", "Shows remaining time while washing, silent", "แสดงเวลาที่เหลือระหว่างซักผ้า แบบเงียบ")
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * 显示/刷新进行中的洗涤倒计时。
     *
     * [endEpochMs] 预计结束的时刻（epoch 毫秒）——秒表按它自动倒数，不需要每秒刷通知；
     * [totalSeconds] 本次洗涤总时长，用于进度条。
     */
    fun show(context: Context, deviceName: String, endEpochMs: Long, totalSeconds: Int) {
        ensureChannel(context)
        // 已过结束时刻就不再挂系统秒表：秒表不会在 0 停住，会继续显示负数
        if (endEpochMs <= System.currentTimeMillis()) {
            clear(context)
            return
        }
        if (!WasherDoneNotifier.canNotify(context)) return
        val name = deviceName.ifBlank { I18n.tri("洗衣机", "Washer", "เครื่องซักผ้า") }
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("goto", "washer")
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val pi = PendingIntent.getActivity(context, NOTIFY_ID, intent, flags)
        val remainSec = ((endEpochMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0).toInt()
        val elapsed = (totalSeconds - remainSec).coerceIn(0, totalSeconds.coerceAtLeast(0))
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle(I18n.tri("洗衣中", "Washing", "กำลังซัก") + " · $name")
            .setContentText(
                I18n.tri(
                    "剩余约 %02d:%02d，洗完后会提醒你取衣".format(remainSec / 60, remainSec % 60),
                    "About %02d:%02d left, we'll remind you to pick up".format(remainSec / 60, remainSec % 60),
                    "เหลือประมาณ %02d:%02d จะแจ้งเตือนเมื่อซักเสร็จ".format(remainSec / 60, remainSec % 60),
                )
            )
            .setCategory("timer")
            .setShowWhen(true)
            .setWhen(endEpochMs)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(totalSeconds.coerceAtLeast(1), elapsed, false)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFY_ID, notification) }
        scheduleEndAlarm(context, endEpochMs)
    }

    /** 到点由闹钟兜底撤掉倒计时通知（App 进程被杀时协程不会跑，这条仍会触发） */
    private fun scheduleEndAlarm(context: Context, endEpochMs: Long) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = alarmIntent(app)
        val target = endEpochMs + 200L
        runCatching {
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi)
            }
        }.onFailure {
            Log.w("WasherTimer", "alarm_schedule_fail ${it.javaClass.simpleName}: ${it.message}")
        }
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            RC_ALARM,
            Intent(context, WasherTimerEndReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** 结束/取消洗涤时移除常驻通知（同时撤掉兜底闹钟） */
    fun clear(context: Context) {
        val app = context.applicationContext
        runCatching { NotificationManagerCompat.from(app).cancel(NOTIFY_ID) }
        runCatching {
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            am?.cancel(alarmIntent(app))
        }
    }

    /** 进程启动时对账：没有进行中的洗涤（或结束时刻已过）就撤掉残留的倒计时通知 */
    fun reconcileStale(context: Context) {
        val app = context.applicationContext
        val active = runCatching { WasherStore(app).activeWash() }.getOrNull()
        if (active == null || active.endAtMs <= System.currentTimeMillis()) {
            clear(app)
        }
    }
}

/** 倒计时到点的兜底回执：撤掉秒表通知，避免继续走成负数 */
class WasherTimerEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        Log.event("WasherTimer", "alarm_end")
        WasherTimerNotifier.clear(app)
    }
}
