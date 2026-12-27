package com.senshi.focus

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doOnTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.senshi.focus.databinding.ActivityMainBinding
import com.senshi.focus.databinding.ItemProjectStatsBinding
import com.senshi.focus.databinding.ItemRedemptionBinding
import com.senshi.focus.databinding.ViewCollectionBinding
import com.senshi.focus.databinding.ViewHomeBinding
import com.senshi.focus.databinding.ViewMineBinding
import com.senshi.focus.databinding.ViewRecordsBinding
import com.senshi.focus.databinding.ViewWishBinding
import java.util.Locale

class MainActivity : AppCompatActivity() {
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
    private val wishAdapter = WishAdapter { model -> wishDialogs.showRedemption(model) }
    private var updatingDuration = false
    private var lastActiveStartedAt: Long? = null
    private var completionDialogShowing = false
    private var pendingFocus: PendingFocus? = null
    private var selectedProjectId: String? = null
    private var homeProjects: List<FocusProject> = emptyList()

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        pendingFocus?.let { beginFocus(it.task, it.plannedSeconds, it.projectId) }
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
            val minutes = home.durationInput.text?.toString()?.toIntOrNull()
            var valid = true

            home.taskInputLayout.error = null
            home.durationInputLayout.error = null
            if (task.isEmpty()) {
                home.taskInputLayout.error = "先写下这次要完成的小任务吧"
                valid = false
            }
            if (minutes == null || minutes !in 1..600) {
                home.durationInputLayout.error = "请输入 1–600 之间的分钟数"
                valid = false
            }
            if (!valid) return@setOnClickListener

            hideKeyboard()
            requestFocusStart(task, minutes!! * 60L, selectedProjectId)
        }

        home.stopButton.setOnClickListener {
            val active = repository.getActiveFocus() ?: return@setOnClickListener
            val elapsed = FocusMath.elapsedSeconds(
                active.startedAt,
                System.currentTimeMillis(),
                active.plannedSeconds,
            )
            MaterialAlertDialogBuilder(this)
                .setTitle("要提前收下这段时间吗？")
                .setMessage("已经专注 ${Formatters.duration(elapsed)}，结束后会好好存进记录里。")
                .setNegativeButton("再坚持一下", null)
                .setPositiveButton("结束并记录") { _, _ ->
                    FocusTimerService.stop(this)
                    handler.postDelayed({ refreshAll(); updateFocusState() }, 250L)
                }
                .show()
        }

        wish.addWishButton.setOnClickListener { wishDialogs.showWishEditor() }
        mine.mineNewProjectButton.setOnClickListener { wishDialogs.showNewProject() }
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
                    wishDialogs.showNewProject { project ->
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
            ArrayAdapter(this, android.R.layout.simple_list_item_1, options),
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

    private fun requestFocusStart(task: String, plannedSeconds: Long, projectId: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingFocus = PendingFocus(task, plannedSeconds, projectId)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            beginFocus(task, plannedSeconds, projectId)
        }
    }

    private fun beginFocus(task: String, plannedSeconds: Long, projectId: String?) {
        if (FocusTimerService.start(this, task, plannedSeconds, projectId)) {
            refreshAll()
            updateFocusState()
        } else {
            Toast.makeText(this, "计时没有启动成功，再试一次吧", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateFocusState() {
        var active = repository.getActiveFocus()
        if (active != null && FocusMath.remainingSeconds(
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
            val remaining = FocusMath.remainingSeconds(
                active.startedAt,
                System.currentTimeMillis(),
                active.plannedSeconds,
            )
            home.countdownText.text = Formatters.countdown(remaining)
            home.timerProgress.progress = ((remaining * 1000L) / active.plannedSeconds)
                .toInt().coerceIn(0, 1000)
            if (firstRender) refreshAll()
        } else {
            val previousStartedAt = lastActiveStartedAt
            lastActiveStartedAt = null
            home.setupCard.visibility = View.VISIBLE
            home.timerCard.visibility = View.GONE
            if (previousStartedAt != null) {
                refreshAll()
                val latest = repository.getSessions().firstOrNull { it.startedAt == previousStartedAt }
                latest?.let { session ->
                    if (session.completed) showCompletion(session)
                }
            }
        }
    }

    private fun refreshAll() {
        val summary = repository.getSummary()
        val sessions = repository.getSessions()
        val projects = wishRepository.getProjects()
        val unlocked = FocusMath.isUnlocked(summary.totalSeconds)
        val progress = FocusMath.unlockProgress(summary.totalSeconds)
        val remaining = FocusMath.remainingToUnlock(summary.totalSeconds)

        refreshHomeProjects()
        home.homeDate.text = Formatters.today()
        home.totalHours.text = Formatters.totalHours(summary.totalSeconds)
        home.todaySummary.text = "今天 ${Formatters.duration(summary.todaySeconds)}"
        home.homeUnlockProgress.progress = progress
        home.homeUnlockText.text = if (unlocked) {
            "星愿树已点亮，谢谢一直没有放弃的你"
        } else {
            "再专注 ${Formatters.duration(remaining)}，点亮星愿树"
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
            "已积累 ${Formatters.duration(summary.totalSeconds)} / 共 168 小时"
        renderTree(unlocked, remaining, repository.getUnlockedAt())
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
    }

    private fun renderTree(unlocked: Boolean, remaining: Long, unlockedAt: Long) {
        if (unlocked) {
            collection.treeImage.clearColorFilter()
            collection.treeImage.alpha = 1f
            collection.treeStatus.text = "星愿树 · 已点亮"
            collection.treeDescription.text = "你用持续的专注，唤醒了树梢的星光。\n这张原创插画是当前版本的占位图鉴。"
            collection.treeUnlockDate.text = if (unlockedAt > 0L) {
                "点亮于 ${Formatters.fullDate(unlockedAt)}"
            } else {
                "累计专注已达 168 小时"
            }
        } else {
            val grayscale = ColorMatrix().apply { setSaturation(0f) }
            collection.treeImage.colorFilter = ColorMatrixColorFilter(grayscale)
            collection.treeImage.alpha = 0.48f
            collection.treeStatus.text = "星愿树 · 尚未点亮"
            collection.treeDescription.text = "累计专注满 168 小时，\n就能让这颗小树缀满星光。"
            collection.treeUnlockDate.text = "再专注 ${Formatters.duration(remaining)}即可点亮"
        }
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
            .setTitle(if (readyWish == null) "这段专注完成啦" else "努力和愿望一起达成啦")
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
            .show()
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

    private data class PendingFocus(val task: String, val plannedSeconds: Long, val projectId: String?)

    companion object {
        const val EXTRA_WISH_ID = "com.senshi.focus.EXTRA_WISH_ID"
    }
}
