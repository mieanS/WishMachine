package com.senshi.focus

import org.json.JSONArray
import org.json.JSONObject

data class BackupData(
    val sessions: List<FocusSession>,
    val projects: List<FocusProject>,
    val wishes: List<Wish>,
    val redemptions: List<Redemption>,
)

data class MergeSummary(
    val addedSessions: Int,
    val addedProjects: Int,
    val addedWishes: Int,
    val addedRedemptions: Int,
) {
    val totalAdded: Int get() = addedSessions + addedProjects + addedWishes + addedRedemptions
}

object BackupMerger {
    fun merge(current: BackupData, incoming: BackupData): BackupData = BackupData(
        sessions = (current.sessions + incoming.sessions).distinctBy { it.id },
        projects = (current.projects + incoming.projects).distinctBy { it.id },
        wishes = (current.wishes + incoming.wishes).distinctBy { it.id },
        redemptions = (current.redemptions + incoming.redemptions).distinctBy { it.id },
    )

    fun isConsistent(data: BackupData): Boolean {
        val projects = data.projects.map { it.id }.toSet()
        if (projects.size != data.projects.size) return false
        if (data.sessions.any { it.projectId != null && it.projectId !in projects }) return false
        val wishes = data.wishes.associateBy { it.id }
        if (wishes.size != data.wishes.size || data.wishes.any { wish ->
                wish.projectIds.isEmpty() || wish.projectIds.any { it !in projects }
            }
        ) return false
        if (data.redemptions.map { it.wishId }.distinct().size != data.redemptions.size) return false
        return data.redemptions.all { redemption ->
            val wish = wishes[redemption.wishId]
            wish != null && wish.isRedeemed &&
                redemption.allocations.keys.all { it in wish.projectIds } &&
                WishMath.isExactAllocation(wish.requiredSeconds, redemption.allocations)
        }
    }

    fun summary(current: BackupData, incoming: BackupData): MergeSummary = MergeSummary(
        addedSessions = incoming.sessions.count { item -> current.sessions.none { it.id == item.id } },
        addedProjects = incoming.projects.count { item -> current.projects.none { it.id == item.id } },
        addedWishes = incoming.wishes.count { item -> current.wishes.none { it.id == item.id } },
        addedRedemptions = incoming.redemptions.count { item -> current.redemptions.none { it.id == item.id } },
    )
}

/** A versioned, human-readable backup. Active sessions and font preferences are not included. */
object BackupCodec {
    private const val FORMAT = "wishmachine-backup"
    private const val SCHEMA = 1

    fun encode(data: BackupData, exportedAt: Long, appVersion: String): String = JSONObject()
        .put("format", FORMAT)
        .put("schemaVersion", SCHEMA)
        .put("appVersion", appVersion)
        .put("exportedAt", exportedAt)
        .put("sessions", JSONArray().apply { data.sessions.forEach { put(it.toJson()) } })
        .put("projects", JSONArray().apply {
            data.projects.forEach {
                put(JSONObject().put("id", it.id).put("name", it.name)
                    .put("createdAt", it.createdAt).put("colorIndex", it.colorIndex))
            }
        })
        .put("wishes", JSONArray().apply {
            data.wishes.forEach {
                put(JSONObject().put("id", it.id).put("title", it.title)
                    .put("requiredSeconds", it.requiredSeconds)
                    .put("projectIds", JSONArray(it.projectIds)).put("createdAt", it.createdAt)
                    .put("promptShown", it.promptShown).put("promptShownAt", it.promptShownAt)
                    .put("redeemedAt", it.redeemedAt))
            }
        })
        .put("redemptions", JSONArray().apply {
            data.redemptions.forEach {
                put(JSONObject().put("id", it.id).put("wishId", it.wishId)
                    .put("wishTitle", it.wishTitle).put("redeemedAt", it.redeemedAt)
                    .put("allocations", JSONObject().apply {
                        it.allocations.forEach { (id, seconds) -> put(id, seconds) }
                    }))
            }
        }).toString(2)

    fun decode(raw: String): BackupData {
        try {
            val json = JSONObject(raw)
            require(json.optString("format") == FORMAT && json.getInt("schemaVersion") == SCHEMA) {
                "这不是许愿机支持的备份文件哦"
            }
            val projectArray = json.getJSONArray("projects")
            val projects = (0 until projectArray.length()).map { index ->
                val item = projectArray.getJSONObject(index)
                val name = item.getString("name").trim()
                require(name.isNotEmpty() && name.length <= 40) { "备份里的项目名称不完整" }
                FocusProject(validId(item.getString("id")), name,
                    validTime(item.getLong("createdAt")), item.optInt("colorIndex", index % 5).mod(5))
            }
            val projectIds = projects.map { it.id }.toSet()
            require(projectIds.size == projects.size) { "备份里有重复的项目 ID" }

            val sessionArray = json.getJSONArray("sessions")
            val sessions = (0 until sessionArray.length()).map {
                val session = FocusSession.fromJson(sessionArray.getJSONObject(it))
                validId(session.id)
                require(session.task.isNotBlank() && session.task.length <= 200 &&
                    session.focusedSeconds in 1L..MAX_SESSION_SECONDS &&
                    session.startedAt >= 0L && session.endedAt >= 0L &&
                    (if (session.timerMode == TimerMode.COUNT_UP) session.plannedSeconds == 0L else session.plannedSeconds > 0L)) { "备份里的专注记录不完整" }
                require(session.projectId == null || session.projectId in projectIds) { "专注记录关联的项目不存在" }
                session
            }
            require(sessions.map { it.id }.toSet().size == sessions.size) { "备份里有重复的专注记录 ID" }

            val wishArray = json.getJSONArray("wishes")
            val wishes = (0 until wishArray.length()).map {
                val item = wishArray.getJSONObject(it)
                val ids = item.getJSONArray("projectIds").let { array ->
                    (0 until array.length()).map { index -> validId(array.getString(index)) }.distinct()
                }
                val title = item.getString("title").trim()
                val seconds = item.getLong("requiredSeconds")
                require(title.isNotEmpty() && title.length <= 60 && ids.isNotEmpty() &&
                    ids.all { id -> id in projectIds } && seconds > 0L && seconds % 60L == 0L &&
                    seconds <= WishMath.MAX_WISH_HOURS * 3600L) { "备份里的愿望目标或关联项目不完整" }
                Wish(validId(item.getString("id")), title, seconds, ids,
                    validTime(item.getLong("createdAt")), item.optBoolean("promptShown"),
                    item.optLong("promptShownAt"), item.optLong("redeemedAt"))
            }
            require(wishes.map { it.id }.toSet().size == wishes.size) { "备份里有重复的愿望 ID" }
            val wishesById = wishes.associateBy { it.id }
            val redemptionArray = json.getJSONArray("redemptions")
            val redemptions = (0 until redemptionArray.length()).map {
                val item = redemptionArray.getJSONObject(it)
                val wish = wishesById[item.getString("wishId")]
                    ?: throw IllegalArgumentException("兑换记录找不到对应的愿望")
                val allocationObject = item.getJSONObject("allocations")
                val allocations = buildMap {
                    allocationObject.keys().forEach { id ->
                        val seconds = allocationObject.getLong(id)
                        require(id in wish.projectIds && seconds > 0L && seconds % 60L == 0L) {
                            "兑换记录的项目或分钟数不正确"
                        }
                        put(id, seconds)
                    }
                }
                require(WishMath.isExactAllocation(wish.requiredSeconds, allocations)) { "兑换记录的分配时长不完整" }
                Redemption(validId(item.getString("id")), wish.id, wish.title,
                    validTime(item.getLong("redeemedAt")), allocations)
            }
            require(redemptions.map { it.id }.toSet().size == redemptions.size) { "备份里有重复的兑换记录 ID" }
            return BackupData(sessions, projects, wishes, redemptions)
        } catch (error: Exception) {
            if (error is BackupFormatException) throw error
            throw BackupFormatException(error.message ?: "备份文件格式不正确，请选择许愿机导出的 JSON 文件")
        }
    }

    private fun validId(id: String): String {
        require(id.isNotBlank() && id.length <= 128) { "备份里的记录 ID 不完整" }
        return id
    }

    private fun validTime(value: Long): Long {
        require(value >= 0L) { "备份里的日期不正确" }
        return value
    }

    private const val MAX_SESSION_SECONDS = 100L * 366L * 24L * 3600L
}

class BackupFormatException(message: String) : IllegalArgumentException(message)
