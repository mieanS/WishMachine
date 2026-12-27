package com.senshi.focus

import java.math.BigDecimal
import java.math.RoundingMode

object WishMath {
    const val MAX_WISH_HOURS = 500L

    /** Decimal hours are rounded to whole minutes so every wish can be redeemed exactly. */
    fun hoursToSeconds(raw: String): Long? = runCatching {
        val hours = raw.trim().toBigDecimal()
        require(hours > BigDecimal.ZERO && hours <= MAX_WISH_HOURS.toBigDecimal())
        hours.multiply(BigDecimal(60)).setScale(0, RoundingMode.HALF_UP).toLong() * 60L
    }.getOrNull()?.takeIf { it > 0L }

    fun hourInput(seconds: Long): String = BigDecimal(seconds.coerceAtLeast(0L))
        .divide(BigDecimal(3600), 2, RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString()

    fun availableSeconds(totalSeconds: Long, redeemedSeconds: Long): Long =
        (totalSeconds - redeemedSeconds).coerceAtLeast(0L)

    fun isExactAllocation(requiredSeconds: Long, allocations: Map<String, Long>): Boolean =
        requiredSeconds > 0L &&
            allocations.isNotEmpty() &&
            allocations.values.all { it > 0L } &&
            allocations.values.sum() == requiredSeconds

    fun exceedsAvailable(allocations: Map<String, Long>, availableByProject: Map<String, Long>): Boolean =
        allocations.any { (projectId, seconds) -> seconds > (availableByProject[projectId] ?: 0L) }
}
