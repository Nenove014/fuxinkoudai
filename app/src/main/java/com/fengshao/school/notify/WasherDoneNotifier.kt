package com.fengshao.school.notify

import android.Manifest
import com.fengshao.school.i18n.I18n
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

/**
 * 洗衣机洗完通知。
 *
 * 用户要求：洗衣机下单后开始洗涤，界面顶部做一条倒计时卡片；倒计时结束要发通知。
 * 通知渠道独立于「课程笔记提醒」，用户可在系统设置里单独关。
 */
object WasherDoneNotifier {

    private const val CHANNEL_ID = "washer_done"
    private const val NOTIFY_ID_FIXED = 0x7A5E

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            I18n.tri("洗衣机洗完提醒", "Washer done reminder", "แจ้งเตือนซักผ้าเสร็จ"),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = I18n.tri("洗衣机洗完后提醒你及时取衣，避免占用设备", "Remind you to pick up laundry promptly", "แจ้งเตือนให้รีบนำผ้าออกเมื่อซักเสร็จ")
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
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

    /** 洗完提醒 */
    fun notifyDone(context: Context, deviceName: String) {
        val name = deviceName.ifBlank { I18n.tri("洗衣机", "Washer", "เครื่องซักผ้า") }
        val doneTitle = I18n.tri("洗衣完成啦", "Washing done", "ซักผ้าเสร็จแล้ว")
        val doneText = I18n.tri(
            "$name 已洗完，记得及时取衣~",
            "$name is done, remember to pick up your laundry",
            "$name ซักเสร็จแล้ว อย่าลืมมารับผ้า",
        )
        val doneBig = I18n.tri(
            "$name 的洗涤已结束，请尽快取走衣物，方便下一位同学使用。",
            "The wash on $name has finished. Please pick up your laundry soon for the next user.",
            "การซักที่ $name เสร็จสิ้นแล้ว กรุณานำผ้าออกโดยเร็วเพื่อให้ผู้อื่นใช้งานต่อ",
        )
        // 先记进通知中心：即使系统通知被划掉或没授通知权限，打开 App 仍能看到
        runCatching {
            LocalAlertStore.add(
                context,
                LocalAlertKind.WASHER_DONE,
                doneTitle,
                doneText,
            )
        }
        ensureChannel(context)
        if (!canNotify(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("goto", "washer")
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val pi = PendingIntent.getActivity(context, NOTIFY_ID_FIXED, intent, flags)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle(doneTitle)
            .setContentText(doneText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(doneBig))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFY_ID_FIXED, notification) }
    }
}
