package com.senshi.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class FocusTimerService : Service() {
    private lateinit var repository: FocusRepository
    private val handler = Handler(Looper.getMainLooper())
    private var lastNotificationBucket = -1L

    private val tick = object : Runnable {
        override fun run() {
            val active = repository.getActiveFocus()
            if (active == null) {
                stopTimer()
                return
            }
            val now = System.currentTimeMillis()
            val remaining = FocusMath.remainingSeconds(active.startedAt, now, active.plannedSeconds)
            if (!active.isCountUp && remaining <= 0L) {
                completeFocus()
                return
            }
            val elapsed = FocusMath.elapsedSeconds(active.startedAt, now, active.plannedSeconds)
            val displaySeconds = if (active.isCountUp) elapsed else remaining
            val bucket = displaySeconds / 30L
            if (bucket != lastNotificationBucket) {
                lastNotificationBucket = bucket
                NotificationManagerCompat.from(this@FocusTimerService)
                    .notify(TIMER_NOTIFICATION_ID, timerNotification(active, displaySeconds))
            }
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = FocusRepository(this)
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopFocusEarly()
            return START_NOT_STICKY
        }

        val active = repository.getActiveFocus()
        if (active == null) {
            stopTimer()
            return START_NOT_STICKY
        }
        val remaining = FocusMath.remainingSeconds(
            active.startedAt,
            System.currentTimeMillis(),
            active.plannedSeconds,
        )
        if (!active.isCountUp && remaining <= 0L) {
            completeFocus()
            return START_NOT_STICKY
        }

        val elapsed = FocusMath.elapsedSeconds(active.startedAt, System.currentTimeMillis(), active.plannedSeconds)
        startForeground(
            TIMER_NOTIFICATION_ID,
            timerNotification(active, if (active.isCountUp) elapsed else remaining),
        )
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun stopFocusEarly() {
        handler.removeCallbacks(tick)
        val session = repository.finishActive(completed = false)
        if (session != null) notifyEligibleWishes(session)
        stopTimer()
    }

    private fun completeFocus() {
        handler.removeCallbacks(tick)
        val session = repository.finishActive(completed = true)
        if (session != null) {
            val notification = NotificationCompat.Builder(this, CHANNEL_COMPLETE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("专注完成，辛苦啦")
                .setContentText("${session.task} · ${Formatters.duration(session.focusedSeconds)}")
                .setContentIntent(mainPendingIntent())
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            NotificationManagerCompat.from(this).notify(COMPLETE_NOTIFICATION_ID, notification)
            notifyEligibleWishes(session)
        }
        stopTimer()
    }

    private fun notifyEligibleWishes(session: FocusSession) {
        val wishRepository = WishRepository(this)
        wishRepository.getNewlyEligibleWishes(session.projectId).forEach { wish ->
            wishRepository.markPromptShown(wish.id, session.endedAt)
            val notification = NotificationCompat.Builder(this, CHANNEL_COMPLETE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("许愿券跳出来啦")
                .setContentText("可以为自己「${wish.title}」啦，点开看看吧")
                .setContentIntent(wishPendingIntent(wish.id))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            NotificationManagerCompat.from(this).notify(3000 + wish.id.hashCode(), notification)
        }
    }

    private fun wishPendingIntent(wishId: String): PendingIntent = PendingIntent.getActivity(
        this,
        wishId.hashCode(),
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_WISH_ID, wishId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopTimer() {
        handler.removeCallbacks(tick)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun timerNotification(active: ActiveFocus, displaySeconds: Long): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FocusTimerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (active.isCountUp) {
            "${Formatters.countdown(displaySeconds)} · 已专注，正计时中"
        } else {
            "${Formatters.countdown(displaySeconds)} · 正在专注"
        }
        return NotificationCompat.Builder(this, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(active.task)
            .setContentText(text)
            .setContentIntent(mainPendingIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "结束并记录", stopIntent)
            .build()
    }

    private fun mainPendingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        1,
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_TIMER, "专注计时", NotificationManager.IMPORTANCE_LOW).apply {
                description = "显示当前任务和计时，点按即可回到许愿机"
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_COMPLETE, "完成提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "专注结束时提醒你"
            },
        )
    }

    companion object {
        private const val ACTION_STOP = "com.senshi.focus.action.STOP"
        private const val CHANNEL_TIMER = "focus_timer"
        private const val CHANNEL_COMPLETE = "focus_complete"
        private const val TIMER_NOTIFICATION_ID = 1001
        private const val COMPLETE_NOTIFICATION_ID = 1002

        fun start(
            context: Context,
            task: String,
            plannedSeconds: Long,
            projectId: String? = null,
            timerMode: TimerMode = TimerMode.COUNTDOWN,
        ): Boolean {
            val repository = FocusRepository(context)
            val active = repository.startSession(task, plannedSeconds, projectId, timerMode) ?: return false
            val intent = Intent(context, FocusTimerService::class.java)
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrElse {
                // Do not leave a session running without its foreground service.
                repository.finishActive(completed = false)
                false
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, FocusTimerService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
