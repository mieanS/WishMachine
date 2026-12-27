package com.senshi.focus

import android.content.Context

class BackupCoordinator(context: Context) {
    private val appContext = context.applicationContext
    private val focusRepository = FocusRepository(appContext)
    private val wishRepository = WishRepository(appContext)

    fun currentData(): BackupData = BackupData(
        sessions = focusRepository.getSessions(),
        projects = wishRepository.getProjects(),
        wishes = wishRepository.getWishes(),
        redemptions = wishRepository.getRedemptions(),
    )

    fun exportJson(): String {
        val version = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName
        }.getOrNull() ?: "1.1"
        return BackupCodec.encode(currentData(), System.currentTimeMillis(), version)
    }

    fun previewImport(incoming: BackupData): MergeSummary {
        val current = currentData()
        val merged = BackupMerger.merge(current, incoming)
        require(BackupMerger.isConsistent(merged)) {
            "备份与本机已有记录存在关联冲突，没有导入任何内容"
        }
        return BackupMerger.summary(current, incoming)
    }

    /** Validate and merge first. Existing IDs always win; no import action clears the app. */
    @Synchronized
    fun importJson(raw: String): MergeSummary {
        val incoming = BackupCodec.decode(raw)
        val current = currentData()
        val summary = previewImport(incoming)
        if (summary.totalAdded == 0) return summary
        val merged = BackupMerger.merge(current, incoming)
        if (!wishRepository.replaceBackupData(merged)) {
            throw IllegalStateException("项目数据没有保存成功，原有记录仍在，请稍后再试")
        }
        if (!focusRepository.replaceSessions(merged.sessions)) {
            wishRepository.replaceBackupData(current)
            throw IllegalStateException("专注记录没有保存成功，已恢复原有项目数据，请稍后再试")
        }
        return summary
    }
}
