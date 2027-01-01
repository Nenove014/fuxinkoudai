package com.fengshao.school.data.notice

import com.fengshao.school.data.xuexitong.*

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fengshao.school.MainActivity
import com.fengshao.school.R

/** 学习通新通知的系统通知；点击直接打开首页通知中心抽屉。 */
object XuexitongNotifier {

    const val CHANNEL_ID = "xuexitong_notices"
    const val BADGE_CHANNEL_ID = "xuexitong_unread_badge"
    const val ACTION_OPEN_NOTICES = "com.fengshao.school.OPEN_NOTICES"
    private const val NOTIFICATION_ID = 7101
    private const val BADGE_NOTIFICATION_ID = 7103
    private const val REQUEST_CODE = 7102

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "学习通通知",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "作业、签到与课程公告提醒"
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    private fun ensureBadgeChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            BADGE_CHANNEL_ID,
            "未读提醒角标",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "在桌面图标上显示未读提醒数量"
            setShowBadge(true)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun openNoticesIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_NOTICES
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * 同步桌面图标未读角标：用一条低优先级静默通知承载未读数（Android 8+ 的桌面角标
     * 依赖活跃通知），没有未读时立即撤掉，避免角标与应用内未读数不一致。
     */
    fun syncBadge(context: Context, unreadCount: Int, topTitle: String = "") {
        if (!canNotify(context)) return
        val manager = NotificationManagerCompat.from(context)
        if (unreadCount <= 0) {
            runCatching { manager.cancel(BADGE_NOTIFICATION_ID) }
            return
        }
        ensureBadgeChannel(context)
        val notification = NotificationCompat.Builder(context, BADGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle("学习通 · $unreadCount 条未读提醒")
            .setContentText(topTitle.ifBlank { "点击查看通知中心" })
            .setNumber(unreadCount)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setContentIntent(openNoticesIntent(context))
            .setAutoCancel(true)
            .setSilent(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        runCatching { manager.notify(BADGE_NOTIFICATION_ID, notification) }
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun notifyNew(context: Context, notices: List<XuexitongNotice>) {
        if (notices.isEmpty() || !canNotify(context)) return
        ensureChannel(context)
        val first = notices.first()
        val title = if (notices.size == 1) {
            "学习通 · 新通知"
        } else {
            "学习通 · ${notices.size} 条新通知"
        }
        val text = first.title.ifBlank { "有新的学习通通知" }
        val bigText = notices.take(3).joinToString("\n") { "· ${it.title}" }
        val pending = openNoticesIntent(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setNumber(notices.size)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).let { manager ->
            runCatching { manager.notify(NOTIFICATION_ID, notification) }
        }
    }
}
