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
import com.fengshao.school.data.TermCalculator
import com.fengshao.school.data.TermSpec
import com.fengshao.school.data.local.JwWidgetCache
import com.fengshao.school.data.local.AppSettings
import com.fengshao.school.data.local.ScheduleCache
import com.fengshao.school.data.local.SettingsStore
import com.fengshao.school.data.local.WasherStore
import com.fengshao.school.i18n.I18n
import com.fengshao.school.ui.stats.StatsCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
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

/** 毕业倒计时（2×1） */
class GraduationWidgetProvider : SimpleWidgetProvider()

/** 生日倒计时（2×1） */
class BirthdayWidgetProvider : SimpleWidgetProvider()

/** 拼多多取件码快捷入口（2×1） */
class PickupWidgetProvider : SimpleWidgetProvider()

/** 我的德育分（2×1） */
class MoralWidgetProvider : SimpleWidgetProvider()

/** 抖音无水印快捷入口（2×1） */
class DouyinWidgetProvider : SimpleWidgetProvider()

/** 豆包无水印快捷入口（2×1） */
class DoubaoWidgetProvider : SimpleWidgetProvider()

/** 课程表洞察（2×2） */
class InsightWidgetProvider : SimpleWidgetProvider()

/** 洗衣机（2×1）：编号 + 当前无订单/订单类型 + 立即支付/结束倒计时 */
class WasherWidgetProvider : SimpleWidgetProvider()

/**
 * 小组件统一渲染入口：
 * 倒计时读 SettingsStore（学校/毕业日/生日），拼多多取件码是纯点击入口，
 * 德育分读 [JwWidgetCache]，洞察读课表缓存与统计计算，洗衣机读 [WasherStore]。
 */
object ExtraWidgets {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private const val RC_PROFILE = 0x7101
    private const val RC_PICKUP = 0x7104
    private const val RC_MORAL = 0x7105
    private const val RC_DOUYIN = 0x7106
    private const val RC_DOUBAO = 0x7107
    private const val RC_INSIGHT = 0x7108
    private const val RC_WASHER = 0x7109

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
        runCatching { renderPickup(context, mgr) }
        runCatching { renderMoral(context, mgr) }
        runCatching { renderDouyin(context, mgr) }
        runCatching { renderDoubao(context, mgr) }
        runCatching { renderInsight(context, mgr, settings) }
        runCatching { renderWasher(context, mgr) }
    }

    private fun idsOf(context: Context, mgr: AppWidgetManager, cls: Class<*>): IntArray =
        mgr.getAppWidgetIds(ComponentName(context, cls)) ?: IntArray(0)

    private fun openApp(
        context: Context,
        requestCode: Int,
        goto: String? = null,
        pickup: String? = null,
        drawer: Int? = null,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (goto != null) putExtra("goto", goto)
            if (pickup != null) putExtra(WidgetClicks.EXTRA_OPEN_PICKUP, pickup)
            if (drawer != null) putExtra(WidgetClicks.EXTRA_OPEN_DRAWER, drawer)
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

    // ---------------- 拼多多取件码 ----------------

    private fun renderPickup(context: Context, mgr: AppWidgetManager) {
        val ids = idsOf(context, mgr, PickupWidgetProvider::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_pickup_small)
        views.setOnClickPendingIntent(R.id.pickup_widget_card, openApp(context, RC_PICKUP, pickup = "pinduoduo"))
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }

    // ---------------- 我的德育分 ----------------

    private fun renderMoral(context: Context, mgr: AppWidgetManager) {
        val ids = idsOf(context, mgr, MoralWidgetProvider::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_moral_small)
        val snap = JwWidgetCache.readMoral(context)
        views.setTextViewText(R.id.moral_title, I18n.tri("我的德育分", "Moral Score", "คะแนนคุณธรรม"))
        if (snap.hasData) {
            views.setTextViewText(R.id.moral_score, snap.score.ifBlank { "--" })
            val parts = mutableListOf<String>()
            if (snap.rank > 0) parts += I18n.tri("排名 ${snap.rank}", "Rank ${snap.rank}", "อันดับ ${snap.rank}")
            if (snap.semesterLabel.isNotBlank()) parts += snap.semesterLabel
            views.setTextViewText(
                R.id.moral_hint,
                parts.joinToString(" · ").ifBlank { I18n.tri("点击查看详情", "Tap to view", "แตะเพื่อดูรายละเอียด") },
            )
        } else {
            views.setTextViewText(R.id.moral_score, "--")
            views.setTextViewText(R.id.moral_hint, I18n.tri("点击查看德育分", "Tap to view score", "แตะเพื่อดูคะแนน"))
        }
        views.setOnClickPendingIntent(R.id.moral_card, openApp(context, RC_MORAL, goto = "course", drawer = 2))
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }

    // ---------------- 抖音 / 豆包无水印快捷入口 ----------------

    private fun renderDouyin(context: Context, mgr: AppWidgetManager) {
        renderShortcut(
            context, mgr, DouyinWidgetProvider::class.java,
            iconRes = R.drawable.douyin_icon,
            title = I18n.tri("抖音无水印", "Douyin No-Watermark", "Douyin ไร้ลายน้ำ"),
            requestCode = RC_DOUYIN,
            drawer = 9,
        )
    }

    private fun renderDoubao(context: Context, mgr: AppWidgetManager) {
        renderShortcut(
            context, mgr, DoubaoWidgetProvider::class.java,
            iconRes = R.drawable.doubao_icon,
            title = I18n.tri("豆包无水印", "Doubao No-Watermark", "โต้วเปาไร้ลายน้ำ"),
            requestCode = RC_DOUBAO,
            drawer = 10,
        )
    }

    private fun renderShortcut(
        context: Context,
        mgr: AppWidgetManager,
        cls: Class<*>,
        iconRes: Int,
        title: String,
        requestCode: Int,
        drawer: Int,
    ) {
        val ids = idsOf(context, mgr, cls)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_shortcut_small)
        views.setImageViewResource(R.id.shortcut_icon, iconRes)
        views.setTextViewText(R.id.shortcut_title, title)
        views.setTextViewText(R.id.shortcut_hint, I18n.tri("点击解析分享链接", "Tap to parse link", "แตะเพื่อแยกวิเคราะห์ลิงก์"))
        views.setOnClickPendingIntent(
            R.id.shortcut_card,
            openApp(context, requestCode, goto = "course", drawer = drawer),
        )
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }

    // ---------------- 课程表洞察（2×2）：时段分布 + 学期进度 + 课程坐牢指数 ----------------

    private fun renderInsight(context: Context, mgr: AppWidgetManager, s: AppSettings) {
        val ids = idsOf(context, mgr, InsightWidgetProvider::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_insight_2x2)
        val schedule = runCatching { ScheduleCache(context).load() }.getOrNull()
        if (schedule == null || schedule.isEmpty()) {
            views.setTextViewText(R.id.insight_title, "课程表洞察")
            views.setImageViewBitmap(R.id.insight_ring, insightRingBitmap(0, 0, 0))
            views.setTextViewText(R.id.insight_ring_total, "--")
            views.setTextViewText(R.id.insight_ring_unit, "节/周")
            views.setTextViewText(R.id.insight_progress_title, "学期进度 --%")
            views.setProgressBar(R.id.insight_progress_bar, 100, 0, false)
            views.setTextViewText(R.id.insight_progress_sub, "打开 App 同步课表后显示")
            views.setTextViewText(R.id.insight_progress_exam, "")
            views.setTextViewText(R.id.insight_legend_am, "上午 0")
            views.setTextViewText(R.id.insight_legend_pm, "下午 0")
            views.setTextViewText(R.id.insight_legend_ev, "晚间 0")
            views.setTextViewText(R.id.insight_prison_score, "--")
            views.setTextViewText(R.id.insight_prison_level, "")
        } else {
            val today = LocalDate.now()
            val term = TermSpec(schedule.xnm, schedule.term)
            val termStart = s.termStartFor(term)
            val week = TermCalculator.weekOf(termStart, today)
            val inTerm = week in 1..s.termWeeks
            val courses = schedule.courses
            val pts = s.periodTimes()
            val progress = runCatching {
                StatsCalculator.semesterProgress(courses, week, s.termWeeks)
            }.getOrNull()
            val bundle = runCatching {
                StatsCalculator.compute(courses, week, s.termWeeks, pts)
            }.getOrNull()
            val morning = bundle?.morningLessons ?: 0
            val afternoon = bundle?.afternoonLessons ?: 0
            val evening = bundle?.eveningLessons ?: 0
            val weekTotal = morning + afternoon + evening
            val statDays = if (s.showWeekend) 7 else 5
            val prison = runCatching {
                StatsCalculator.prisonIndex(courses, week, pts, statDays)
            }.getOrNull()

            views.setTextViewText(
                R.id.insight_title,
                if (inTerm) "课程表洞察 · 第${week}周" else "课程表洞察 · 假期中",
            )
            views.setImageViewBitmap(R.id.insight_ring, insightRingBitmap(morning, afternoon, evening))
            views.setTextViewText(R.id.insight_ring_total, if (weekTotal > 0) "$weekTotal" else "--")
            views.setTextViewText(R.id.insight_ring_unit, "节/周")

            views.setTextViewText(R.id.insight_progress_title, "学期进度 ${progress?.percent ?: 0}%")
            views.setProgressBar(R.id.insight_progress_bar, 100, (progress?.percent ?: 0).coerceIn(0, 100), false)
            views.setTextViewText(
                R.id.insight_progress_sub,
                "已上 ${progress?.doneLessons ?: 0} 节 · 剩 ${progress?.remainLessons ?: 0} 节",
            )
            views.setTextViewText(R.id.insight_progress_exam, "考试周 ${progress?.weeksToExam ?: 0} 周后")

            val colorAm = if (morning > 0) 0xFF4E6EF2.toInt() else 0xFF8A8F99.toInt()
            val colorPm = if (afternoon > 0) 0xFFF5A623.toInt() else 0xFF8A8F99.toInt()
            val colorEv = if (evening > 0) 0xFF8B6CF0.toInt() else 0xFF8A8F99.toInt()
            views.setTextViewText(R.id.insight_legend_am, "上午 $morning")
            views.setTextColor(R.id.insight_legend_am, colorAm)
            views.setTextViewText(R.id.insight_legend_pm, "下午 $afternoon")
            views.setTextColor(R.id.insight_legend_pm, colorPm)
            views.setTextViewText(R.id.insight_legend_ev, "晚间 $evening")
            views.setTextColor(R.id.insight_legend_ev, colorEv)

            val score = prison?.score ?: 0
            val prisonColor = when {
                score <= 40 -> 0xFF2EA049.toInt()
                score <= 70 -> 0xFFFB8A00.toInt()
                else -> 0xFFE0392E.toInt()
            }
            views.setTextViewText(R.id.insight_prison_score, if (prison != null) "$score" else "--")
            views.setTextColor(R.id.insight_prison_score, prisonColor)
            views.setTextViewText(R.id.insight_prison_level, prison?.level.orEmpty())
            views.setTextColor(R.id.insight_prison_level, prisonColor)
        }
        views.setOnClickPendingIntent(R.id.insight_card, openApp(context, RC_INSIGHT, goto = "course", drawer = 3))
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }

    /** 时段分布圆环：上午靛蓝 / 下午琥珀 / 晚间紫，底色为浅灰轨道；中心总节数由布局叠加 */
    private fun insightRingBitmap(morning: Int, afternoon: Int, evening: Int, sizePx: Int = 168): android.graphics.Bitmap {
        val bmp = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val stroke = sizePx * 0.16f
        val inset = stroke / 2f
        val rect = android.graphics.RectF(inset, inset, sizePx - inset, sizePx - inset)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = stroke
        }
        paint.color = android.graphics.Color.argb(36, 128, 132, 144)
        canvas.drawArc(rect, 0f, 360f, false, paint)
        val total = morning + afternoon + evening
        if (total > 0) {
            val segs = listOf(
                morning to android.graphics.Color.parseColor("#4E6EF2"),
                afternoon to android.graphics.Color.parseColor("#F5A623"),
                evening to android.graphics.Color.parseColor("#8B6CF0"),
            )
            var start = -90f
            segs.forEach { (n, color) ->
                val sweep = n * 360f / total
                if (sweep > 0.5f) {
                    paint.color = color
                    canvas.drawArc(rect, start, sweep, false, paint)
                }
                start += sweep
            }
        }
        return bmp
    }

    // ---------------- 洗衣机（2×1） ----------------

    private fun renderWasher(context: Context, mgr: AppWidgetManager) {
        val ids = idsOf(context, mgr, WasherWidgetProvider::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_washer_small)
        val store = WasherStore(context)
        val active = runCatching { store.activeWash() }.getOrNull()
        val now = System.currentTimeMillis()
        if (active != null && active.endAtMs > now) {
            val number = active.deviceName.ifBlank { store.selectedDeviceName() }
                .ifBlank { I18n.tri("洗衣机", "Washer", "เครื่องซักผ้า") }
            views.setTextViewText(R.id.washer_name, number)
            val mode = active.modeName.ifBlank {
                if (active.localMode) I18n.tri("桶自洁", "Tub Clean", "ล้างถัง")
                else I18n.tri("洗涤中", "Washing", "กำลังซัก")
            }
            views.setTextViewText(
                R.id.washer_status,
                I18n.tri("当前订单：$mode", "Order: $mode", "ออเดอร์: $mode"),
            )
            val remainMin = ((active.endAtMs - now + 59_999L) / 60_000L).coerceAtLeast(0L)
            views.setTextViewText(R.id.washer_action_label, I18n.tri("结束倒计时", "Ends in", "เหลือเวลา"))
            views.setTextViewText(
                R.id.washer_action,
                if (remainMin <= 0L) I18n.tri("即将结束", "Finishing", "ใกล้เสร็จ")
                else I18n.tri("剩 $remainMin 分钟", "${remainMin} min left", "เหลือ $remainMin นาที"),
            )
        } else {
            val number = washerDeviceName(store)
                .ifBlank { I18n.tri("洗衣机", "Washer", "เครื่องซักผ้า") }
            views.setTextViewText(R.id.washer_name, number)
            views.setTextViewText(R.id.washer_status, I18n.tri("当前无订单", "No active order", "ไม่มีออเดอร์"))
            views.setTextViewText(R.id.washer_action_label, "")
            views.setTextViewText(R.id.washer_action, I18n.tri("立即支付", "Pay now", "ชำระเลย"))
        }
        views.setOnClickPendingIntent(R.id.washer_card, openApp(context, RC_WASHER, goto = "washer"))
        ids.forEach { runCatching { mgr.updateAppWidget(it, views) } }
    }

    private fun washerDeviceName(store: WasherStore): String {
        val saved = store.selectedDeviceName()
        if (saved.isNotBlank()) return saved
        val imei = store.selectedImei()
        val raw = store.cachedDevices()
        if (raw.isBlank()) return ""
        return runCatching {
            val arr = JSONArray(raw)
            var first = ""
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("deviceName").ifBlank { o.optString("location") }
                if (first.isBlank()) first = name
                if (imei.isNotBlank() && o.optString("imei") == imei) return@runCatching name
            }
            first
        }.getOrDefault("")
    }
}
