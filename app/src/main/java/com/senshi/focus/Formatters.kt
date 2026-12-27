package com.senshi.focus

import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val chinese = Locale.SIMPLIFIED_CHINESE

    fun countdown(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0L) {
            String.format(chinese, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(chinese, "%02d:%02d", minutes, seconds)
        }
    }

    fun duration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        return when {
            hours > 0L && minutes > 0L -> "$hours 小时 $minutes 分钟"
            hours > 0L -> "$hours 小时"
            minutes > 0L -> "$minutes 分钟"
            safe == 0L -> "0 分钟"
            else -> "$safe 秒"
        }
    }

    fun totalHours(seconds: Long): String = String.format(chinese, "%.1f", seconds / 3600.0)

    fun hourNumber(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        return java.math.BigDecimal(safe)
            .divide(java.math.BigDecimal(3600), 2, RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString()
    }

    fun dateTime(timestamp: Long): String =
        SimpleDateFormat("M 月 d 日  HH:mm", chinese).format(Date(timestamp))

    fun fullDate(timestamp: Long): String =
        SimpleDateFormat("yyyy 年 M 月 d 日", chinese).format(Date(timestamp))

    fun today(timestamp: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("M 月 d 日  EEEE", chinese).format(Date(timestamp))
}
