package com.fengshao.school.data.elec

import android.content.Context
import com.fengshao.school.data.log.AppLog as Log
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.max

/** 一次电量读数（度） */
data class ElecReading(val at: Long, val qty: Double)

/** 某天的用电量（度）；used=null 表示当天数据不足、无法算出 */
data class ElecDayUsage(val date: LocalDate, val used: Double?)

/**
 * 电费用电分析快照（供「数据截至 / 预计可用天数 / 本月已用 / 近 7 天柱状图」展示）。
 *
 * 数据来源：本机每次成功读到剩余电量时记一条（[ElecUsageStore.record]），
 * 云缴费网关没有用电明细接口，只能靠本地读数差分推算。
 */
data class ElecUsageStats(
    val latestAt: Long = 0L,
    val latestQty: Double? = null,
    /** 近 7 个自然日（含今天，今天 + 前 6 天，按日期升序）；每天 used 可能为 null */
    val days: List<ElecDayUsage> = emptyList(),
    /** 近 7 日均量（只统计有数据的天） */
    val avg7: Double? = null,
    /** 近 30 个自然日（含今天，按日期升序）；每天 used 可能为 null */
    val days30: List<ElecDayUsage> = emptyList(),
    /** 近 30 日均量（只统计有数据的天） */
    val avg30: Double? = null,
    /** 本月已用（度） */
    val monthUsed: Double? = null,
    /** 预计可用天数（以昨日用电量估算） */
    val daysLeft: Double? = null,
) {
    /** 是否已有任何可画的柱状数据 */
    val hasChartData: Boolean get() = days.any { (it.used ?: 0.0) > 0.0 }
}

/**
 * 电费读数本地记录 + 统计。
 *
 * 按「账号|房间」分作用域保存，避免多账号/换房间时把不同电表的读数混在一起。
 * 明文 JSON 存 SharedPreferences（读数本身不是敏感信息）；保留最近 100 天。
 */
class ElecUsageStore(context: Context) {
    private val prefs = context.getSharedPreferences("elec_usage", Context.MODE_PRIVATE)

    fun record(scope: String, qty: Double, at: Long = System.currentTimeMillis()) {
        if (qty <= 0.0) return
        val key = scope.ifBlank { "default" }
        val map = readMap()
        val arr = map.optJSONArray(key) ?: JSONArray()
        val last = arr.optJSONObject(arr.length() - 1)
        // 同一时刻重复记录（比如刷新与后台巡检撞在同一秒）只留一条
        if (last != null && last.optLong("t") == at) return
        arr.put(JSONObject().put("t", at).put("q", qty))
        val cutoff = at - 100L * 24 * 3600 * 1000
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optLong("t") >= cutoff) out.put(o)
        }
        map.put(key, out)
        prefs.edit().putString(KEY_MAP, map.toString()).apply()
        Log.event("ElecUsage", "record", "readings" to out.length(), "qty" to qty, "at" to at)
    }

    fun readings(scope: String): List<ElecReading> {
        val key = scope.ifBlank { "default" }
        val arr = readMap().optJSONArray(key) ?: return emptyList()
        val list = ArrayList<ElecReading>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val q = o.optDouble("q", Double.NaN)
            if (!q.isNaN() && q > 0.0) list.add(ElecReading(o.optLong("t"), q))
        }
        return list.sortedBy { it.at }
    }

    fun latest(scope: String): ElecReading? = readings(scope).lastOrNull()

    fun stats(scope: String, now: Long = System.currentTimeMillis()): ElecUsageStats =
        computeStats(readings(scope), now)

    private fun readMap(): JSONObject = runCatching {
        JSONObject(prefs.getString(KEY_MAP, "{}").orEmpty())
    }.getOrDefault(JSONObject())

    companion object {
        private const val KEY_MAP = "usage_by_scope"
        private val zone: ZoneId get() = ZoneId.systemDefault()

        /** 由读数序列计算统计量（纯函数，便于测试/复用） */
        fun computeStats(readings: List<ElecReading>, now: Long): ElecUsageStats {
            val valid = readings.filter { it.qty > 0.0 && it.at <= now }.sortedBy { it.at }
            if (valid.isEmpty()) return ElecUsageStats()
            val latest = valid.last()
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val yesterday = today.minusDays(1)

            fun endOfDayValue(day: LocalDate): ElecReading? {
                val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
                return valid.lastOrNull { it.at <= end }
            }

            // 相邻读数差分累计到自然日：连续两天直接归给后一天（保持原有口径）；
            // 中间缺读数（比如后台 6 小时巡检被系统漏掉）时把这段降幅按天均摊到缺口各天，
            // 避免此前只有「下一次读数所在的那天」显示用量、前几天的柱子全空。
            val usageByDay = LinkedHashMap<LocalDate, Double>()
            fun addUsage(day: LocalDate, value: Double) {
                if (value <= 0.0) return
                usageByDay[day] = (usageByDay[day] ?: 0.0) + value
            }
            for (i in 1 until valid.size) {
                val prev = valid[i - 1]
                val cur = valid[i]
                val drop = prev.qty - cur.qty
                if (drop <= 0.0) continue
                val prevDay = Instant.ofEpochMilli(prev.at).atZone(zone).toLocalDate()
                val curDay = Instant.ofEpochMilli(cur.at).atZone(zone).toLocalDate()
                val gap = ChronoUnit.DAYS.between(prevDay, curDay).toInt()
                if (gap <= 1 && prevDay == curDay) {
                    addUsage(curDay, drop)
                } else if (gap == 1) {
                    // 跨午夜的一对读数：按时间比例把用量拆到前后两天
                    val midnight = curDay.atStartOfDay(zone).toInstant().toEpochMilli()
                    val span = (cur.at - prev.at).coerceAtLeast(1L)
                    val frac = ((midnight - prev.at).toDouble() / span).coerceIn(0.0, 1.0)
                    addUsage(prevDay, drop * frac)
                    addUsage(curDay, drop * (1 - frac))
                } else {
                    val each = drop / gap
                    for (k in 1..gap) addUsage(curDay.minusDays((gap - k).toLong()), each)
                }
            }

            fun dayUsage(day: LocalDate): Double? = usageByDay[day]?.takeIf { it > 0.0 }

            // 近 7 天：以今天为最后一天（今天 + 前 6 天）；今天取当前最新读数，显示截至此刻的用量
            val days = (6 downTo 0).map { offset ->
                val d = today.minusDays(offset.toLong())
                ElecDayUsage(d, dayUsage(d))
            }
            val dayValues = days.mapNotNull { it.used }
            val avg7 = dayValues.takeIf { it.isNotEmpty() }?.average()

            // 近 30 天：同样以今天为最后一天（今天 + 前 29 天），兼容 7 天视图的最大跨度
            val days30 = (29 downTo 0).map { offset ->
                val d = today.minusDays(offset.toLong())
                ElecDayUsage(d, dayUsage(d))
            }
            val avg30 = days30.mapNotNull { it.used }.takeIf { it.isNotEmpty() }?.average()

            // 预计可用天数：当前剩余 ÷ 昨日用电量（昨日无数据/用电为 0 则无法估计；今天未走完不参与估算）
            val yesterdayUsed = dayUsage(yesterday)
            val daysLeft = if (yesterdayUsed != null && yesterdayUsed > 0.01) latest.qty / yesterdayUsed else null

            // 本月已用：本月开始前的最后一个读数（没有就退回本月第一条读数）− 最新读数
            val monthStart = today.withDayOfMonth(1)
            val beforeMonth = endOfDayValue(monthStart.minusDays(1))
            val firstInMonth = valid.firstOrNull {
                !Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate().isBefore(monthStart)
            }
            val baseline = beforeMonth ?: firstInMonth
            val monthUsed = if (baseline != null && latest.at > baseline.at) {
                max(0.0, baseline.qty - latest.qty)
            } else null

            return ElecUsageStats(
                latestAt = latest.at,
                latestQty = latest.qty,
                days = days,
                avg7 = avg7,
                days30 = days30,
                avg30 = avg30,
                monthUsed = monthUsed,
                daysLeft = daysLeft,
            )
        }
    }
}
