package com.fengshao.school.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.fengshao.school.MainActivity
import com.fengshao.school.R
import com.fengshao.school.data.SpecialDates
import com.fengshao.school.data.elec.ElecStore
import com.fengshao.school.data.elec.ElecUsageStore
import com.fengshao.school.data.local.AppSettings
import com.fengshao.school.data.local.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

/**
 * 除「下一节课」以外的小组件基类：任何更新时机（添加 / 系统刷新）都统一走 [ExtraWidgets.refreshAll]。
 */
abstract class SimpleWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        ExtraWidgets.refreshAsync(context.applicationContext)
    }

    override fun onEnabled(context: Context) {
        ExtraWidgets.refreshAsync(context.applicationContext)
    }

    override fun onReceive(context: Context, intent: Intent) {
        // Manifest 声明的开机/改时间/换时区广播真正触发刷新，不再走空实现
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_DATE_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            ExtraWidgets.refreshAsync(context.applicationContext, goAsync())
        } else {
            super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) {
        if (!BaseWidgetProvider.anyBound(context)) WidgetAlarm.cancel(context)
    }
}

/** 毕业倒计时（2×2） */
class GraduationWidgetProvider : SimpleWidgetProvider()

/** 生日倒计时（2×2） */
class BirthdayWidgetProvider : SimpleWidgetProvider()

/** 今日课程（4×2） */
class TodayCoursesWidgetProvider : SimpleWidgetProvider()

/** 拼多多取件码快捷入口（2×1） */
class PickupWidgetProvider : SimpleWidgetProvider()

/** 归寝打卡快捷入口（2×1）：点一下直达福信通归寝打卡界面 */
class DormWidgetProvider : SimpleWidgetProvider()

/** 今日电费（2×2） */
class TodayElecWidgetProvider : SimpleWidgetProvider()

/**
 * 新增小组件的统一渲染入口：
 * 倒计时读 SettingsStore（学校/毕业日/生日），今日课程复用 [WidgetData]，
 * 今日电费读 [ElecUsageStore] 的本地读数差分（不联网），拼多多取件码是纯点击入口。
 */
object ExtraWidgets {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private const val RC_PROFILE = 0x7101
    private const val RC_ELEC = 0x7102
    private const val RC_COURSES = 0x7103
    private const val RC_PICKUP = 0x7104
    private const val RC_DORM = 0x7105

    fun requestRefresh(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { refreshAll(app) } }
    }

    /** 后台刷新；传入 pendingResult 时在完成后 finish（广播接收器 goAsync 场景） */
    fun refreshAsync(context: Context, pendingResult: BroadcastReceiver.PendingResult? = null) {
        val app = context.applicationContext
        scope.launch {
            try {
                runCatching { refreshAll(app) }
            } finally {
                runCatching { pendingResult?.finish() }
            }
        }
    }

    suspend fun refreshAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context) ?: return
        val settings = runCatching { SettingsStore(context).first() }.getOrNull() ?: AppSettings()
        val today = LocalDate.now()
        runCatching { renderCountdown(context, mgr, settings, today) }
        runCatching { renderTodayCourses(context, mgr) }
        runCatching { renderPickup(context, mgr) }
        runCatching { renderDorm(context, mgr) }
        runCatching { renderTodayElec(context, mgr) }
    }

    private fun idsOf(context: Context, mgr: AppWidgetManager, cls: Class<*>): IntArray =
        mgr.getAppWidgetIds(ComponentName(context, cls)) ?: IntArray(0)

    private fun openApp(
        context: Context,
        requestCode: Int,
        goto: String? = null,
        pickup: String? = null,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (goto != null) putExtra("goto", goto)
            if (pickup != null) putExtra(WidgetClicks.EXTRA_OPEN_PICKUP, pickup)
        }
        return PendingIntent.getActivity(context, requestCode, intent, FLAGS)
    }

    // ---------------- 毕业 / 生日倒计时 ----------------

    private fun renderCountdown(context: Context, mgr: AppWidgetManager, s: AppSettings, today: LocalDate) {
        val gradIds = idsOf(context, mgr, GraduationWidgetProvider::class.java)
        if (gradIds.isNotEmpty()) {
            val views = RemoteViews(context.packageName, R.layout.widget_countdown_small)
            val school = s.schoolName.ifBlank { SpecialDates.DEFAULT_SCHOOL }
            fillCountdown(views, com.fengshao.school.i18n.I18n.tri("距离毕业", "Until Graduation", "เหลือเวลาจนจบ"), "🎓", s.graduationEpochDay, today, isGrad = true, school)
            views.setOnClickPendingIntent(R.id.countdown_card, openApp(context, RC_PROFILE, goto = "profile"))
            gradIds.forEach { runCatching { mgr.updateAppWidget(it, views) } }
        }
        val bdayIds = idsOf(context, mgr, BirthdayWidgetProvider::class.java)
        if (bdayIds.isNotEmpty()) {
            val views = RemoteViews(context.packageName, R.layout.widget_countdown_small)
            fillCountdown(views, com.fengshao.school.i18n.I18n.tri("距离生日", "Until Birthday", "เหลือเวลาถึงวันเกิด"), "🎂", s.birthdayEpochDay, today, isGrad = false, "")
            views.setOnClickPendingIntent(R.id.countdown_card, openApp(context, RC_PROFILE, goto = "profile"))
            bdayIds.forEach { runCatching { mgr.updateAppWidget(it, views) } }
        }
    }

    private fun fillCountdown(
        views: RemoteViews,
        tag: String,
        emoji: String,
        epochDay: Long,
        today: LocalDate,
        isGrad: Boolean,
        school: String,
    ) {
        views.setTextViewText(R.id.countdown_tag, tag)
        views.setTextViewText(R.id.countdown_emoji, emoji)
        val tri = com.fengshao.school.i18n.I18n
        val dayUnit = tri.tri("天", "days", "วัน")
        val days = if (isGrad) SpecialDates.daysUntilGraduation(epochDay, today)
        else SpecialDates.daysUntilBirthday(epochDay, today)
        when (val d = days) {
            null -> {
                views.setTextViewText(R.id.countdown_number, "--")
                views.setTextViewText(R.id.countdown_unit, dayUnit)
                views.setTextViewText(
                    R.id.countdown_caption,
                    if (isGrad) tri.tri("点此设置毕业时间", "Tap to set graduation date", "แตะเพื่อตั้งเวลาจบการศึกษา")
                    else tri.tri("点此设置生日", "Tap to set birthday", "แตะเพื่อตั้งวันเกิด"),
                )
            }
            else -> {
                if (isGrad) {
                    if (d >= 0) {
                        views.setTextViewText(R.id.countdown_number, d.toString())
                        views.setTextViewText(R.id.countdown_unit, dayUnit)
                        views.setTextViewText(
                            R.id.countdown_caption,
                            if (d == 0L) tri.tri("就是今天 🎓", "It's today 🎓", "วันนี้เลย 🎓") else school,
                        )
                    } else {
                        views.setTextViewText(R.id.countdown_number, "🎓")
                        views.setTextViewText(R.id.countdown_unit, tri.tri("已毕业", "Graduated", "จบแล้ว"))
                        views.setTextViewText(R.id.countdown_caption, school)
                    }
                } else {
                    views.setTextViewText(R.id.countdown_number, d.toString())
                    views.setTextViewText(R.id.countdown_unit, dayUnit)
                    views.setTextViewText(
                        R.id.countdown_caption,
                        if (d == 0L) tri.tri("生日快乐 🎂", "Happy Birthday 🎂", "สุขสันต์วันเกิด 🎂")
                        else tri.tri("生日 ", "Birthday ", "วันเกิด ") + SpecialDates.birthdayShort(epochDay),
                    )
                }
            }
        }
    }

    // ---------------- 今日课程 ----------------

    private suspend fun renderTodayCourses(context: Context, mgr: AppWidgetManager) {
        val ids = idsOf(context, mgr, TodayCoursesWidgetProvider::class.java)
        if (ids.isEmpty()) return
        val snap = runCatching { WidgetData.load(context) }.getOrNull()
        val today = snap?.today.orEmpty()
        val now = LocalDate.now()
        val views = RemoteViews(context.packageName, R.layout.widget_today_courses)
        val dow = now.dayOfWeek.value - 1
        val weekZh = "一二三四五六日".getOrElse(dow) { '一' }
        val weekEn = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").getOrElse(dow) { "Mon" }
        val weekTh = listOf("จ.", "อ.", "พ.", "พฤ.", "ศ.", "ส.", "อา.").getOrElse(dow) { "จ." }
        val tri = com.fengshao.school.i18n.I18n
        views.setTextViewText(
            R.id.today_courses_title,
            tri.tri(
                "今日课程 · ${now.monthValue}月${now.dayOfMonth}日 周$weekZh",
                "Today's courses · ${now.monthValue}/${now.dayOfMonth} $weekEn",
                "คาบเรียนวันนี้ · ${now.dayOfMonth}/${now.monthValue} $weekTh",
            ),
        )
        views.setTextViewText(
            R.id.today_courses_count,
            if (today.isEmpty()) "" else tri.tri("共 ${today.size} 节", "${today.size} classes", "ทั้งหมด ${today.size} คาบ"),
        )
        val text = when {
            today.isNotEmpty() -> today.take(5).joinToString("\n") { c ->
                val room = if (c.place.isNotBlank()) " · ${c.place}" else ""
                "${c.start}  ${c.nameShort}$room"
            }
            snap == null -> tri.tri("打开 App 同步课表后显示今日课程", "Open the app and sync to see today's courses", "เปิดแอปและซิงก์ตารางเรียนเพื่อดูคาบเรียนวันนี้")
            else -> tri.tri("今天没有课程，好好休息一下吧", "No classes today, enjoy your break", "วันนี้ไม่มีเรียน พักผ่อนให้เต็มที่")
        }
        views.setTextViewText(R.id.today_courses_list, text)
        views.setOnClickPendingIntent(R.id.today_courses_card, openApp(context, RC_COURSES, goto = "course"))
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }

    // ---------------- 拼多多取件码 ----------------

    private fun renderPickup(context: Context, mgr: AppWidgetManager) {
        val ids = idsOf(context, mgr, PickupWidgetProvider::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_pickup_small)
        views.setOnClickPendingIntent(R.id.pickup_widget_card, openApp(context, RC_PICKUP, pickup = "pinduoduo"))
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }

    // ---------------- 归寝打卡 ----------------

    private fun renderDorm(context: Context, mgr: AppWidgetManager) {
        val ids = idsOf(context, mgr, DormWidgetProvider::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_dorm_small)
        val tri = com.fengshao.school.i18n.I18n
        views.setTextViewText(R.id.dorm_title, tri.tri("归寝打卡", "Dorm Check-in", "เช็คอินหอพัก"))
        views.setTextViewText(
            R.id.dorm_hint,
            tri.tri("内测中 · 点击进入", "Beta · Tap to open", "กำลังทดสอบ · แตะเพื่อเปิด"),
        )
        views.setOnClickPendingIntent(R.id.dorm_widget_card, openApp(context, RC_DORM, goto = "dorm"))
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }

    // ---------------- 今日电费 ----------------

    private fun renderTodayElec(context: Context, mgr: AppWidgetManager) {
        val ids = idsOf(context, mgr, TodayElecWidgetProvider::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_today_elec_small)
        val elecStore = runCatching { ElecStore(context) }.getOrNull()
        val phone = elecStore?.phone().orEmpty()
        val roomVerify = elecStore?.roomVerify().orEmpty()
        val roomDesc = elecStore?.roomDesc().orEmpty().ifBlank { roomVerify }
        val scopeKey = "$phone|$roomVerify"
        val usageStore = ElecUsageStore(context)
        val now = System.currentTimeMillis()
        val stats = runCatching { usageStore.stats(scopeKey, now) }.getOrNull()
        val used = stats?.days?.lastOrNull { it.date == LocalDate.now() }?.used
        val monthUsed = stats?.monthUsed
        com.fengshao.school.data.log.AppLog.event(
            "WidgetElec", "render_today",
            "todayUsed" to used, "monthUsed" to monthUsed,
            "readings" to (stats?.latestAt?.takeIf { it > 0L }?.let { usageStore.readings(scopeKey).size } ?: 0),
        )
        val tri = com.fengshao.school.i18n.I18n
        views.setTextViewText(R.id.today_elec_label, tri.tri("今日用电", "Today's Usage", "ไฟที่ใช้วันนี้"))
        views.setTextViewText(R.id.today_elec_room, roomDesc)
        views.setTextViewText(R.id.today_elec_qty, used?.let { "%.1f".format(it) } ?: "--")
        views.setTextViewText(R.id.today_elec_unit, tri.tri("度", "kWh", "หน่วย"))
        val hint = when {
            monthUsed != null -> tri.tri("本月已用 %.1f 度".format(monthUsed), "%.1f kWh this month".format(monthUsed), "เดือนนี้ใช้ %.1f หน่วย".format(monthUsed))
            used != null -> tri.tri("点击进电费页刷新", "Tap to refresh", "แตะเพื่อรีเฟรช")
            else -> tri.tri("点击进电费页获取电量", "Tap to view usage", "แตะเพื่อดูค่าไฟ")
        }
        views.setTextViewText(R.id.today_elec_hint, hint)
        views.setOnClickPendingIntent(R.id.today_elec_card, openApp(context, RC_ELEC, goto = "elec"))
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }
}
