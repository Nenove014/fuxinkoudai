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
 * 电费低电量提醒。
 *
 * 用户要求：电费剩余低于 5 度时给用户发通知。
 * 采用「跨阈值告警」策略：充电后回到 5 度以上会重置，下次再跌破 5 度才重新提醒，
 * 避免每次刷新都轰炸用户。
 */
object ElecLowNotifier {

    private const val CHANNEL_ID = "elec_low"
    private const val NOTIFY_ID = 0x3E1C
    private const val THRESHOLD = 5.0
    private const val PREF = "elec_low_state"
    private const val KEY_ALERTED = "alerted"

    // 提醒状态落盘（SharedPreferences）：后台 Worker 与主进程共用，重启 App 不再重复轰炸
    private fun isAlerted(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_ALERTED, false)

    private fun setAlerted(context: Context, value: Boolean) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ALERTED, value).apply()
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            I18n.tri("电费低电量提醒", "Low electricity alert", "แจ้งเตือนค่าไฟต่ำ"),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = I18n.tri("宿舍电费余额不足 5 度时提醒你及时充值，避免断电", "Alerts when dorm electricity drops below 5 kWh", "แจ้งเตือนเมื่อค่าไฟหอพักเหลือต่ำกว่า 5 หน่วย")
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

    /**
     * 刷新电量后调用。低于阈值且上次没提醒过 → 发通知；
     * 回到阈值以上 → 清除提醒标记，为下一次做准备。
     *
     * @param quantity 当前剩余电量（度）
     */
    fun onQuantity(context: Context, quantity: Double, room: String = "") {
        if (quantity < 0.0 || quantity.isNaN()) return // 负值/NaN 才是无效数据；0 度按真实低电量告警
        if (quantity >= THRESHOLD) {
            if (isAlerted(context)) setAlerted(context, false)
            // 充值后电量回到阈值以上：通知中心里的旧告警一并清掉
            LocalAlertStore.removeKind(context, LocalAlertKind.ELEC_LOW)
            return
        }
        if (isAlerted(context)) return
        setAlerted(context, true)
        val roomLabel = room.trim()
        val title = I18n.tri("电费快用完啦", "Electricity running low", "ค่าไฟใกล้หมด")
        val body = buildString {
            if (roomLabel.isNotBlank()) append("$roomLabel：")
            append(
                I18n.tri(
                    "宿舍剩余电量仅 %.2f 度，低于 5 度警戒线，建议尽快充值".format(quantity),
                    "Dorm electricity is down to %.2f kWh, below the 5 kWh warning line, top up soon".format(quantity),
                    "หอพักเหลือไฟเพียง %.2f หน่วย ต่ำกว่าเส้นเตือน 5 หน่วย ควรเติมเงินโดยเร็ว".format(quantity),
                )
            )
        }
        runCatching { LocalAlertStore.add(context, LocalAlertKind.ELEC_LOW, title, body) }
        notifyLow(context, quantity)
    }

    private fun notifyLow(context: Context, quantity: Double) {
        ensureChannel(context)
        if (!canNotify(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("goto", "elec")
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val pi = PendingIntent.getActivity(context, NOTIFY_ID, intent, flags)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notice)
            .setContentTitle(I18n.tri("电费快用完啦", "Electricity running low", "ค่าไฟใกล้หมด"))
            .setContentText(
                I18n.tri(
                    "宿舍剩余电量仅 %.2f 度，建议尽快充值".format(quantity),
                    "Dorm electricity is only %.2f kWh, top up soon".format(quantity),
                    "หอพักเหลือไฟเพียง %.2f หน่วย ควรเติมเงินโดยเร็ว".format(quantity),
                )
            )
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(
                        I18n.tri(
                            "宿舍剩余电量仅 %.2f 度，低于 5 度警戒线，建议尽快充值，避免突然断电影响生活与学习。".format(quantity),
                            "Dorm electricity is only %.2f kWh, below the 5 kWh warning line. Top up soon to avoid a sudden outage.".format(quantity),
                            "หอพักเหลือไฟเพียง %.2f หน่วย ต่ำกว่าเส้นเตือน 5 หน่วย ควรเติมเงินโดยเร็วเพื่อเลี่ยงไฟดับกะทันหัน".format(quantity),
                        )
                    )
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFY_ID, notification) }
    }
}
