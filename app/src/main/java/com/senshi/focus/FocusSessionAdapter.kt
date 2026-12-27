package com.senshi.focus

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.senshi.focus.databinding.ItemFocusSessionBinding

class FocusSessionAdapter : ListAdapter<FocusSession, FocusSessionAdapter.SessionViewHolder>(Diff) {
    private var projectNames: Map<String, String> = emptyMap()

    fun setProjectNames(names: Map<String, String>) {
        if (projectNames == names) return
        projectNames = names
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SessionViewHolder {
        val binding = ItemFocusSessionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return SessionViewHolder(binding) { projectNames }
    }

    override fun onBindViewHolder(holder: SessionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class SessionViewHolder(
        private val binding: ItemFocusSessionBinding,
        private val projectNames: () -> Map<String, String>,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(session: FocusSession) = with(binding) {
            sessionTask.text = session.task
            sessionStatus.text = when {
                session.timerMode == TimerMode.COUNT_UP -> "正计时"
                session.completed -> "已完成"
                else -> "提前结束"
            }
            sessionStatus.setTextColor(
                root.context.getColor(if (session.completed) R.color.forest_700 else R.color.muted),
            )
            val projectName = session.projectId?.let { projectNames()[it] }
            sessionProject.visibility = if (projectName == null) View.GONE else View.VISIBLE
            sessionProject.text = projectName.orEmpty()
            sessionDate.text = Formatters.dateTime(session.startedAt)
            sessionDuration.text = "专注 ${Formatters.duration(session.focusedSeconds)}"
            sessionTarget.text = if (session.timerMode == TimerMode.COUNT_UP) {
                "正计时 · 自由累积"
            } else {
                "目标 ${Formatters.duration(session.plannedSeconds)}"
            }
        }
    }

    private object Diff : DiffUtil.ItemCallback<FocusSession>() {
        override fun areItemsTheSame(oldItem: FocusSession, newItem: FocusSession): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: FocusSession, newItem: FocusSession): Boolean =
            oldItem == newItem
    }
}
