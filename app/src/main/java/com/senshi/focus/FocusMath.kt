package com.senshi.focus

/** Pure timing and milestone rules, kept separate from Android storage for testing. */
object FocusMath {
    const val UNLOCK_SECONDS: Long = 7L * 24L * 60L * 60L

    fun elapsedSeconds(startedAt: Long, now: Long, plannedSeconds: Long): Long {
        val elapsed = ((now - startedAt) / 1000L).coerceAtLeast(0L)
        return if (plannedSeconds <= 0L) elapsed else elapsed.coerceAtMost(plannedSeconds)
    }

    fun remainingSeconds(startedAt: Long, now: Long, plannedSeconds: Long): Long {
        return (plannedSeconds - elapsedSeconds(startedAt, now, plannedSeconds))
            .coerceAtLeast(0L)
    }

    fun isUnlocked(totalFocusedSeconds: Long): Boolean {
        return totalFocusedSeconds >= UNLOCK_SECONDS
    }

    fun unlockProgress(totalFocusedSeconds: Long): Int {
        val safeTotal = totalFocusedSeconds.coerceAtLeast(0L)
        return ((safeTotal * 1000L) / UNLOCK_SECONDS).toInt().coerceIn(0, 1000)
    }

    fun remainingToUnlock(totalFocusedSeconds: Long): Long {
        return (UNLOCK_SECONDS - totalFocusedSeconds).coerceAtLeast(0L)
    }
}
