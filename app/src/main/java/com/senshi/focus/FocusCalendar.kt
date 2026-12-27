package com.senshi.focus

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class CalendarEntry(
    val id: String,
    val task: String,
    val startedAt: Long,
    val focusedSeconds: Long,
    val projectId: String?,
)

data class CalendarDay(
    val date: LocalDate?,
    val seconds: Long,
)

data class MonthFocus(
    val month: YearMonth,
    val monthSeconds: Long,
    val yearSeconds: Long,
    val dayTotals: Map<LocalDate, Long>,
)

/** Calendar attribution uses the local start date; a session is never split at midnight. */
object FocusCalendar {
    fun dateOf(timestamp: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()

    fun month(entries: List<CalendarEntry>, month: YearMonth, zone: ZoneId): MonthFocus {
        val dated = entries.map { dateOf(it.startedAt, zone) to it.focusedSeconds.coerceAtLeast(0L) }
        val totals = dated.filter { YearMonth.from(it.first) == month }
            .groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.sum() }
        return MonthFocus(
            month = month,
            monthSeconds = totals.values.sum(),
            yearSeconds = dated.filter { it.first.year == month.year }.sumOf { it.second },
            dayTotals = totals,
        )
    }

    fun days(month: YearMonth, totals: Map<LocalDate, Long>): List<CalendarDay> {
        val leading = month.atDay(1).dayOfWeek.value - 1
        val cells = ((leading + month.lengthOfMonth() + 6) / 7) * 7
        return (0 until cells).map { index ->
            val dayNumber = index - leading + 1
            val date = if (dayNumber in 1..month.lengthOfMonth()) month.atDay(dayNumber) else null
            CalendarDay(date, date?.let { totals[it] ?: 0L } ?: 0L)
        }
    }
}
