package com.senshi.focus

/** Ten original tree designs, drawn locally without external images or network access. */
object TreeCatalog {
    val trees = listOf(
        TreeDefinition("嫩芽星愿树", "第一颗小星星，从你开始认真学习那天发芽。", "#75AD82", "#EFBF63", 0),
        TreeDefinition("薄荷星愿树", "清清亮亮的薄荷叶，收藏每一次心平气和。", "#68B5A3", "#F2CD73", 1),
        TreeDefinition("蜜桃星愿树", "甜甜的颜色，奖励认真又可爱的你。", "#E99D9F", "#F6CC75", 2),
        TreeDefinition("云朵星愿树", "把忙碌剪成一朵云，让努力轻轻落地。", "#8CAFC7", "#FFF0AF", 3),
        TreeDefinition("向日葵星愿树", "朝着目标一点点靠近，也是在向着太阳。", "#C7AE63", "#ED985F", 4),
        TreeDefinition("紫藤星愿树", "不着急开花，先让每一天都留下温柔的颜色。", "#AE96C4", "#EBC2D9", 5),
        TreeDefinition("柑橘星愿树", "酸酸甜甜的日子里，也能结出小小的成果。", "#8DB376", "#F2AD5F", 6),
        TreeDefinition("雪花星愿树", "安静积累的时光，会变成枝头亮晶晶的雪花。", "#80B6B5", "#D6E8F4", 7),
        TreeDefinition("晚霞星愿树", "今天也很努力呀，把温柔的晚霞送给你。", "#D78B93", "#F4BB82", 8),
        TreeDefinition("星河星愿树", "十段坚持汇成星河，谢谢你始终没有放弃。", "#737EAC", "#F3CD6C", 9),
    )
}

data class TreeDefinition(
    val name: String,
    val description: String,
    val leafColor: String,
    val accentColor: String,
    val variant: Int,
)

data class TreeProgress(
    val index: Int,
    val definition: TreeDefinition,
    val progressSeconds: Long,
    val unlocked: Boolean,
) {
    val requiredSeconds: Long get() = FocusMath.UNLOCK_SECONDS
    val progress: Int get() = FocusMath.unlockProgress(progressSeconds)
    val fraction: Float get() = progress / 1000f
}

data class ForestProgress(
    val trees: List<TreeProgress>,
    val currentIndex: Int,
    val unlockedCount: Int,
) {
    val current: TreeProgress get() = trees[currentIndex]
    val allUnlocked: Boolean get() = unlockedCount == trees.size
}

object TreeMath {
    fun forest(totalFocusedSeconds: Long): ForestProgress {
        val total = totalFocusedSeconds.coerceAtLeast(0L)
        val trees = TreeCatalog.trees.mapIndexed { index, definition ->
            val start = index * FocusMath.UNLOCK_SECONDS
            val progress = (total - start).coerceIn(0L, FocusMath.UNLOCK_SECONDS)
            TreeProgress(index, definition, progress, progress >= FocusMath.UNLOCK_SECONDS)
        }
        val count = trees.count { it.unlocked }
        return ForestProgress(trees, count.coerceAtMost(trees.lastIndex), count)
    }
}
