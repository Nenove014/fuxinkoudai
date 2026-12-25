package com.fengshao.school.notify

import com.fengshao.school.i18n.I18n
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fengshao.school.MainActivity
import com.fengshao.school.R

/**
 * 洗衣机洗涤进行中的常驻倒计时通知。
 *
 * 用 timer 类别 + 倒计时秒表（chronometer countDown），系统状态栏/灵动岛
 * （HyperOS 焦点区）会像时钟倒计时一样显示剩余时间；通知栏里带进度条。
 * 与「洗完提醒」分渠道，用户可单独关。
 */
object WasherTimerNotifier {

    private const val CHANNEL_ID = "washer_timer"
    private const val NOTIFY_ID = 0x7A5D

    private fun ensureChannel(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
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
        if (!WasherDoneNotifier.canNotify(context)) return
        val name = deviceName.ifBlank { I18n.tri("洗衣机", "Washer", "เครื่องซักผ้า") }
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("goto", "washer")
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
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
    }

    /** 结束/取消洗涤时移除常驻通知 */
    fun clear(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFY_ID) }
    }
}
