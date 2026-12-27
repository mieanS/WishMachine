package com.senshi.focus

object WishMath {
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
