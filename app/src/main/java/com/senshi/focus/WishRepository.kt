package com.senshi.focus

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class WishRepository(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("wish_machine_data", Context.MODE_PRIVATE)

    fun getProjects(): List<FocusProject> {
        val raw = preferences.getString(KEY_PROJECTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val json = array.getJSONObject(index)
                    add(
                        FocusProject(
                            id = json.getString("id"),
                            name = json.getString("name"),
                            createdAt = json.getLong("createdAt"),
                            colorIndex = json.optInt("colorIndex", index % PROJECT_COLORS),
                        ),
                    )
                }
            }.sortedBy { it.createdAt }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun createProject(name: String, now: Long = System.currentTimeMillis()): FocusProject? {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > 40) return null
        val projects = getProjects()
        projects.firstOrNull { it.name == cleanName }?.let { return it }
        val project = FocusProject(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            createdAt = now,
            colorIndex = projects.size % PROJECT_COLORS,
        )
        val array = JSONArray()
        (projects + project).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("createdAt", item.createdAt)
                    .put("colorIndex", item.colorIndex),
            )
        }
        return if (preferences.edit().putString(KEY_PROJECTS, array.toString()).commit()) project else null
    }

    @Synchronized
    fun updateProject(projectId: String, name: String): FocusProject? {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > 40) return null
        val projects = getProjects()
        val existing = projects.firstOrNull { it.id == projectId } ?: return null
        if (projects.any { it.id != projectId && it.name == cleanName }) return null
        val updated = existing.copy(name = cleanName)
        val saved = preferences.edit()
            .putString(KEY_PROJECTS, projectsToJson(projects.map { if (it.id == projectId) updated else it }))
            .commit()
        return if (saved) updated else null
    }

    fun getWishes(): List<Wish> {
        val raw = preferences.getString(KEY_WISHES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val json = array.getJSONObject(index)
                    val projectArray = json.getJSONArray("projectIds")
                    val projectIds = buildList {
                        for (projectIndex in 0 until projectArray.length()) {
                            add(projectArray.getString(projectIndex))
                        }
                    }
                    add(
                        Wish(
                            id = json.getString("id"),
                            title = json.getString("title"),
                            requiredSeconds = json.getLong("requiredSeconds"),
                            projectIds = projectIds,
                            createdAt = json.getLong("createdAt"),
                            promptShown = json.optBoolean("promptShown", false),
                            promptShownAt = json.optLong("promptShownAt", 0L),
                            redeemedAt = json.optLong("redeemedAt", 0L),
                        ),
                    )
                }
            }.sortedWith(compareBy<Wish> { it.isRedeemed }.thenByDescending { it.createdAt })
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun createWish(title: String, requiredSeconds: Long, projectIds: List<String>): Wish? {
        val cleanTitle = title.trim()
        val validProjects = getProjects().map { it.id }.toSet()
        val uniqueProjects = projectIds.distinct().filter { it in validProjects }
        if (cleanTitle.isEmpty() || cleanTitle.length > 60 || requiredSeconds <= 0L || uniqueProjects.isEmpty()) {
            return null
        }
        val wish = Wish(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            requiredSeconds = requiredSeconds,
            projectIds = uniqueProjects,
            createdAt = System.currentTimeMillis(),
        )
        val wishes = getWishes() + wish
        return if (saveWishes(wishes)) wish else null
    }

    @Synchronized
    fun updateWish(
        wishId: String,
        title: String,
        requiredSeconds: Long,
        projectIds: List<String>,
    ): Wish? {
        val cleanTitle = title.trim()
        val validProjects = getProjects().map { it.id }.toSet()
        val uniqueProjects = projectIds.distinct().filter { it in validProjects }
        if (cleanTitle.isEmpty() || cleanTitle.length > 60 || requiredSeconds <= 0L || uniqueProjects.isEmpty()) {
            return null
        }
        val wishes = getWishes()
        val existing = wishes.firstOrNull { it.id == wishId } ?: return null
        if (existing.isRedeemed) return null
        val updated = existing.copy(
            title = cleanTitle,
            requiredSeconds = requiredSeconds,
            projectIds = uniqueProjects,
            promptShown = false,
            promptShownAt = 0L,
        )
        val saved = saveWishes(wishes.map { if (it.id == wishId) updated else it })
        return if (saved) updated else null
    }

    @Synchronized
    fun markPromptShown(wishId: String, shownAt: Long = System.currentTimeMillis()) {
        val wishes = getWishes().map {
            if (it.id == wishId) it.copy(promptShown = true, promptShownAt = shownAt) else it
        }
        saveWishes(wishes)
    }

    fun getRedemptions(): List<Redemption> {
        val raw = preferences.getString(KEY_REDEMPTIONS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val json = array.getJSONObject(index)
                    val allocationJson = json.getJSONObject("allocations")
                    val allocations = buildMap {
                        allocationJson.keys().forEach { projectId ->
                            put(projectId, allocationJson.getLong(projectId))
                        }
                    }
                    add(
                        Redemption(
                            id = json.getString("id"),
                            wishId = json.getString("wishId"),
                            wishTitle = json.getString("wishTitle"),
                            redeemedAt = json.getLong("redeemedAt"),
                            allocations = allocations,
                        ),
                    )
                }
            }.sortedByDescending { it.redeemedAt }
        }.getOrDefault(emptyList())
    }

    fun getProjectStats(): List<ProjectStats> {
        val sessions = FocusRepository(appContext).getSessions()
        val redemptions = getRedemptions()
        return getProjects().map { project ->
            val total = sessions.filter { it.projectId == project.id }.sumOf { it.focusedSeconds }
            val redeemed = redemptions.sumOf { it.allocations[project.id] ?: 0L }
            ProjectStats(project, total, redeemed)
        }
    }

    fun getWishUiModels(): List<WishUiModel> {
        val stats = getProjectStats().associateBy { it.project.id }
        return getWishes().map { wish ->
            val projects = wish.projectIds.mapNotNull { stats[it]?.project }
            val progress = if (wish.isRedeemed) {
                wish.requiredSeconds
            } else {
                wish.projectIds.sumOf { projectId -> stats[projectId]?.availableSeconds ?: 0L }
            }
            WishUiModel(wish, progress, projects)
        }
    }

    fun getNewlyEligibleWishes(projectId: String?): List<Wish> {
        if (projectId == null) return emptyList()
        return getWishUiModels().filter { model ->
            !model.wish.isRedeemed &&
                !model.wish.promptShown &&
                projectId in model.wish.projectIds &&
                model.progressSeconds >= model.wish.requiredSeconds
        }.map { it.wish }
    }

    @Synchronized
    fun redeemWish(wishId: String, allocations: Map<String, Long>): Result<Redemption> {
        return runCatching {
            val wish = getWishes().firstOrNull { it.id == wishId }
                ?: throw IllegalArgumentException("这个愿望找不到啦，请刷新后再试")
            require(!wish.isRedeemed) { "这个愿望已经兑换过啦" }
            val cleanAllocations = allocations.filterValues { it > 0L }
            require(cleanAllocations.keys.all { it in wish.projectIds }) { "只能选择这个愿望关联的项目" }
            require(WishMath.isExactAllocation(wish.requiredSeconds, cleanAllocations)) {
                "分配的时长还没有达到愿望需要的小时数"
            }
            val stats = getProjectStats().associateBy { it.project.id }
            val availableByProject = stats.mapValues { it.value.availableSeconds }
            require(!WishMath.exceedsAvailable(cleanAllocations, availableByProject)) {
                "某个项目的可用时长不够啦，请重新分配"
            }
            val redemption = Redemption(
                id = UUID.randomUUID().toString(),
                wishId = wish.id,
                wishTitle = wish.title,
                redeemedAt = System.currentTimeMillis(),
                allocations = cleanAllocations,
            )
            val updatedWishes = getWishes().map {
                if (it.id == wish.id) it.copy(
                    redeemedAt = redemption.redeemedAt,
                    promptShown = true,
                    promptShownAt = redemption.redeemedAt,
                ) else it
            }
            val redemptionArray = redemptionsToJson(listOf(redemption) + getRedemptions())
            val saved = preferences.edit()
                .putString(KEY_WISHES, wishesToJson(updatedWishes))
                .putString(KEY_REDEMPTIONS, redemptionArray)
                .commit()
            check(saved) { "兑换记录保存失败，请再试一次" }
            redemption
        }
    }

    fun getRedemptionForWish(wishId: String): Redemption? =
        getRedemptions().firstOrNull { it.wishId == wishId }

    private fun saveWishes(wishes: List<Wish>): Boolean =
        preferences.edit().putString(KEY_WISHES, wishesToJson(wishes)).commit()

    private fun wishesToJson(wishes: List<Wish>): String {
        val array = JSONArray()
        wishes.forEach { wish ->
            array.put(
                JSONObject()
                    .put("id", wish.id)
                    .put("title", wish.title)
                    .put("requiredSeconds", wish.requiredSeconds)
                    .put("projectIds", JSONArray(wish.projectIds))
                    .put("createdAt", wish.createdAt)
                    .put("promptShown", wish.promptShown)
                    .put("promptShownAt", wish.promptShownAt)
                    .put("redeemedAt", wish.redeemedAt),
            )
        }
        return array.toString()
    }

    @Synchronized
    fun replaceBackupData(data: BackupData): Boolean = preferences.edit()
        .putString(KEY_PROJECTS, projectsToJson(data.projects))
        .putString(KEY_WISHES, wishesToJson(data.wishes))
        .putString(KEY_REDEMPTIONS, redemptionsToJson(data.redemptions))
        .commit()

    private fun projectsToJson(projects: List<FocusProject>): String = JSONArray().apply {
        projects.forEach { item ->
            put(JSONObject().put("id", item.id).put("name", item.name)
                .put("createdAt", item.createdAt).put("colorIndex", item.colorIndex))
        }
    }.toString()

    private fun redemptionsToJson(redemptions: List<Redemption>): String = JSONArray().apply {
        redemptions.forEach { item ->
            put(JSONObject().put("id", item.id).put("wishId", item.wishId)
                .put("wishTitle", item.wishTitle).put("redeemedAt", item.redeemedAt)
                .put("allocations", JSONObject().apply {
                    item.allocations.forEach { (projectId, seconds) -> put(projectId, seconds) }
                }))
        }
    }.toString()

    companion object {
        private const val KEY_PROJECTS = "focus_projects"
        private const val KEY_WISHES = "wishes"
        private const val KEY_REDEMPTIONS = "redemptions"
        private const val PROJECT_COLORS = 5
    }
}
