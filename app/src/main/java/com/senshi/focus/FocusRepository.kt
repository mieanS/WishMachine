package com.senshi.focus

import android.content.Context
import org.json.JSONArray
import java.util.Calendar
import java.util.UUID

class FocusRepository(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "senshi_focus_data",
        Context.MODE_PRIVATE,
    )

    @Synchronized
    fun startSession(
        task: String,
        plannedSeconds: Long,
        projectId: String? = null,
        timerMode: TimerMode = TimerMode.COUNTDOWN,
        now: Long = System.currentTimeMillis(),
    ): ActiveFocus? {
        val validDuration = if (timerMode == TimerMode.COUNTDOWN) plannedSeconds > 0L else plannedSeconds == 0L
        if (getActiveFocus() != null || task.isBlank() || !validDuration) return null
        val active = ActiveFocus(task.trim(), plannedSeconds, now, projectId, timerMode)
        val saved = preferences.edit().putString(KEY_ACTIVE, active.toJson()).commit()
        return if (saved) active else null
    }

    fun getActiveFocus(): ActiveFocus? = ActiveFocus.fromJson(preferences.getString(KEY_ACTIVE, null))

    @Synchronized
    fun finishActive(now: Long = System.currentTimeMillis(), completed: Boolean): FocusSession? {
        val active = getActiveFocus() ?: return null
        val focusedSeconds = if (completed && !active.isCountUp) {
            active.plannedSeconds
        } else {
            FocusMath.elapsedSeconds(active.startedAt, now, active.plannedSeconds)
        }

        // Clear first so a second callback can never save the same focus twice.
        preferences.edit().remove(KEY_ACTIVE).commit()
        if (focusedSeconds <= 0L) return null

        val session = FocusSession(
            id = UUID.randomUUID().toString(),
            task = active.task,
            plannedSeconds = active.plannedSeconds,
            focusedSeconds = focusedSeconds,
            startedAt = active.startedAt,
            endedAt = now,
            completed = completed,
            projectId = active.projectId,
            timerMode = active.timerMode,
        )
        saveSession(session)
        return session
    }

    @Synchronized
    private fun saveSession(session: FocusSession) {
        val previousTotal = getSessions().sumOf { it.focusedSeconds }
        val array = JSONArray()
        array.put(session.toJson())
        getSessions().forEach { array.put(it.toJson()) }
        val editor = preferences.edit().putString(KEY_SESSIONS, array.toString())
        val newTotal = previousTotal + session.focusedSeconds
        if (!FocusMath.isUnlocked(previousTotal) && FocusMath.isUnlocked(newTotal)) {
            editor.putLong(KEY_UNLOCKED_AT, session.endedAt)
        }
        editor.commit()
    }

    fun getSessions(): List<FocusSession> {
        val raw = preferences.getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    runCatching { add(FocusSession.fromJson(array.getJSONObject(index))) }
                }
            }.sortedByDescending { it.endedAt }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun replaceSessions(sessions: List<FocusSession>): Boolean {
        val array = JSONArray()
        sessions.sortedByDescending { it.endedAt }.distinctBy { it.id }.forEach { array.put(it.toJson()) }
        return preferences.edit().putString(KEY_SESSIONS, array.toString()).commit()
    }

    fun getSummary(now: Long = System.currentTimeMillis()): FocusSummary {
        val sessions = getSessions()
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val todaySeconds = sessions.filter {
            val ended = Calendar.getInstance().apply { timeInMillis = it.startedAt }
            ended.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                ended.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        }.sumOf { it.focusedSeconds }
        return FocusSummary(
            totalSeconds = sessions.sumOf { it.focusedSeconds },
            todaySeconds = todaySeconds,
            sessionCount = sessions.size,
        )
    }

    fun getUnlockedAt(): Long = preferences.getLong(KEY_UNLOCKED_AT, 0L)

    companion object {
        private const val KEY_ACTIVE = "active_focus"
        private const val KEY_SESSIONS = "focus_sessions"
        private const val KEY_UNLOCKED_AT = "tree_unlocked_at"
    }
}
