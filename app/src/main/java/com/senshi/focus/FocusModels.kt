package com.senshi.focus

import org.json.JSONObject

data class ActiveFocus(
    val task: String,
    val plannedSeconds: Long,
    val startedAt: Long,
    val projectId: String? = null,
) {
    val endsAt: Long get() = startedAt + plannedSeconds * 1000L

    fun toJson(): String = JSONObject()
        .put("task", task)
        .put("plannedSeconds", plannedSeconds)
        .put("startedAt", startedAt)
        .put("projectId", projectId ?: "")
        .toString()

    companion object {
        fun fromJson(raw: String?): ActiveFocus? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val json = JSONObject(raw)
                ActiveFocus(
                    task = json.getString("task"),
                    plannedSeconds = json.getLong("plannedSeconds"),
                    startedAt = json.getLong("startedAt"),
                    projectId = json.optString("projectId").ifBlank { null },
                )
            }.getOrNull()
        }
    }
}

data class FocusSession(
    val id: String,
    val task: String,
    val plannedSeconds: Long,
    val focusedSeconds: Long,
    val startedAt: Long,
    val endedAt: Long,
    val completed: Boolean,
    val projectId: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("task", task)
        .put("plannedSeconds", plannedSeconds)
        .put("focusedSeconds", focusedSeconds)
        .put("startedAt", startedAt)
        .put("endedAt", endedAt)
        .put("completed", completed)
        .put("projectId", projectId ?: "")

    companion object {
        fun fromJson(json: JSONObject): FocusSession = FocusSession(
            id = json.getString("id"),
            task = json.getString("task"),
            plannedSeconds = json.getLong("plannedSeconds"),
            focusedSeconds = json.getLong("focusedSeconds"),
            startedAt = json.getLong("startedAt"),
            endedAt = json.getLong("endedAt"),
            completed = json.getBoolean("completed"),
            projectId = json.optString("projectId").ifBlank { null },
        )
    }
}

data class FocusSummary(
    val totalSeconds: Long,
    val todaySeconds: Long,
    val sessionCount: Int,
)
