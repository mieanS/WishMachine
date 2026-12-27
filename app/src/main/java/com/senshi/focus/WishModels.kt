package com.senshi.focus

data class FocusProject(
    val id: String,
    val name: String,
    val createdAt: Long,
    val colorIndex: Int,
)

data class Wish(
    val id: String,
    val title: String,
    val requiredSeconds: Long,
    val projectIds: List<String>,
    val createdAt: Long,
    val promptShown: Boolean = false,
    val promptShownAt: Long = 0L,
    val redeemedAt: Long = 0L,
) {
    val isRedeemed: Boolean get() = redeemedAt > 0L
}

data class Redemption(
    val id: String,
    val wishId: String,
    val wishTitle: String,
    val redeemedAt: Long,
    val allocations: Map<String, Long>,
)

data class ProjectStats(
    val project: FocusProject,
    val totalSeconds: Long,
    val redeemedSeconds: Long,
) {
    val availableSeconds: Long get() = WishMath.availableSeconds(totalSeconds, redeemedSeconds)
}

data class WishUiModel(
    val wish: Wish,
    val progressSeconds: Long,
    val projects: List<FocusProject>,
) {
    val isReady: Boolean get() = wish.isRedeemed || progressSeconds >= wish.requiredSeconds
}
