package com.senshi.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class FocusCalendarTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    @Test
    fun monthGridHasNoInvalidDates() {
        val days = FocusCalendar.days(YearMonth.of(2024, 2), emptyMap())
        assertEquals(35, days.size)
        assertNull(days.first().date)
        assertEquals(29, days.count { it.date != null })
        assertEquals(LocalDate.of(2024, 2, 29), days.last { it.date != null }.date)
    }

    @Test
    fun dayMonthAndYearTotalsAreCalculatedTogether() {
        val first = timestamp(2026, 12, 27, 8, 0)
        val second = timestamp(2026, 12, 27, 10, 0)
        val lastYear = timestamp(2025, 12, 27, 10, 0)
        val stats = FocusCalendar.month(
            listOf(entry("1", first, 600L), entry("2", second, 1_200L), entry("3", lastYear, 9_000L)),
            YearMonth.of(2026, 12), zone,
        )
        assertEquals(1_800L, stats.monthSeconds)
        assertEquals(1_800L, stats.yearSeconds)
        assertEquals(1_800L, stats.dayTotals[LocalDate.of(2026, 12, 27)])
    }

    @Test
    fun crossMidnightSessionBelongsToItsStartDate() {
        val started = timestamp(2026, 12, 31, 23, 55)
        val december = FocusCalendar.month(listOf(entry("night", started, 3_600L)), YearMonth.of(2026, 12), zone)
        val january = FocusCalendar.month(listOf(entry("night", started, 3_600L)), YearMonth.of(2027, 1), zone)
        assertEquals(3_600L, december.monthSeconds)
        assertEquals(0L, january.monthSeconds)
    }

    private fun timestamp(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun entry(id: String, startedAt: Long, seconds: Long) =
        CalendarEntry(id, "学习任务", startedAt, seconds, null)
}
