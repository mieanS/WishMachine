package com.senshi.focus

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.doOnTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.senshi.focus.databinding.ActivityMainBinding
import com.senshi.focus.databinding.DialogTreeOverviewBinding
import com.senshi.focus.databinding.ItemProjectStatsBinding
import com.senshi.focus.databinding.ItemRedemptionBinding
import com.senshi.focus.databinding.ItemTreeOverviewBinding
import com.senshi.focus.databinding.ViewCollectionBinding
import com.senshi.focus.databinding.ViewHomeBinding
import com.senshi.focus.databinding.ViewMineBinding
import com.senshi.focus.databinding.ViewRecordsBinding
import com.senshi.focus.databinding.ViewWishBinding
import java.util.Locale

class MainActivity : BaseActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var home: ViewHomeBinding
    private lateinit var records: ViewRecordsBinding
    private lateinit var wish: ViewWishBinding
    private lateinit var collection: ViewCollectionBinding
    private lateinit var mine: ViewMineBinding
    private lateinit var repository: FocusRepository
    private lateinit var wishRepository: WishRepository
    private lateinit var wishDialogs: WishDialogManager

    private val handler = Handler(Looper.getMainLooper())
    private val sessionAdapter = FocusSessionAdapter()
    private val wishAdapter = WishAdapter(
        onWishClick = { model -> wishDialogs.showRedemption(model) },
        onWishEdit = { model -> wishDialogs.showWishEditor(model.wish) },
    )
    private var updatingDuration = false
    private var lastActiveStartedAt: Long? = null
    private var completionDialogShowing = false
    private var pendingFocus: PendingFocus? = null
    private var selectedProjectId: String? = null
    private var homeProjects: List<FocusProject> = emptyList()

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        pendingFocus?.let { beginFocus(it.task, it.plannedSeconds, it.projectId, it.timerMode) }
        pendingFocus = null
    }

    private val ticker = object : Runnable {
        override fun run() {
            updateFocusState()
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = FocusRepository(this)
        wishRepository = WishRepository(this)
        wishDialogs = WishDialogManager(
            activity = this,
            repository = wishRepository,
            onDataChanged = { refreshAll() },
            onWishCreated = { createdWish ->
                binding.bottomNavigation.selectedItemId = R.id.nav_wish
                val model = wishRepository.getWishUiModels().firstOrNull { it.wish.id == createdWish.id }
                if (model?.isReady == true) wishDialogs.showWishReady(createdWish)
            },
        )

        home = ViewHomeBinding.inflate(layoutInflater, binding.pageContainer, false)
        records = ViewRecordsBinding.inflate(layoutInflater, binding.pageContainer, false)
        wish = ViewWishBinding.inflate(layoutInflater, binding.pageContainer, false)
        collection = ViewCollectionBinding.inflate(layoutInflater, binding.pageContainer, false)
        mine = ViewMineBinding.inflate(layoutInflater, binding.pageContainer, false)
        listOf(home.root, records.root, wish.root, collection.root, mine.root).forEach {
            binding.pageContainer.addView(it)
        }

        records.recordsList.layoutManager = LinearLayoutManager(this)
        records.recordsList.adapter = sessionAdapter
        wish.wishList.layoutManager = LinearLayoutManager(this)
        wish.wishList.adapter = wishAdapter

        setupDurationControls()
        setupProjectControls()
        setupActions()
        setupNavigation()
        refreshAll()
        updateFocusState()
        handleWishIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWishIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun setupActions() {
        home.startButton.setOnClickListener {
            val task = home.taskInput.text?.toString()?.trim().orEmpty()
            val mode = if (home.chipCountUp.isChecked) TimerMode.COUNT_UP else TimerMode.COUNTDOWN
            val minutes = if (mode == TimerMode.COUNT_UP) {
                0
            } else {
                home.durationInput.text?.toString()?.toIntOrNull()
            }
            var valid = true

            home.taskInputLayout.error = null
            home.durationInputLayout.error = null
            if (task.isEmpty()) {
                home.taskInputLayout.error = "先写下这次要完成的小任务吧"
                valid = false
            }
            if (mode == TimerMode.COUNTDOWN && (minutes == null || minutes !in 1..600)) {
                home.durationInputLayout.error = "请输入 1–600 之间的分钟数"
                valid = false
            }
            if (!valid) return@setOnClickListener

            hideKeyboard()
            requestFocusStart(task, minutes!! * 60L, selectedProjectId, mode)
        }

        home.stopButton.setOnClickListener {
            val active = repository.getActiveFocus() ?: return@setOnClickListener
            val elapsed = FocusMath.elapsedSeconds(
                active.startedAt,
                System.currentTimeMillis(),
                active.plannedSeconds,
            )
            MaterialAlertDialogBuilder(this)
                .setTitle(if (active.isCountUp) "要收下这段正计时吗？" else "要提前收下这段时间吗？")
                .setMessage("已经专注 ${Formatters.duration(elapsed)}，结束后会好好存进记录里。")
                .setNegativeButton("再坚持一下", null)
                .setPositiveButton("结束并记录") { _, _ ->
                    FocusTimerService.stop(this)
                    handler.postDelayed({ refreshAll(); updateFocusState() }, 250L)
                }
                .show().also(FontManager::apply)
        }

        wish.addWishButton.setOnClickListener { wishDialogs.showWishEditor() }
        collection.collectionOverviewButton.setOnClickListener { showTreeOverview() }
        mine.mineNewProjectButton.setOnClickListener { wishDialogs.showProjectEditor() }
        mine.mineCalendarButton.setOnClickListener {
            startActivity(Intent(this, StatsActivity::class.java))
        }
        mine.mineDataTransferButton.setOnClickListener {
            startActivity(Intent(this, DataTransferActivity::class.java))
        }
        mine.fontChoice.setOnCheckedChangeListener { _, checkedId ->
            val cute = checkedId == R.id.cuteFontOption
            if (cute != FontManager.useCuteFont(this)) {
                FontManager.setUseCuteFont(this, cute)
                FontManager.apply(binding.root)
            }
        }
        mine.authorGithubButton.setOnClickListener {
            openAuthorIntent(
                Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.author_github_url))),
                getString(R.string.author_browser_unavailable),
            )
        }
        mine.authorEmailButton.setOnClickListener {
            openAuthorIntent(
                Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${getString(R.string.author_email)}")),
                getString(R.string.author_email_unavailable),
            )
        }
    }

    private fun openAuthorIntent(intent: Intent, unavailableMessage: String) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, unavailableMessage, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            showPage(item.itemId)
            true
        }
        binding.bottomNavigation.selectedItemId = R.id.nav_focus
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.bottomNavigation.selectedItemId != R.id.nav_focus) {
                    binding.bottomNavigation.selectedItemId = R.id.nav_focus
                } else {
                    finish()
                }
            }
        })
    }

    private fun setupProjectControls() {
        home.projectInput.setOnItemClickListener { _, _, position, _ ->
            when {
                position == 0 -> {
                    selectedProjectId = null
                    refreshHomeProjects()
                }
                position <= homeProjects.size -> {
                    val project = homeProjects[position - 1]
                    selectedProjectId = project.id
                    home.taskInput.setText(project.name)
                    home.taskInput.setSelection(home.taskInput.text?.length ?: 0)
                    refreshHomeProjects()
                }
                else -> {
                    refreshHomeProjects()
                    wishDialogs.showProjectEditor { project ->
                        selectedProjectId = project.id
                        home.taskInput.setText(project.name)
                        refreshHomeProjects()
                    }
                }
            }
        }
    }

    private fun refreshHomeProjects() {
        homeProjects = wishRepository.getProjects()
        if (homeProjects.none { it.id == selectedProjectId }) selectedProjectId = null
        val options = buildList {
            add("不关联项目")
            homeProjects.forEach { add(it.name) }
            add("＋ 新建学习项目…")
        }
        home.projectInput.setAdapter(
            FontArrayAdapter(this, android.R.layout.simple_list_item_1, options),
        )
        val selectedName = homeProjects.firstOrNull { it.id == selectedProjectId }?.name ?: "不关联项目"
        home.projectInput.setText(selectedName, false)
    }

    private fun setupDurationControls() {
        val presetMinutes = mapOf(
            R.id.chip25 to 25,
            R.id.chip45 to 45,
            R.id.chip60 to 60,
            R.id.chip90 to 90,
        )
        home.timerModeChips.setOnCheckedStateChangeListener { _, _ ->
            val countUp = home.chipCountUp.isChecked
            home.durationSettings.visibility = if (countUp) View.GONE else View.VISIBLE
            home.startButton.text = if (countUp) "开始正计时" else "开始专注"
        }
        home.durationChips.setOnCheckedStateChangeListener { _, checkedIds ->
            val minutes = checkedIds.firstOrNull()?.let(presetMinutes::get) ?: return@setOnCheckedStateChangeListener
            if (home.durationInput.text?.toString() != minutes.toString()) {
                updatingDuration = true
                home.durationInput.setText(minutes.toString())
                home.durationInput.setSelection(home.durationInput.text?.length ?: 0)
                updatingDuration = false
            }
        }
        home.durationInput.doOnTextChanged { _, _, _, _ ->
            if (!updatingDuration && home.durationInput.hasFocus()) {
                home.durationChips.clearCheck()
            }
        }
    }

    private fun requestFocusStart(
        task: String,
        plannedSeconds: Long,
        projectId: String?,
        timerMode: TimerMode,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingFocus = PendingFocus(task, plannedSeconds, projectId, timerMode)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            beginFocus(task, plannedSeconds, projectId, timerMode)
        }
    }

    private fun beginFocus(task: String, plannedSeconds: Long, projectId: String?, timerMode: TimerMode) {
        if (FocusTimerService.start(this, task, plannedSeconds, projectId, timerMode)) {
            refreshAll()
            updateFocusState()
        } else {
            Toast.makeText(this, "计时没有启动成功，再试一次吧", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateFocusState() {
        var active = repository.getActiveFocus()
        if (active != null && !active.isCountUp && FocusMath.remainingSeconds(
                active.startedAt,
                System.currentTimeMillis(),
                active.plannedSeconds,
            ) <= 0L
        ) {
            repository.finishActive(completed = true)
            active = null
        }

        if (active != null) {
            val firstRender = lastActiveStartedAt != active.startedAt
            lastActiveStartedAt = active.startedAt
            home.setupCard.visibility = View.GONE
            home.timerCard.visibility = View.VISIBLE
            home.timerTask.text = active.task
            val elapsed = FocusMath.elapsedSeconds(active.startedAt, System.currentTimeMillis(), active.plannedSeconds)
            if (active.isCountUp) {
                home.timerModeBadge.text = "正在正计时"
                home.countdownText.text = Formatters.countdown(elapsed)
                home.timerRemainingLabel.text = "已经专注"
                home.timerProgress.progress = ((elapsed % 3600L) * 1000L / 3600L).toInt()
                home.stopButton.text = "结束正计时并记录"
            } else {
                val remaining = FocusMath.remainingSeconds(
                    active.startedAt,
                    System.currentTimeMillis(),
                    active.plannedSeconds,
                )
                home.timerModeBadge.text = "正在倒计时"
                home.countdownText.text = Formatters.countdown(remaining)
                home.timerRemainingLabel.text = "剩余时间"
                home.timerProgress.progress = ((remaining * 1000L) / active.plannedSeconds)
                    .toInt().coerceIn(0, 1000)
                home.stopButton.text = "提前结束"
            }
            if (firstRender) refreshAll()
        } else {
            val previousStartedAt = lastActiveStartedAt
            lastActiveStartedAt = null
            home.setupCard.visibility = View.VISIBLE
            home.timerCard.visibility = View.GONE
            if (previousStartedAt != null) {
                refreshAll()
                val latest = repository.getSessions().firstOrNull { it.startedAt == previousStartedAt }
                latest?.let(::showCompletion)
            }
        }
    }

    private fun refreshAll() {
        val summary = repository.getSummary()
        val sessions = repository.getSessions()
        val projects = wishRepository.getProjects()
        val forest = TreeMath.forest(summary.totalSeconds)
        val currentTree = forest.current
        val progress = currentTree.progress
        val remaining = (currentTree.requiredSeconds - currentTree.progressSeconds).coerceAtLeast(0L)

        refreshHomeProjects()
        home.homeDate.text = Formatters.today()
        home.totalHours.text = Formatters.totalHours(summary.totalSeconds)
        home.todaySummary.text = "今天 ${Formatters.duration(summary.todaySeconds)}"
        home.homeUnlockProgress.progress = progress
        home.homeUnlockText.text = if (forest.allUnlocked) {
            "十棵星愿树都亮起来啦，谢谢你一直在认真生活"
        } else {
            "再专注 ${Formatters.duration(remaining)}，点亮第 ${currentTree.index + 1} 棵星愿树"
        }

        sessionAdapter.setProjectNames(projects.associate { it.id to it.name })
        records.recordsToday.text = Formatters.duration(summary.todaySeconds)
        records.recordsCount.text = "${summary.sessionCount} 次"
        records.recordsSubtitle.text = if (sessions.isEmpty()) {
            "每一分钟，都是送给愿望的小星星"
        } else {
            "累计 ${Formatters.duration(summary.totalSeconds)}，慢慢走也很了不起"
        }
        sessionAdapter.submitList(sessions)
        records.recordsEmpty.visibility = if (sessions.isEmpty()) View.VISIBLE else View.GONE
        records.recordsList.visibility = if (sessions.isEmpty()) View.GONE else View.VISIBLE

        val wishModels = wishRepository.getWishUiModels()
        wishAdapter.submitList(wishModels)
        wish.wishEmpty.visibility = if (wishModels.isEmpty()) View.VISIBLE else View.GONE
        wish.wishList.visibility = if (wishModels.isEmpty()) View.GONE else View.VISIBLE

        collection.collectionProgress.progress = progress
        collection.collectionPercent.text = String.format(Locale.SIMPLIFIED_CHINESE, "%.1f%%", progress / 10.0)
        collection.collectionProgressText.text =
            "本棵 ${Formatters.duration(currentTree.progressSeconds)} / 168 小时 · 已点亮 ${forest.unlockedCount}/10"
        renderTree(forest)
        renderMine()
    }

    private fun renderMine() {
        val stats = wishRepository.getProjectStats()
        val redemptions = wishRepository.getRedemptions()
        val projectNames = stats.associate { it.project.id to it.project.name }
        val colors = listOf(
            R.color.wish_pink,
            R.color.wish_mint,
            R.color.wish_yellow,
            R.color.wish_lavender,
            R.color.wish_blue,
        )
        mine.mineTotal.text = Formatters.duration(stats.sumOf { it.totalSeconds })
        mine.mineWishCount.text = "已经实现 ${redemptions.size} 个愿望"
        mine.mineProjectContainer.removeAllViews()
        mine.mineProjectsEmpty.visibility = if (stats.isEmpty()) View.VISIBLE else View.GONE
        stats.forEach { stat ->
            val item = ItemProjectStatsBinding.inflate(layoutInflater, mine.mineProjectContainer, false)
            item.projectName.text = stat.project.name
            item.projectEditButton.setOnClickListener { wishDialogs.showProjectEditor(stat.project) }
            item.projectTotal.text = "累计 ${Formatters.duration(stat.totalSeconds)}"
            item.projectAvailable.text = "可兑换 ${Formatters.duration(stat.availableSeconds)}"
            item.projectRedeemed.text = "已兑换 ${Formatters.duration(stat.redeemedSeconds)}"
            item.projectColorDot.backgroundTintList = ColorStateList.valueOf(
                getColor(colors[stat.project.colorIndex % colors.size]),
            )
            if (stat.redeemedSeconds > 0L) {
                item.projectRedeemed.paintFlags = item.projectRedeemed.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            }
            mine.mineProjectContainer.addView(item.root)
        }

        mine.mineRedemptionContainer.removeAllViews()
        mine.mineRedemptionsEmpty.visibility = if (redemptions.isEmpty()) View.VISIBLE else View.GONE
        redemptions.forEach { redemption ->
            val item = ItemRedemptionBinding.inflate(layoutInflater, mine.mineRedemptionContainer, false)
            item.redemptionTitle.text = "兑换了「${redemption.wishTitle}」"
            item.redemptionDate.text = Formatters.dateTime(redemption.redeemedAt)
            item.redemptionAllocations.text = redemption.allocations.entries.joinToString("\n") { (projectId, seconds) ->
                "${projectNames[projectId] ?: "学习项目"} · ${Formatters.duration(seconds)}（已兑换）"
            }
            mine.mineRedemptionContainer.addView(item.root)
        }
        if (FontManager.useCuteFont(this) != mine.cuteFontOption.isChecked) {
            if (FontManager.useCuteFont(this)) mine.cuteFontOption.isChecked = true
            else mine.systemFontOption.isChecked = true
        }
        FontManager.apply(mine.root)
    }

    private fun renderTree(forest: ForestProgress) {
        val tree = forest.current
        collection.treeImage.setTree(tree.definition, tree.fraction)
        collection.collectionBadge.text = "图鉴 %03d · 共 10 棵".format(tree.index + 1)
        collection.treeStatus.text = "${tree.definition.name} · ${if (tree.unlocked) "已点亮" else "正在积累"}"
        collection.treeDescription.text = tree.definition.description
        collection.treeUnlockDate.text = when {
            forest.allUnlocked -> "十棵星愿树全部点亮，整片小森林都在为你发光"
            tree.unlocked -> "这一棵已经亮起来啦，下一棵星愿树正等着你"
            else -> "再专注 ${Formatters.duration(tree.requiredSeconds - tree.progressSeconds)} 即可点亮本棵"
        }
    }

    private fun showTreeOverview() {
        val overviewBinding = DialogTreeOverviewBinding.inflate(layoutInflater)
        val forest = TreeMath.forest(repository.getSummary().totalSeconds)
        forest.trees.forEach { tree ->
            val item = ItemTreeOverviewBinding.inflate(
                layoutInflater,
                overviewBinding.treeOverviewContainer,
                false,
            )
            item.overviewTreeImage.setTree(tree.definition, tree.fraction)
            item.overviewTreeName.text = "%02d · %s".format(tree.index + 1, tree.definition.name)
            item.overviewTreeProgress.progress = tree.progress
            item.overviewTreeProgressText.text = when {
                tree.unlocked -> "已点亮 · 168 小时"
                tree.index > forest.unlockedCount -> "尚未解锁 · 先点亮前一棵"
                else -> "${Formatters.duration(tree.progressSeconds)} / 168 小时"
            }
            overviewBinding.treeOverviewContainer.addView(item.root)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("星愿树图鉴总览")
            .setMessage("每累计专注 168 小时点亮一棵，顺序成长，不会跳级哦。")
            .setView(overviewBinding.root)
            .setPositiveButton("回去继续努力", null)
            .show().also(FontManager::apply)
    }

    private fun showCompletion(session: FocusSession) {
        if (completionDialogShowing || isFinishing || isDestroyed) return
        val newlyReady = wishRepository.getNewlyEligibleWishes(session.projectId)
        newlyReady.forEach { wishRepository.markPromptShown(it.id, session.endedAt) }
        val readyWishes = (newlyReady + wishRepository.getWishes().filter {
            it.promptShownAt == session.endedAt && !it.isRedeemed
        }).distinctBy { it.id }
        val readyWish = readyWishes.firstOrNull()

        completionDialogShowing = true
        val message = buildString {
            append("${session.task}\n\n${Formatters.duration(session.focusedSeconds)}已经存好啦。 ")
            if (readyWish != null) {
                append("\n\n许愿券也跳出来啦！现在可以为自己「${readyWish.title}」啦。")
            }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(
                when {
                    readyWish != null -> "努力和愿望一起达成啦"
                    session.timerMode == TimerMode.COUNT_UP -> "这段正计时收好啦"
                    session.completed -> "这段专注完成啦"
                    else -> "这段时间已经收好啦"
                },
            )
            .setMessage(message)
            .setCancelable(false)
            .setNegativeButton("先歇一会儿", null)
            .setPositiveButton(if (readyWish == null) "看看记录" else "看看许愿券") { _, _ ->
                if (readyWish == null) {
                    binding.bottomNavigation.selectedItemId = R.id.nav_records
                } else {
                    binding.bottomNavigation.selectedItemId = R.id.nav_wish
                    binding.root.post {
                        wishRepository.getWishUiModels()
                            .firstOrNull { it.wish.id == readyWish.id }
                            ?.let(wishDialogs::showRedemption)
                    }
                }
            }
            .setOnDismissListener { completionDialogShowing = false }
            .show().also(FontManager::apply)
    }

    private fun handleWishIntent(intent: Intent) {
        val wishId = intent.getStringExtra(EXTRA_WISH_ID) ?: return
        intent.removeExtra(EXTRA_WISH_ID)
        binding.bottomNavigation.selectedItemId = R.id.nav_wish
        binding.root.post {
            wishRepository.getWishUiModels()
                .firstOrNull { it.wish.id == wishId }
                ?.let(wishDialogs::showRedemption)
        }
    }

    private fun showPage(itemId: Int) {
        home.root.visibility = if (itemId == R.id.nav_focus) View.VISIBLE else View.GONE
        records.root.visibility = if (itemId == R.id.nav_records) View.VISIBLE else View.GONE
        wish.root.visibility = if (itemId == R.id.nav_wish) View.VISIBLE else View.GONE
        collection.root.visibility = if (itemId == R.id.nav_collection) View.VISIBLE else View.GONE
        mine.root.visibility = if (itemId == R.id.nav_mine) View.VISIBLE else View.GONE
        if (itemId != R.id.nav_focus) refreshAll()
    }

    private fun hideKeyboard() {
        currentFocus?.let {
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0)
            it.clearFocus()
        }
    }

    private data class PendingFocus(
        val task: String,
        val plannedSeconds: Long,
        val projectId: String?,
        val timerMode: TimerMode,
    )

    companion object {
        const val EXTRA_WISH_ID = "com.senshi.focus.EXTRA_WISH_ID"
    }
}
