package com.senshi.focus

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupMergerTest {
    private val project = FocusProject("project-1", "计组网课", 1L, 0)

    @Test
    fun duplicateIdsNeverOverwriteExistingRecords() {
        val current = BackupData(listOf(session("same", "原来的任务")), emptyList(), emptyList(), emptyList())
        val incoming = BackupData(
            listOf(session("same", "文件里的同名 ID"), session("new", "新增任务")),
            emptyList(), emptyList(), emptyList(),
        )
        val merged = BackupMerger.merge(current, incoming)
        assertEquals(2, merged.sessions.size)
        assertEquals("原来的任务", merged.sessions.first { it.id == "same" }.task)
        assertEquals(1, BackupMerger.summary(current, incoming).addedSessions)
        assertEquals(1, BackupMerger.summary(current, incoming).totalAdded)
    }

    @Test
    fun mergingPreservesWishAndRedemptionRelationships() {
        val wish = Wish("wish-1", "买一瓶香水", 4_140L, listOf(project.id), 1L, redeemedAt = 2L)
        val redemption = Redemption("redeem-1", wish.id, wish.title, 2L, mapOf(project.id to 4_140L))
        val incoming = BackupData(listOf(session("focus-1", "学习")), listOf(project), listOf(wish), listOf(redemption))
        val merged = BackupMerger.merge(BackupData(emptyList(), emptyList(), emptyList(), emptyList()), incoming)
        assertEquals(project.id, merged.wishes.single().projectIds.single())
        assertEquals(wish.id, merged.redemptions.single().wishId)
        assertEquals(4_140L, merged.redemptions.single().allocations[project.id])
        org.junit.Assert.assertTrue(BackupMerger.isConsistent(merged))
        assertEquals(4, BackupMerger.summary(BackupData(emptyList(), emptyList(), emptyList(), emptyList()), incoming).totalAdded)
    }

    private fun session(id: String, task: String) = FocusSession(
        id = id, task = task, plannedSeconds = 600L, focusedSeconds = 600L,
        startedAt = 1L, endedAt = 601_000L, completed = true, projectId = project.id,
    )
}
