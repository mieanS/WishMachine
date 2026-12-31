package com.senshi.focus

import android.app.Activity
import android.content.res.ColorStateList
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doOnTextChanged
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.senshi.focus.databinding.DialogProjectEditorBinding
import com.senshi.focus.databinding.DialogRedeemWishBinding
import com.senshi.focus.databinding.DialogWishEditorBinding
import com.senshi.focus.databinding.ItemAllocationBinding
import kotlin.math.roundToInt

class WishDialogManager(
    private val activity: Activity,
    private val repository: WishRepository,
    private val onDataChanged: () -> Unit,
    private val onWishCreated: (Wish) -> Unit,
) {
    fun showWishEditor(existingWish: Wish? = null) {
        if (existingWish?.isRedeemed == true) {
            Toast.makeText(activity, "已经实现的愿望会保留原样，留作纪念哦", Toast.LENGTH_SHORT).show()
            return
        }
        val binding = DialogWishEditorBinding.inflate(activity.layoutInflater)
        val selectedProjects = existingWish?.projectIds?.toMutableSet() ?: mutableSetOf()
        var updatingHours = false
        val initialSeconds = existingWish?.requiredSeconds ?: 70L * 3600L
        binding.wishTitleInput.setText(existingWish?.title.orEmpty())
        binding.wishHoursInput.setText(WishMath.hourInput(initialSeconds))
        binding.wishHoursSlider.value = (initialSeconds / 900.0).roundToInt().toFloat().div(4f)
            .coerceIn(binding.wishHoursSlider.valueFrom, binding.wishHoursSlider.valueTo)
        binding.wishHoursValue.text = "${Formatters.hourNumber(initialSeconds)} 小时"

        fun rebuildProjectChecks() {
            binding.wishProjectChecks.removeAllViews()
            val projects = repository.getProjects()
            if (projects.isEmpty()) {
                binding.wishProjectChecks.addView(
                    TextView(activity).apply {
                        text = "还没有学习项目，先新建一个吧"
                        setTextColor(activity.getColor(R.color.muted))
                        textSize = 13f
                        setPadding(4, 12, 4, 12)
                    },
                )
            }
            projects.forEach { project ->
                val checkBox = MaterialCheckBox(activity).apply {
                    text = project.name
                    textSize = 15f
                    minHeight = dp(48)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                    isChecked = project.id in selectedProjects
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) selectedProjects.add(project.id) else selectedProjects.remove(project.id)
                    }
                }
                binding.wishProjectChecks.addView(checkBox)
            }
            FontManager.apply(binding.wishProjectChecks)
        }

        fun showHours(seconds: Long) {
            binding.wishHoursValue.text = "${Formatters.hourNumber(seconds)} 小时"
        }

        fun syncInputToSlider(showError: Boolean = true): Long? {
            val seconds = WishMath.hoursToSeconds(binding.wishHoursInput.text?.toString().orEmpty())
            if (seconds == null) {
                if (showError) {
                    binding.wishHoursLayout.error = "填 0.01–500 之间的数字吧，最小会记为 1 分钟"
                }
                binding.wishHoursValue.text = "—"
            } else {
                binding.wishHoursLayout.error = null
                val quarterHours = (seconds / 900.0).roundToInt() / 4.0
                updatingHours = true
                binding.wishHoursSlider.value = quarterHours.toFloat()
                    .coerceIn(binding.wishHoursSlider.valueFrom, binding.wishHoursSlider.valueTo)
                showHours(seconds)
                updatingHours = false
            }
            return seconds
        }

        binding.wishHoursSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser && !updatingHours) {
                val seconds = (value * 3600L).toLong()
                updatingHours = true
                binding.wishHoursLayout.error = null
                binding.wishHoursInput.setText(WishMath.hourInput(seconds))
                showHours(seconds)
                updatingHours = false
            }
        }
        binding.wishHoursInput.doOnTextChanged { _, _, _, _ ->
            if (!updatingHours) syncInputToSlider(showError = false)
        }
        binding.wishHoursInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) syncInputToSlider()
        }
        binding.wishNewProjectButton.setOnClickListener {
            showProjectEditor { project ->
                selectedProjects.add(project.id)
                rebuildProjectChecks()
            }
        }
        rebuildProjectChecks()

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(if (existingWish == null) "种下一个新愿望" else "编辑这个愿望")
            .setView(binding.root)
            .setNegativeButton("再想想", null)
            .setPositiveButton(if (existingWish == null) "放好愿望" else "保存修改", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = binding.wishTitleInput.text?.toString()?.trim().orEmpty()
                val requiredSeconds = syncInputToSlider()
                var valid = true
                binding.wishTitleLayout.error = null
                binding.wishProjectsError.visibility = android.view.View.GONE
                if (title.isEmpty()) {
                    binding.wishTitleLayout.error = "先告诉我，你想奖励自己什么呀"
                    valid = false
                }
                if (selectedProjects.isEmpty()) {
                    binding.wishProjectsError.text = "至少选一个努力项目，愿望才有地方攒时长哦"
                    binding.wishProjectsError.visibility = android.view.View.VISIBLE
                    valid = false
                }
                if (requiredSeconds == null) valid = false
                if (!valid) return@setOnClickListener

                val wish = if (existingWish == null) {
                    repository.createWish(
                        title = title,
                        requiredSeconds = requiredSeconds!!,
                        projectIds = selectedProjects.toList(),
                    )
                } else {
                    repository.updateWish(
                        wishId = existingWish.id,
                        title = title,
                        requiredSeconds = requiredSeconds!!,
                        projectIds = selectedProjects.toList(),
                    )
                }
                if (wish == null) {
                    val message = if (existingWish == null) "愿望没有保存好，请再试一次" else "修改没有保存好，请再试一次"
                    Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
                } else {
                    dialog.dismiss()
                    onDataChanged()
                    onWishCreated(wish)
                }
            }
        }
        dialog.show()
        FontManager.apply(dialog)
    }

    fun showProjectEditor(project: FocusProject? = null, onSaved: (FocusProject) -> Unit = {}) {
        val binding = DialogProjectEditorBinding.inflate(activity.layoutInflater)
        binding.projectNameInput.setText(project?.name.orEmpty())
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(if (project == null) "新建一个努力项目" else "编辑努力项目")
            .setView(binding.root)
            .setNegativeButton("先不了", null)
            .setPositiveButton(if (project == null) "建好啦" else "保存修改", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = binding.projectNameInput.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    binding.projectNameLayout.error = "给这个项目起个可爱的名字吧"
                    return@setOnClickListener
                }
                val savedProject = if (project == null) {
                    repository.createProject(name)
                } else {
                    repository.updateProject(project.id, name)
                }
                if (savedProject == null) {
                    binding.projectNameLayout.error = "名字太长、与其他项目重复，或没有保存好，请调整后再试"
                } else {
                    dialog.dismiss()
                    onDataChanged()
                    onSaved(savedProject)
                }
            }
        }
        dialog.show()
        FontManager.apply(dialog)
    }

    fun showRedemption(model: WishUiModel) {
        if (model.wish.isRedeemed) {
            showRedeemedDetails(model.wish)
            return
        }
        val binding = DialogRedeemWishBinding.inflate(activity.layoutInflater)
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(model.wish.title)
            .setView(binding.root)
            .setNegativeButton("再等等", null)
            .create()
        val wish = model.wish
        val requiredMinutes = wish.requiredSeconds / 60L
        val stats = repository.getProjectStats().filter { it.project.id in wish.projectIds }
        val sliders = mutableMapOf<String, Slider>()

        binding.redeemSummary.text =
            "这个愿望需要 ${Formatters.hourNumber(wish.requiredSeconds)} 小时。每个项目可以按 1 分钟分配，凑得刚刚好再兑换。"

        fun selectedSeconds(): Long = sliders.values.sumOf { it.value.toLong() * 60L }

        fun updateButton() {
            val selected = selectedSeconds()
            val valid = selected == wish.requiredSeconds && model.progressSeconds >= wish.requiredSeconds
            binding.redeemSelectedTotal.text =
                "已选择 ${Formatters.hourNumber(selected)} / ${Formatters.hourNumber(wish.requiredSeconds)} 小时"
            binding.redeemButton.alpha = if (valid) 1f else 0.55f
            binding.redeemButton.backgroundTintList = ColorStateList.valueOf(
                activity.getColor(if (valid) R.color.forest_700 else R.color.disabled_button),
            )
            binding.redeemButton.text = when {
                valid -> "可以兑换啦"
                selected < wish.requiredSeconds -> "还差 ${Formatters.duration(wish.requiredSeconds - selected)}"
                else -> "多选了 ${Formatters.duration(selected - wish.requiredSeconds)}"
            }
        }

        stats.forEach { stat ->
            val row = ItemAllocationBinding.inflate(activity.layoutInflater, binding.allocationContainer, false)
            val availableMinutes = stat.availableSeconds / 60L
            val maxMinutes = availableMinutes.coerceAtMost(requiredMinutes)
            row.allocationProjectName.text = stat.project.name
            row.allocationSlider.valueFrom = 0f
            row.allocationSlider.valueTo = maxMinutes.coerceAtLeast(1L).toFloat()
            row.allocationSlider.stepSize = 1f
            row.allocationSlider.value = 0f
            row.allocationSlider.isEnabled = maxMinutes > 0L
            row.allocationLabel.text = "分配 0 分钟 · 可用 ${Formatters.hourNumber(stat.availableSeconds)} 小时"
            row.allocationSlider.addOnChangeListener { _, value, _ ->
                row.allocationLabel.text =
                    "分配 ${value.toInt()} 分钟 · 可用 ${Formatters.hourNumber(stat.availableSeconds)} 小时"
                updateButton()
            }
            sliders[stat.project.id] = row.allocationSlider
            binding.allocationContainer.addView(row.root)
        }
        updateButton()

        binding.redeemButton.setOnClickListener {
            val selected = selectedSeconds()
            if (selected != wish.requiredSeconds || model.progressSeconds < wish.requiredSeconds) {
                val message = if (model.progressSeconds < wish.requiredSeconds) {
                    "愿望时长还没攒够，再努力 ${Formatters.duration(wish.requiredSeconds - model.progressSeconds)} 就好啦"
                } else {
                    "选择时长还不够或有点超啦，请调整到刚好 ${Formatters.hourNumber(wish.requiredSeconds)} 小时"
                }
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val allocations = sliders.mapValues { (_, slider) -> slider.value.toLong() * 60L }
                .filterValues { it > 0L }
            val allocationText = allocations.entries.joinToString("\n") { (projectId, seconds) ->
                val name = stats.firstOrNull { it.project.id == projectId }?.project?.name ?: "学习项目"
                "$name：${Formatters.duration(seconds)}"
            }
            MaterialAlertDialogBuilder(activity)
                .setTitle("确认兑换这个小愿望？")
                .setMessage("$allocationText\n\n累计学习时长会保留，只减少可兑换时长。兑换后就能开心地「${wish.title}」啦！")
                .setNegativeButton("再看看", null)
                .setPositiveButton("确认兑换") { _, _ ->
                    repository.redeemWish(wish.id, allocations)
                        .onSuccess {
                            dialog.dismiss()
                            onDataChanged()
                            Toast.makeText(activity, "愿望兑换成功，好好奖励自己吧", Toast.LENGTH_LONG).show()
                        }
                        .onFailure {
                            Toast.makeText(
                                activity,
                                it.message ?: "兑换没有成功，请再试一次",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                }
                .show().also(FontManager::apply)
        }
        dialog.show()
        FontManager.apply(dialog)
    }

    fun showWishReady(wish: Wish) {
        MaterialAlertDialogBuilder(activity)
            .setTitle("许愿券跳出来啦")
            .setMessage("你已经攒够 ${Formatters.duration(wish.requiredSeconds)}，可以为自己「${wish.title}」啦！")
            .setNegativeButton("再等等", null)
            .setPositiveButton("去兑换") { _, _ ->
                repository.getWishUiModels().firstOrNull { it.wish.id == wish.id }?.let(::showRedemption)
            }
            .show().also(FontManager::apply)
    }

    private fun showRedeemedDetails(wish: Wish) {
        val redemption = repository.getRedemptionForWish(wish.id)
        val projectNames = repository.getProjects().associate { it.id to it.name }
        val details = redemption?.allocations?.entries?.joinToString("\n") { (projectId, seconds) ->
            "${projectNames[projectId] ?: "学习项目"}：已兑换 ${Formatters.duration(seconds)}"
        }.orEmpty()
        MaterialAlertDialogBuilder(activity)
            .setTitle("愿望已经实现啦")
            .setMessage(
                "「${wish.title}」\n兑换于 ${Formatters.dateTime(wish.redeemedAt)}\n\n$details\n\n这些已兑换时长已变成灰色，但项目累计学习时长不会减少。",
            )
            .setPositiveButton("知道啦", null)
            .show().also(FontManager::apply)
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()
}
