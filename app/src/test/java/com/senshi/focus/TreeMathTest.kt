package com.senshi.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeMathTest {
    @Test
    fun forestContainsTenSequentialTrees() {
        assertEquals(10, TreeCatalog.trees.size)
        assertEquals(10, TreeCatalog.trees.map { it.name }.distinct().size)
        val forest = TreeMath.forest(FocusMath.UNLOCK_SECONDS + 3_600L)
        assertEquals(1, forest.unlockedCount)
        assertEquals(1, forest.currentIndex)
        assertTrue(forest.trees[0].unlocked)
        assertEquals(3_600L, forest.current.progressSeconds)
        assertFalse(forest.trees[2].unlocked)
    }

    @Test
    fun allTreesLightOnlyAfterTenThresholds() {
        val almost = TreeMath.forest(FocusMath.UNLOCK_SECONDS * 10L - 1L)
        assertEquals(9, almost.unlockedCount)
        assertFalse(almost.allUnlocked)
        assertTrue(TreeMath.forest(FocusMath.UNLOCK_SECONDS * 10L).allUnlocked)
    }

    @Test
    fun negativeOrExcessTotalsCannotBreakProgress() {
        assertEquals(0, TreeMath.forest(-1L).current.progress)
        val forest = TreeMath.forest(FocusMath.UNLOCK_SECONDS * 20L)
        assertEquals(1000, forest.current.progress)
        assertEquals(10, forest.unlockedCount)
    }
}
