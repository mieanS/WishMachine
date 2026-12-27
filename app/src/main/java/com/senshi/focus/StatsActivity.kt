package com.senshi.focus

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.senshi.focus.databinding.ActivityStatsBinding
import com.senshi.focus.databinding.ItemCalendarSessionBinding
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class StatsActivity : BaseActivity() {
    private lateinit var binding: ActivityStatsBinding
    private lateinit var repository: FocusRepository
    private lateinit var wishRepository: WishRepository
    private var month = YearMonth.now()
    private var selectedDate = LocalDate.now()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStatsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        repository = FocusRepository(this)
        wishRepository = WishRepository(this)
        binding.statsBackButton.setOnClickListener { finish() }
        binding.previousMonthButton.setOnClickListener { changeMonth(month.minusMonths(1)) }
        binding.nextMonthButton.setOnClickListener { changeMonth(month.plusMonths(1)) }
        render()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) render()
    }

    private fun changeMonth(newMonth: YearMonth) {
        month = newMonth
        selectedDate = if (newMonth == YearMonth.now()) LocalDate.now() else newMonth.atDay(1)
        render()
    }

    private fun render() {
        val sessions = repository.getSessions()
        val entries = sessions.map {
            CalendarEntry(it.id, it.task, it.startedAt, it.focusedSeconds, it.projectId)
        }
        val zone = ZoneId.systemDefault()
        val stats = FocusCalendar.month(entries, month, zone)
        binding.calendarMonthLabel.text = "${month.year} 年 ${month.monthValue} 月"
        binding.calendarMonthTotal.text = "本月 ${Formatters.duration(stats.monthSeconds)}"
        binding.calendarYearTotal.text = "${month.year} 年 ${Formatters.duration(stats.yearSeconds)}"
        renderCalendar(stats)
        renderDayDetails(sessions, zone)
        FontManager.apply(binding.root)
    }

    private fun renderCalendar(stats: MonthFocus) {
        binding.calendarGrid.removeAllViews()
        val today = LocalDate.now()
        FocusCalendar.days(month, stats.dayTotals).forEachIndexed { index, day ->
            if (day.date == null) {
                binding.calendarGrid.addView(View(this), cellParams(index))
            } else {
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(getColor(if (day.date == selectedDate) R.color.sage else R.color.paper))
                        setStroke(
                            dp(1),
                            getColor(
                                when (day.date) {
                                    selectedDate -> R.color.forest_700
                                    today -> R.color.gold
                                    else -> R.color.line
                                },
                            ),
                        )
                    }
                    setOnClickListener {
                        selectedDate = day.date
                        render()
                    }
                    contentDescription = "${day.date.monthValue} 月 ${day.date.dayOfMonth} 日，专注 ${Formatters.duration(day.seconds)}"
                    addView(TextView(context).apply {
                        text = day.date.dayOfMonth.toString()
                        textSize = 14f
                        gravity = android.view.Gravity.CENTER
                        setTextColor(getColor(R.color.forest_900))
                    })
                    addView(TextView(context).apply {
                        text = if (day.seconds > 0L) shortDuration(day.seconds) else " "
                        textSize = 10f
                        gravity = android.view.Gravity.CENTER
                        maxLines = 2
                        setTextColor(getColor(if (day.seconds > 0L) R.color.forest_700 else R.color.muted))
                    })
                }
                binding.calendarGrid.addView(cell, cellParams(index))
            }
        }
    }

    private fun cellParams(index: Int): GridLayout.LayoutParams = GridLayout.LayoutParams().apply {
        width = 0
        height = dp(68)
        columnSpec = GridLayout.spec(index % 7, 1, 1f)
        setMargins(dp(2), dp(2), dp(2), dp(2))
    }

    private fun renderDayDetails(sessions: List<FocusSession>, zone: ZoneId) {
        val daySessions = sessions.filter { FocusCalendar.dateOf(it.startedAt, zone) == selectedDate }
        val projectNames = wishRepository.getProjects().associate { it.id to it.name }
        binding.calendarDayTitle.text =
            "${selectedDate.monthValue} 月 ${selectedDate.dayOfMonth} 日 · ${Formatters.duration(daySessions.sumOf { it.focusedSeconds })}"
        binding.calendarDayDetails.removeAllViews()
        if (daySessions.isEmpty()) {
            binding.calendarDayDetails.addView(TextView(this).apply {
                text = "这一天还没有记录，休息一下也很棒呀"
                setTextColor(getColor(R.color.muted))
                textSize = 14f
                setPadding(dp(4), dp(18), dp(4), dp(18))
            })
            return
        }
        daySessions.forEach { session ->
            val item = ItemCalendarSessionBinding.inflate(layoutInflater, binding.calendarDayDetails, false)
            item.calendarSessionTask.text = session.task
            val project = session.projectId?.let(projectNames::get) ?: "未关联项目"
            val mode = if (session.timerMode == TimerMode.COUNT_UP) "正计时" else "倒计时"
            item.calendarSessionInfo.text = "${Formatters.dateTime(session.startedAt)} · $project · $mode"
            item.calendarSessionDuration.text = Formatters.duration(session.focusedSeconds)
            binding.calendarDayDetails.addView(item.root)
        }
    }

    private fun shortDuration(seconds: Long): String = when {
        seconds >= 3600L -> String.format("%.1f 小时", seconds / 3600.0)
        seconds >= 60L -> "${seconds / 60L} 分钟"
        else -> "$seconds 秒"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
