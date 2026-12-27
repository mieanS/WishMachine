package com.senshi.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WishMathTest {
    @Test
    fun redemptionNeverChangesProjectTotal() {
        val total = 70L * 3600L
        val stats = ProjectStats(FocusProject("computer", "学习计组网课", 1L, 0), total, total)
        assertEquals(0L, stats.availableSeconds)
        assertEquals(total, stats.totalSeconds)
    }

    @Test
    fun availableTimeCannotBecomeNegative() {
        assertEquals(0L, WishMath.availableSeconds(100L, 150L))
    }

    @Test
    fun multipleProjectsMustAddUpExactly() {
        val required = 70L * 3600L
        assertTrue(
            WishMath.isExactAllocation(
                required,
                mapOf("computer" to 40L * 3600L, "math" to 30L * 3600L),
            ),
        )
        assertFalse(
            WishMath.isExactAllocation(
                required,
                mapOf("computer" to 40L * 3600L, "math" to 29L * 3600L),
            ),
        )
    }

    @Test
    fun decimalHoursBecomeExactMinutes() {
        assertEquals(4_140L, WishMath.hoursToSeconds("1.15"))
        assertEquals(60L, WishMath.hoursToSeconds("0.01"))
        assertEquals("1.15", WishMath.hourInput(4_140L))
        assertEquals("0.25", WishMath.hourInput(900L))
    }

    @Test
    fun invalidOrImmeasurablySmallTargetsAreRejected() {
        assertNull(WishMath.hoursToSeconds(""))
        assertNull(WishMath.hoursToSeconds("0.004"))
        assertNull(WishMath.hoursToSeconds("501"))
        assertNull(WishMath.hoursToSeconds("not-a-number"))
    }

    @Test
    fun redemptionCanUseSingleMinutes() {
        val required = 4_140L
        assertTrue(WishMath.isExactAllocation(required, mapOf("computer" to 3_600L, "math" to 540L)))
        assertFalse(WishMath.isExactAllocation(required, mapOf("computer" to 3_600L, "math" to 539L)))
    }

    @Test
    fun oneProjectCannotSpendTheSameHourTwice() {
        assertTrue(
            WishMath.exceedsAvailable(
                mapOf("computer" to 71L * 3600L),
                mapOf("computer" to 70L * 3600L),
            ),
        )
    }
}
