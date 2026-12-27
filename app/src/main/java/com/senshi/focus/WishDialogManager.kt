package com.senshi.focus

import android.app.Activity
import android.content.res.ColorStateList
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.senshi.focus.databinding.DialogProjectEditorBinding
import com.senshi.focus.databinding.DialogRedeemWishBinding
import com.senshi.focus.databinding.DialogWishEditorBinding
import com.senshi.focus.databinding.ItemAllocationBinding

class WishDialogManager(
    private val activity: Activity,
    private val repository: WishRepository,
    private val onDataChanged: () -> Unit,
    private val onWishCreated: (Wish) -> Unit,
) {
    fun showWishEditor() {
        val binding = DialogWishEditorBinding.inflate(activity.layoutInflater)
        val selectedProjects = mutableSetOf<String>()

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
        }

        binding.wishHoursSlider.addOnChangeListener { _, value, _ ->
            binding.wishHoursValue.text = "${value.toInt()} 小时"
        }
        binding.wishNewProjectButton.setOnClickListener {
            showNewProject { project ->
                selectedProjects.add(project.id)
                rebuildProjectChecks()
            }
        }
        rebuildProjectChecks()

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("种下一个新愿望")
            .setView(binding.root)
            .setNegativeButton("再想想", null)
            .setPositiveButton("放好愿望", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = binding.wishTitleInput.text?.toString()?.trim().orEmpty()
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
                if (!valid) return@setOnClickListener

                val wish = repository.createWish(
                    title = title,
                    requiredSeconds = binding.wishHoursSlider.value.toLong() * 3600L,
                    projectIds = selectedProjects.toList(),
                )
                if (wish == null) {
                    Toast.makeText(activity, "愿望没有保存好，请再试一次", Toast.LENGTH_SHORT).show()
                } else {
                    dialog.dismiss()
                    onDataChanged()
                    onWishCreated(wish)
                }
            }
        }
        dialog.show()
    }

    fun showNewProject(onCreated: (FocusProject) -> Unit = {}) {
        val binding = DialogProjectEditorBinding.inflate(activity.layoutInflater)
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("新建一个努力项目")
            .setView(binding.root)
            .setNegativeButton("先不了", null)
            .setPositiveButton("建好啦", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = binding.projectNameInput.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    binding.projectNameLayout.error = "给这个项目起个可爱的名字吧"
                    return@setOnClickListener
                }
                val project = repository.createProject(name)
                if (project == null) {
                    binding.projectNameLayout.error = "名字有点长或没有保存好，请调整后再试"
                } else {
                    dialog.dismiss()
                    onDataChanged()
                    onCreated(project)
                }
            }
        }
        dialog.show()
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
        val requiredHours = wish.requiredSeconds / 3600L
        val stats = repository.getProjectStats().filter { it.project.id in wish.projectIds }
        val sliders = mutableMapOf<String, com.google.android.material.slider.Slider>()

        binding.redeemSummary.text =
            "这个愿望需要 ${Formatters.hourNumber(wish.requiredSeconds)} 小时。拖动滑杆，决定每个项目拿出多少可兑换时长。"

        fun selectedHours(): Long = sliders.values.sumOf { it.value.toLong() }

        fun updateButton() {
            val selected = selectedHours()
            val valid = selected == requiredHours && model.progressSeconds >= wish.requiredSeconds
            binding.redeemSelectedTotal.text = "已选择 $selected / $requiredHours 小时"
            binding.redeemButton.alpha = if (valid) 1f else 0.55f
            binding.redeemButton.backgroundTintList = ColorStateList.valueOf(
                activity.getColor(if (valid) R.color.forest_700 else R.color.disabled_button),
            )
            binding.redeemButton.text = when {
                valid -> "可以兑换啦"
                selected < requiredHours -> "还差 ${requiredHours - selected} 小时"
                else -> "多选了 ${selected - requiredHours} 小时"
            }
        }

        stats.forEach { stat ->
            val row = ItemAllocationBinding.inflate(activity.layoutInflater, binding.allocationContainer, false)
            val availableHours = stat.availableSeconds / 3600L
            val maxHours = availableHours.coerceAtMost(requiredHours)
            row.allocationProjectName.text = stat.project.name
            row.allocationSlider.valueFrom = 0f
            row.allocationSlider.valueTo = maxHours.coerceAtLeast(1L).toFloat()
            row.allocationSlider.stepSize = 1f
            row.allocationSlider.value = 0f
            row.allocationSlider.isEnabled = maxHours > 0L
            row.allocationLabel.text = "分配 0 小时 · 可用 ${Formatters.hourNumber(stat.availableSeconds)} 小时"
            row.allocationSlider.addOnChangeListener { _, value, _ ->
                row.allocationLabel.text =
                    "分配 ${value.toInt()} 小时 · 可用 ${Formatters.hourNumber(stat.availableSeconds)} 小时"
                updateButton()
            }
            sliders[stat.project.id] = row.allocationSlider
            binding.allocationContainer.addView(row.root)
        }
        updateButton()

        binding.redeemButton.setOnClickListener {
            val selected = selectedHours()
            if (selected != requiredHours || model.progressSeconds < wish.requiredSeconds) {
                val message = if (model.progressSeconds < wish.requiredSeconds) {
                    "愿望时长还没攒够，再努力 ${Formatters.duration(wish.requiredSeconds - model.progressSeconds)} 就好啦"
                } else {
                    "选择时长还不够或有点超啦，请调整到刚好 $requiredHours 小时"
                }
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val allocations = sliders.mapValues { (_, slider) -> slider.value.toLong() * 3600L }
                .filterValues { it > 0L }
            val allocationText = allocations.entries.joinToString("\n") { (projectId, seconds) ->
                val name = stats.firstOrNull { it.project.id == projectId }?.project?.name ?: "学习项目"
                "$name：${Formatters.hourNumber(seconds)} 小时"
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
                .show()
        }
        dialog.show()
    }

    fun showWishReady(wish: Wish) {
        MaterialAlertDialogBuilder(activity)
            .setTitle("许愿券跳出来啦")
            .setMessage("你已经攒够 ${Formatters.hourNumber(wish.requiredSeconds)} 小时，可以为自己「${wish.title}」啦！")
            .setNegativeButton("再等等", null)
            .setPositiveButton("去兑换") { _, _ ->
                repository.getWishUiModels().firstOrNull { it.wish.id == wish.id }?.let(::showRedemption)
            }
            .show()
    }

    private fun showRedeemedDetails(wish: Wish) {
        val redemption = repository.getRedemptionForWish(wish.id)
        val projectNames = repository.getProjects().associate { it.id to it.name }
        val details = redemption?.allocations?.entries?.joinToString("\n") { (projectId, seconds) ->
            "${projectNames[projectId] ?: "学习项目"}：已兑换 ${Formatters.hourNumber(seconds)} 小时"
        }.orEmpty()
        MaterialAlertDialogBuilder(activity)
            .setTitle("愿望已经实现啦")
            .setMessage(
                "「${wish.title}」\n兑换于 ${Formatters.dateTime(wish.redeemedAt)}\n\n$details\n\n这些已兑换时长已变成灰色，但项目累计学习时长不会减少。",
            )
            .setPositiveButton("知道啦", null)
            .show()
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()
}
