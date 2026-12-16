package com.example.core

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.FocusTimerUiState
import com.example.widget.HabitQuestWidgetProvider

class FocusTimerService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ReminderEngine.ensureChannels(this)
        when (intent?.action) {
            ACTION_PAUSE -> {
                FocusTimerController.pause(this)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                FocusTimerController.reset(this)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val state = FocusTimerController.state.value
                if (!state.isRunning) {
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID, buildNotification(state))
            }
            else -> {
                val state = FocusTimerController.state.value
                val notification = buildNotification(state)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                if (!state.isRunning) {
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun buildNotification(state: FocusTimerUiState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(HabitQuestWidgetProvider.EXTRA_LAUNCH_TARGET, HabitQuestWidgetProvider.TARGET_FOCUS)
        }
        val openPending = PendingIntent.getActivity(
            this,
            9201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, FocusTimerService::class.java).apply {
            action = ACTION_PAUSE
        }
        val pausePending = PendingIntent.getService(
            this,
            9202,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FocusTimerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            9203,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sessionName = FocusTimerController.resolveSessionLabel(state)
        val remainingText = "${FocusTimerController.formatDuration(state.remainingSeconds)} left"
        val trackSuffix = if (state.focusTrack != FocusTrack.OFF) " · ${state.focusTrack.label}" else ""
        val elapsed = (state.totalSeconds - state.remainingSeconds).coerceIn(0, state.totalSeconds.coerceAtLeast(1))

        return NotificationCompat.Builder(this, ReminderEngine.CHANNEL_FOCUS_ONGOING)
            .setSmallIcon(R.drawable.ic_widget_timer)
            .setContentTitle("Focus Timer · $sessionName")
            .setContentText("$remainingText$trackSuffix")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(state.totalSeconds.coerceAtLeast(1), elapsed, false)
            .setContentIntent(openPending)
            .addAction(0, "Pause", pausePending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 9210
        private const val ACTION_START = "com.example.core.focus.ACTION_START"
        private const val ACTION_UPDATE = "com.example.core.focus.ACTION_UPDATE"
        private const val ACTION_PAUSE = "com.example.core.focus.ACTION_PAUSE"
        private const val ACTION_STOP = "com.example.core.focus.ACTION_STOP"

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, FocusTimerService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun updateNotification(context: Context) {
            val appCtx = context.applicationContext
            val state = FocusTimerController.state.value
            if (!state.isRunning) return
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val hasOngoing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                nm.activeNotifications.any { it.id == NOTIFICATION_ID }
            } else {
                true
            }
            if (hasOngoing) {
                val intent = Intent(appCtx, FocusTimerService::class.java).apply {
                    action = ACTION_UPDATE
                }
                runCatching { appCtx.startService(intent) }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, FocusTimerService::class.java))
            }
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
    }
}
