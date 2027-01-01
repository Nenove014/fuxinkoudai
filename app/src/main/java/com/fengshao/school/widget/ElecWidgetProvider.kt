package com.fengshao.school.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.fengshao.school.MainActivity
import com.fengshao.school.R
import com.fengshao.school.data.local.ElecStore
import com.fengshao.school.data.local.ElecUsageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

/**
 * 电费电量小组件。
 *
 * 数据来自 [ElecWidgetStore]（ElecViewModel 每次查到电量后写入的本地缓存），
 * 缓存为空时退回 [ElecUsageStore] 最近一条本地读数，保证装上新版立刻有数。
 * 小组件本身不发网络请求；点一下进 App 电费页即可拉取最新值。
 */
class ElecWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refreshAll(context)
    }

    override fun onDisabled(context: Context) {
        if (!BaseWidgetProvider.anyBound(context)) WidgetAlarm.cancel(context)
    }

    companion object {
        private const val PREF_ANIM = "elec_widget_anim"
        private const val KEY_LAST_QTY = "last_animated_qty"
        private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        @Volatile
        private var animating = false

        fun refreshAll(context: Context) {
            val app = context.applicationContext
            val mgr = AppWidgetManager.getInstance(app) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(app, ElecWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val snap = resolveSnapshot(app)
            val qty = snap.quantity
            if (qty.isBlank()) {
                ids.forEach { render(app, mgr, it, snap, "--") }
                return
            }
            val prefs = app.getSharedPreferences(PREF_ANIM, Context.MODE_PRIVATE)
            val last = prefs.getString(KEY_LAST_QTY, "")
            if (last == qty || animating) {
                if (!animating) ids.forEach { render(app, mgr, it, snap, qty) }
                return
            }
            animating = true
            mainScope.launch {
                try {
                    // 打字机：从空开始逐字符揭示，末尾带光标；数字变化时才播一次
                    val cursor = "|"
                    for (len in 0 until qty.length) {
                        ids.forEach { render(app, mgr, it, snap, qty.take(len) + cursor) }
                        delay(110)
                    }
                    ids.forEach { render(app, mgr, it, snap, qty) }
                    prefs.edit().putString(KEY_LAST_QTY, qty).apply()
                } finally {
                    ids.forEach { render(app, mgr, it, snap, qty) }
                    animating = false
                }
            }
        }

        /** 读缓存；老用户缓存为空时退回本地读数记录，并补齐房间名 */
        private fun resolveSnapshot(context: Context): ElecWidgetStore.Snapshot {
            var snap = ElecWidgetStore.read(context)
            if (snap.quantity.isNotBlank()) return snap
            val elecStore = runCatching { ElecStore(context) }.getOrNull()
            val phone = elecStore?.phone().orEmpty()
            val roomVerify = elecStore?.roomVerify().orEmpty()
            val latest = runCatching {
                ElecUsageStore(context).latest("$phone|$roomVerify")
            }.getOrNull()
            if (latest != null) {
                snap = ElecWidgetStore.Snapshot(
                    quantity = "%.2f".format(latest.qty),
                    unit = snap.unit,
                    room = snap.room.ifBlank {
                        elecStore?.roomDesc().orEmpty().ifBlank { roomVerify }
                    },
                    updatedAt = latest.at,
                )
            }
            return snap
        }

        private fun render(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            snap: ElecWidgetStore.Snapshot,
            displayQty: String,
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_elec_small)
            val tri = com.fengshao.school.i18n.I18n
            views.setTextViewText(R.id.elec_label, tri.tri("剩余电量", "Remaining", "ไฟคงเหลือ"))
            views.setTextViewText(R.id.elec_quantity, displayQty)
            views.setTextViewText(R.id.elec_unit, snap.unit.ifBlank { tri.tri("度", "kWh", "หน่วย") })
            views.setTextViewText(R.id.elec_room, snap.room)

            // 今日用电 / 本月已用：直接复用 ElecUsageStore.computeStats，与电费页统计保持完全一致
            val elecStore = runCatching { ElecStore(context) }.getOrNull()
            val phone = elecStore?.phone().orEmpty()
            val roomVerify = elecStore?.roomVerify().orEmpty()
            val scope = "$phone|$roomVerify"
            val usageStore = ElecUsageStore(context)
            val now = System.currentTimeMillis()
            val stats = runCatching { usageStore.stats(scope, now) }.getOrNull()
            val used = stats?.days?.lastOrNull { it.date == LocalDate.now() }?.used
            val monthUsed = stats?.monthUsed
            com.fengshao.school.data.log.AppLog.event(
                "WidgetElec", "render",
                "qty" to snap.quantity, "todayUsed" to used, "monthUsed" to monthUsed,
                "readings" to (stats?.latestAt?.takeIf { it > 0L }?.let { usageStore.readings(scope).size } ?: 0),
            )
            val unitWord = tri.tri("度", "kWh", "หน่วย")
            views.setTextViewText(R.id.elec_today_label, tri.tri("今日用电", "Today", "ไฟวันนี้"))
            views.setTextViewText(
                R.id.elec_today_value,
                used?.let { "%.2f $unitWord".format(it) } ?: "--",
            )
            views.setTextViewText(R.id.elec_month_label, tri.tri("本月已用", "This month", "เดือนนี้"))
            views.setTextViewText(
                R.id.elec_month_value,
                monthUsed?.let { "%.2f $unitWord".format(it) } ?: "--",
            )

            views.setTextViewText(
                R.id.elec_hint,
                if (snap.updatedAt > 0) tri.tri("点击刷新电量", "Tap to refresh", "แตะเพื่อรีเฟรช")
                else tri.tri("点击获取电量", "Tap to fetch", "แตะเพื่อดึงข้อมูล"),
            )
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("goto", "elec")
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            views.setOnClickPendingIntent(
                R.id.elec_widget_card,
                PendingIntent.getActivity(context, 0x3E1D, intent, flags),
            )
            runCatching { manager.updateAppWidget(id, views) }
        }
    }
}

/** 电费小组件缓存：[ElecViewModel] 查到电量后调用 [save]，小组件读 [read]。 */
object ElecWidgetStore {
    private const val PREF = "elec_widget_cache"
    private const val K_QTY = "quantity"
    private const val K_UNIT = "unit"
    private const val K_ROOM = "room"
    private const val K_AT = "updatedAt"

    data class Snapshot(val quantity: String, val unit: String, val room: String, val updatedAt: Long)

    fun save(context: Context, quantity: String, unit: String, room: String) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(K_QTY, quantity)
            .putString(K_UNIT, unit)
            .putString(K_ROOM, room)
            .putLong(K_AT, System.currentTimeMillis())
            .apply()
        ElecWidgetProvider.refreshAll(context)
        ExtraWidgets.requestRefresh(context)
    }

    fun read(context: Context): Snapshot {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return Snapshot(
            quantity = p.getString(K_QTY, "").orEmpty(),
            unit = p.getString(K_UNIT, "").orEmpty(),
            room = p.getString(K_ROOM, "").orEmpty(),
            updatedAt = p.getLong(K_AT, 0L),
        )
    }
}
