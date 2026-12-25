package com.fengshao.school.data.elec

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
        stats.days.dropLast(1).forEach { assertEquals(3.0, it.used!!, 1e-9) }
        assertEquals(3.0, stats.avg7!!, 1e-9)
        assertEquals(51.0, stats.monthUsed!!, 1e-9) // 12-01 的 200.0 到 12-18 的 149.0
        assertEquals(149.0 / 3.0, stats.daysLeft!!, 1e-9)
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
