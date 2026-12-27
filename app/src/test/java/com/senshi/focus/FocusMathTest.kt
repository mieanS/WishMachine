package com.senshi.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusMathTest {
    @Test
    fun elapsedTimeIsCappedAtPlannedDuration() {
        assertEquals(600L, FocusMath.elapsedSeconds(1_000L, 2_000_000L, 600L))
    }

    @Test
    fun clockMovingBackwardsNeverProducesNegativeTime() {
        assertEquals(0L, FocusMath.elapsedSeconds(10_000L, 5_000L, 600L))
        assertEquals(600L, FocusMath.remainingSeconds(10_000L, 5_000L, 600L))
    }

    @Test
    fun countUpTimeIsNotCapped() {
        assertEquals(7_200L, FocusMath.elapsedSeconds(1_000L, 7_201_000L, 0L))
        assertEquals(0L, FocusMath.remainingSeconds(1_000L, 7_201_000L, 0L))
    }

    @Test
    fun milestoneIsExactlySevenDaysOfFocus() {
        assertFalse(FocusMath.isUnlocked(FocusMath.UNLOCK_SECONDS - 1L))
        assertTrue(FocusMath.isUnlocked(FocusMath.UNLOCK_SECONDS))
        assertTrue(FocusMath.isUnlocked(FocusMath.UNLOCK_SECONDS + 1L))
    }

    @Test
    fun unlockProgressIsBounded() {
        assertEquals(0, FocusMath.unlockProgress(-10L))
        assertEquals(500, FocusMath.unlockProgress(FocusMath.UNLOCK_SECONDS / 2L))
        assertEquals(1000, FocusMath.unlockProgress(FocusMath.UNLOCK_SECONDS * 2L))
    }
}
