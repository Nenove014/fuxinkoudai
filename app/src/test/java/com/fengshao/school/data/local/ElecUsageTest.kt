package com.fengshao.school.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ElecUsageTest {

    private fun at(date: LocalDate, hour: Int): Long =
        date.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun computesSevenDayAverageYesterdayUsageAndMonthUsed() {
        val today = LocalDate.of(2026, 12, 19)
        val now = at(today, 12)
        val readings = mutableListOf<ElecReading>()
        // 2026-12-01 ~ 2026-12-18 每天 20:00 记一条，每天固定用 3 度
        var qty = 200.0
        for (day in 1..18) {
            readings += ElecReading(at(LocalDate.of(2026, 12, day), 20), qty)
            qty -= 3.0
        }
        val stats = ElecUsageStore.computeStats(readings, now)
        assertEquals(7, stats.days.size)
        // 含今天（12-19）+ 前 6 天：12-13 ~ 12-19；今天尚无新读数时今天为空
        assertEquals(LocalDate.of(2026, 12, 13), stats.days.first().date)
        assertEquals(LocalDate.of(2026, 12, 19), stats.days.last().date)
        assertNull(stats.days.last().used)
        // 跨午夜的一对读数按时间比例拆分：12-13~12-17 各 3.0；12-18 是最后一天（后面没有 12-19 的读数）只拿到 2.5
        (0..4).forEach { i -> assertEquals(3.0, stats.days[i].used!!, 1e-9) }
        assertEquals(2.5, stats.days[5].used!!, 1e-9)
        assertEquals(17.5 / 6.0, stats.avg7!!, 1e-9)
        assertEquals(51.0, stats.monthUsed!!, 1e-9) // 12-01 的 200.0 到 12-18 的 149.0
        // 预计可用天数用近 7 个完整自然日日均（12-12~12-17 各 3.0、12-18 为 2.5，排除首条读数日 12-01）
        assertEquals(149.0 / (20.5 / 7.0), stats.daysLeft!!, 1e-9)
    }

    @Test
    fun daysLeftUsesRecentAverageInsteadOfSingleNoisyYesterday() {
        // 12-25~12-30 每天稳定 4 度，12-31 突增到 8 度；剩余 44 度应按近 7 个完整日均量（32/7）估算，
        // 而不是只除以昨日 8（旧逻辑会得 5.5 天）
        val start = LocalDate.of(2026, 12, 24)
        val drops = listOf(4.0, 4.0, 4.0, 4.0, 4.0, 4.0, 4.0, 8.0) // 12-24→12-25 ... 12-31→01-01
        var qty = 80.0
        val readings = mutableListOf(ElecReading(at(start, 0), qty))
        for ((i, d) in drops.withIndex()) {
            qty -= d
            readings += ElecReading(at(start.plusDays((i + 1).toLong()), 0), qty)
        }
        val today = LocalDate.of(2027, 1, 1)
        val now = at(today, 0) + 20 * 60_000L // 00:20
        val stats = ElecUsageStore.computeStats(readings, now)
        assertEquals(44.0, stats.latestQty!!, 1e-9)
        assertEquals(44.0 / (32.0 / 7.0), stats.daysLeft!!, 1e-9)
    }

    @Test
    fun monthUsedCountsDailyUsageEvenAfterRecharge() {
        // 中途充值让剩余电量上涨：本月已用仍应按每日用量累加，而不是被「首条读数 − 最新读数」抵消成 0
        val today = LocalDate.of(2026, 12, 27)
        val now = at(today, 23)
        val readings = listOf(
            ElecReading(at(LocalDate.of(2026, 12, 25), 0), 40.0),
            ElecReading(at(LocalDate.of(2026, 12, 26), 0), 38.0), // 12-25 用 2 度（跨午夜拆分全归前一天）
            ElecReading(at(LocalDate.of(2026, 12, 26), 1), 50.0), // 充值 +12 度，不算用量
            ElecReading(at(LocalDate.of(2026, 12, 27), 0), 47.0), // 12-26 用 3 度
        )
        val stats = ElecUsageStore.computeStats(readings, now)
        assertEquals(5.0, stats.monthUsed!!, 1e-9)
        assertEquals(2.5, stats.avg7!!, 1e-9) // 12-25=2、12-26=3，两天均量 2.5
    }

    @Test
    fun insufficientDataShowsPlaceholdersInsteadOfGuessing() {
        val today = LocalDate.of(2026, 12, 19)
        val now = at(today, 12)
        val stats = ElecUsageStore.computeStats(listOf(ElecReading(at(today, 9), 28.8)), now)
        assertNotNull(stats.latestQty)
        assertEquals(7, stats.days.size)
        assertNull(stats.avg7)
        assertNull(stats.monthUsed)
        assertNull(stats.daysLeft)
        assertEquals(false, stats.hasChartData)
    }

    @Test
    fun noReadingsReturnsEmptyStats() {
        val stats = ElecUsageStore.computeStats(emptyList(), System.currentTimeMillis())
        assertEquals(0L, stats.latestAt)
        assertNull(stats.latestQty)
        assertEquals(false, stats.hasChartData)
    }
}
