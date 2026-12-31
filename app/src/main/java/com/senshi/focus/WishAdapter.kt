package com.senshi.focus

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.senshi.focus.databinding.ItemWishBinding

class WishAdapter(
    private val onWishClick: (WishUiModel) -> Unit,
    private val onWishEdit: (WishUiModel) -> Unit,
) : ListAdapter<WishUiModel, WishAdapter.WishViewHolder>(Diff) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WishViewHolder {
        return WishViewHolder(ItemWishBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: WishViewHolder, position: Int) {
        holder.bind(getItem(position), onWishClick, onWishEdit)
    }

    class WishViewHolder(
        private val binding: ItemWishBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(
            model: WishUiModel,
            onClick: (WishUiModel) -> Unit,
            onEdit: (WishUiModel) -> Unit,
        ) = with(binding) {
            val wish = model.wish
            val colorResources = listOf(
                R.color.wish_pink,
                R.color.wish_mint,
                R.color.wish_yellow,
                R.color.wish_lavender,
                R.color.wish_blue,
            )
            val colorIndex = model.projects.firstOrNull()?.colorIndex ?: 0
            val color = root.context.getColor(colorResources[colorIndex % colorResources.size])
            val fraction = if (wish.requiredSeconds > 0L) {
                model.progressSeconds.toFloat() / wish.requiredSeconds.toFloat()
            } else {
                0f
            }
            (root as WishProgressCard).setProgress(fraction, color)
            wishTitle.text = wish.title
            wishProjects.text = model.projects.joinToString("、") { it.name }
            wishHours.text = if (wish.isRedeemed) {
                "${Formatters.hourNumber(wish.requiredSeconds)} 小时 · 已兑换"
            } else {
                "${Formatters.hourNumber(model.progressSeconds)} / ${Formatters.hourNumber(wish.requiredSeconds)} 小时"
            }
            wishHours.alpha = if (wish.isRedeemed) 0.55f else 1f
            wishStatus.text = when {
                wish.isRedeemed -> "已兑换 · ${Formatters.fullDate(wish.redeemedAt)}\n累计学习时长仍然好好保存着"
                model.progressSeconds >= wish.requiredSeconds -> "许愿券跳出来啦，点我分配时长并兑换"
                else -> "再攒 ${Formatters.duration(wish.requiredSeconds - model.progressSeconds)}，就能奖励自己啦"
            }
            wishMachine.setImageResource(
                if (model.isReady) R.drawable.ic_wish_machine_coupon else R.drawable.ic_wish_machine,
            )
            wishMachine.contentDescription = if (model.isReady) "弹出许愿券的手绘许愿机" else "普通手绘许愿机"
            wishEditButton.visibility = if (wish.isRedeemed) View.GONE else View.VISIBLE
            wishEditButton.setOnClickListener { onEdit(model) }
            root.setOnClickListener { onClick(model) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<WishUiModel>() {
        override fun areItemsTheSame(oldItem: WishUiModel, newItem: WishUiModel): Boolean =
            oldItem.wish.id == newItem.wish.id

        override fun areContentsTheSame(oldItem: WishUiModel, newItem: WishUiModel): Boolean =
            oldItem == newItem
    }
}
