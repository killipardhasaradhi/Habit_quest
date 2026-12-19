package com.example.core

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.widget.HabitQuestWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

object ReminderEngine {
    const val CHANNEL_HABITS = "habit_reminders"
    const val CHANNEL_TASKS = "task_reminders"
    const val CHANNEL_FOCUS = "focus_timer_alerts_v2"
    const val CHANNEL_FOCUS_ONGOING = "focus_timer_ongoing"

    private const val FOCUS_ALARM_ITEM_ID = "__focus_timer_completion__"

    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_KIND = "extra_kind"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_HOUR = "extra_hour"
    const val EXTRA_MINUTE = "extra_minute"
    const val EXTRA_IS_FOCUS_TIMER = "extra_is_focus_timer"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val habitChannel = NotificationChannel(
            CHANNEL_HABITS,
            "Habit Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Daily and scheduled reminders for your habits"
            enableVibration(true)
        }
        val taskChannel = NotificationChannel(
            CHANNEL_TASKS,
            "Task Deadlines",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts before your one-time task deadlines"
            enableVibration(true)
        }
        val focusSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val focusChannel = NotificationChannel(
            CHANNEL_FOCUS,
            "Focus Timer Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Pleasant sound alerts without vibration when a Focus Timer completes"
            enableVibration(false)
            vibrationPattern = null
            setSound(
                focusSoundUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        val focusOngoingChannel = NotificationChannel(
            CHANNEL_FOCUS_ONGOING,
            "Active Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows the live remaining time while a Focus Timer is active"
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
        }

        nm.createNotificationChannels(listOf(habitChannel, taskChannel, focusChannel, focusOngoingChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isWithinQuietHours(hour: Int, quietStart: Long, quietEnd: Long): Boolean {
        val h = hour.toLong()
        return if (quietStart == quietEnd) {
            false
        } else if (quietStart < quietEnd) {
            h in quietStart until quietEnd
        } else {
            h >= quietStart || h < quietEnd
        }
    }

    fun scheduleReminder(context: Context, schedule: ReminderSchedule) {
        ensureChannels(context)
        if (!schedule.enabled) {
            cancelReminder(context, schedule.itemId)
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerMillis = computeNextTriggerMillis(schedule)
        if (triggerMillis <= 0L) return

        val pendingIntent = buildReminderPendingIntent(context, schedule)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerMillis,
            pendingIntent
        )
    }

    fun stableRequestCode(itemId: String): Int = itemId.hashCode() and 0x7fffffff

    fun cancelReminder(context: Context, itemId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val stableCode = stableRequestCode(itemId)
        val codesToCancel = if (stableCode != itemId.hashCode()) {
            listOf(stableCode, itemId.hashCode())
        } else {
            listOf(stableCode)
        }
        codesToCancel.forEach { requestCode ->
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
    }

    fun computeNextTriggerMillis(schedule: ReminderSchedule, nowMillis: Long = System.currentTimeMillis()): Long {
        if (schedule.kind == ReminderKind.TASK && schedule.triggerAtMillis > 0L) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = schedule.triggerAtMillis
                set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(0, 23))
                set(Calendar.MINUTE, schedule.minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis > nowMillis + 5_000L) {
                return cal.timeInMillis
            }
            // If due date is today but chosen time already passed today, move to tomorrow
            val fallback = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(0, 23))
                set(Calendar.MINUTE, schedule.minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (fallback.timeInMillis <= nowMillis + 5_000L) {
                fallback.add(Calendar.DAY_OF_YEAR, 1)
            }
            return fallback.timeInMillis
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, schedule.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis + 5_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        if (schedule.kind == ReminderKind.HABIT) {
            val allowedDays = ReminderSchedule.normalizeDays(schedule.daysOfWeek).toSet()
            if (allowedDays.size < 7) {
                repeat(7) {
                    val calDay = cal.get(Calendar.DAY_OF_WEEK)
                    val isoDay = if (calDay == Calendar.SUNDAY) 7 else calDay - 1
                    if (isoDay in allowedDays) return cal.timeInMillis
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                }
            }
        }
        return cal.timeInMillis
    }

    fun scheduleFocusTimerAlarm(
        context: Context,
        triggerAtMillis: Long,
        title: String,
        body: String
    ) {
        ensureChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildFocusPendingIntent(context, title, body)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pi
        )
    }

    fun cancelFocusTimerAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            FOCUS_ALARM_ITEM_ID.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildFocusPendingIntent(
        context: Context,
        title: String,
        body: String
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_ITEM_ID, FOCUS_ALARM_ITEM_ID)
            putExtra(EXTRA_IS_FOCUS_TIMER, true)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
        }
        return PendingIntent.getBroadcast(
            context,
            FOCUS_ALARM_ITEM_ID.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun postNotification(
        context: Context,
        notificationId: Int,
        channelId: String,
        title: String,
        body: String,
        launchTarget: String? = null,
        silent: Boolean = false
    ): Boolean {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!launchTarget.isNullOrBlank()) {
                putExtra(HabitQuestWidgetProvider.EXTRA_LAUNCH_TARGET, launchTarget)
            }
        }
        val tapPending = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tapPending)

        if (silent) {
            builder.setSilent(true)
        } else if (channelId == CHANNEL_FOCUS) {
            builder.setDefaults(NotificationCompat.DEFAULT_LIGHTS)
                .setVibrate(longArrayOf(0L))
        } else {
            builder.setDefaults(NotificationCompat.DEFAULT_ALL)
        }

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun buildReminderPendingIntent(context: Context, schedule: ReminderSchedule): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_ITEM_ID, schedule.itemId)
            putExtra(EXTRA_KIND, schedule.kind.name)
            putExtra(EXTRA_TITLE, schedule.title)
            putExtra(EXTRA_BODY, schedule.subtitle)
            putExtra(EXTRA_HOUR, schedule.hour)
            putExtra(EXTRA_MINUTE, schedule.minute)
        }
        return PendingIntent.getBroadcast(
            context,
            stableRequestCode(schedule.itemId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getStringExtra(ReminderEngine.EXTRA_ITEM_ID) ?: return
        val isFocusTimer = intent.getBooleanExtra(ReminderEngine.EXTRA_IS_FOCUS_TIMER, false)
        if (isFocusTimer) {
            val title = intent.getStringExtra(ReminderEngine.EXTRA_TITLE).orEmpty().ifBlank { "Focus Timer Complete" }
            val body = intent.getStringExtra(ReminderEngine.EXTRA_BODY).orEmpty().ifBlank { "Your focus block has finished." }
            ReminderEngine.postNotification(
                context = context.applicationContext,
                notificationId = 9200,
                channelId = ReminderEngine.CHANNEL_FOCUS,
                title = title,
                body = body,
                launchTarget = HabitQuestWidgetProvider.TARGET_FOCUS
            )
            return
        }

        val kindRaw = intent.getStringExtra(ReminderEngine.EXTRA_KIND)
        val kind = ReminderKind.entries.firstOrNull { it.name == kindRaw } ?: ReminderKind.HABIT
        val title = intent.getStringExtra(ReminderEngine.EXTRA_TITLE).orEmpty().ifBlank { "HabitQuest Reminder" }
        val body = intent.getStringExtra(ReminderEngine.EXTRA_BODY).orEmpty().ifBlank { "Time to check in on your progress." }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesManager(context.applicationContext)
                val cfg = prefs.getReminderRuntimeConfigSnapshot()
                val existing = if (kind == ReminderKind.HABIT) {
                    prefs.getReminderSchedulesSnapshot().firstOrNull { it.itemId == itemId }
                } else {
                    null
                }
                if (kind == ReminderKind.HABIT && existing != null && !existing.enabled) {
                    return@launch
                }

                val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val inQuietHours = ReminderEngine.isWithinQuietHours(currentHour, cfg.quietHoursStart, cfg.quietHoursEnd)

                val allowedByType = when (kind) {
                    ReminderKind.HABIT -> cfg.habitRemindersEnabled
                    ReminderKind.TASK -> cfg.taskRemindersEnabled
                }

                if (allowedByType && !inQuietHours) {
                    val channelId = when (kind) {
                        ReminderKind.HABIT -> ReminderEngine.CHANNEL_HABITS
                        ReminderKind.TASK -> ReminderEngine.CHANNEL_TASKS
                    }
                    val prefix = when (kind) {
                        ReminderKind.HABIT -> "Habit Reminder"
                        ReminderKind.TASK -> "Deadline Alert"
                    }
                    val resolvedTitle = existing?.title?.takeIf { it.isNotBlank() } ?: title
                    val resolvedBody = existing?.subtitle?.takeIf { it.isNotBlank() } ?: body
                    ReminderEngine.postNotification(
                        context = context.applicationContext,
                        notificationId = ReminderEngine.stableRequestCode(itemId),
                        channelId = channelId,
                        title = "$prefix: $resolvedTitle",
                        body = resolvedBody
                    )
                }

                // Always reschedule using the latest saved schedule so edited times are preserved
                if (kind == ReminderKind.HABIT) {
                    if (existing != null && existing.enabled) {
                        ReminderEngine.scheduleReminder(
                            context.applicationContext,
                            existing
                        )
                    }
                } else {
                    prefs.removeReminderSchedule(itemId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in RESCHEDULE_ACTIONS) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesManager(context.applicationContext)
                val schedules = prefs.getReminderSchedulesSnapshot()
                schedules.filter { it.enabled }.forEach { schedule ->
                    ReminderEngine.scheduleReminder(context.applicationContext, schedule)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val RESCHEDULE_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
    }
}
