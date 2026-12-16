package com.example.core

import android.content.Context
import android.os.SystemClock
import com.example.ui.FocusTimerUiState
import com.example.widget.HabitQuestWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

object FocusTimerController {
    private val scope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
    private val ambientPlayer: AmbientSoundPlayer by lazy {
        AmbientSoundPlayer()
    }

    private val _state = MutableStateFlow(FocusTimerUiState())
    val state: StateFlow<FocusTimerUiState> = _state.asStateFlow()

    @Volatile
    private var focusEndElapsedMillis: Long = 0L

    private var tickerJob: Job? = null

    fun selectPreset(context: Context, seconds: Int, onMessage: (String) -> Unit = {}) {
        val clamped = seconds.coerceIn(5, 12 * 3600)
        tickerJob?.cancel()
        ambientPlayer.stopAll()
        ReminderEngine.cancelFocusTimerAlarm(context)
        FocusTimerService.stop(context)
        _state.value = _state.value.copy(
            totalSeconds = clamped,
            remainingSeconds = clamped,
            isRunning = false,
            isCompleted = false,
            isAlarmRinging = false,
            isPreviewingMusic = false
        )
    }

    fun addMinutes(context: Context, minutes: Int) {
        val delta = minutes * 60
        if (delta <= 0) return
        val current = _state.value
        val nextTotal = (current.totalSeconds + delta).coerceAtMost(12 * 3600)
        val nextRemaining = (current.remainingSeconds + delta).coerceAtMost(12 * 3600)
        _state.value = current.copy(
            totalSeconds = nextTotal,
            remainingSeconds = nextRemaining,
            isCompleted = false,
            isAlarmRinging = false
        )
        if (current.isRunning) {
            focusEndElapsedMillis = SystemClock.elapsedRealtime() + nextRemaining * 1000L
            val sessionName = resolveSessionLabel(current)
            ReminderEngine.scheduleFocusTimerAlarm(
                context = context,
                triggerAtMillis = System.currentTimeMillis() + nextRemaining * 1000L,
                title = "Time's Up · $sessionName",
                body = "Timer finished."
            )
            FocusTimerService.updateNotification(context)
        }
    }

    fun applyCustomDuration(
        context: Context,
        hours: Int,
        minutes: Int,
        seconds: Int,
        onMessage: (String) -> Unit
    ) {
        val rawTotal = hours.coerceIn(0, 12) * 3600 +
            minutes.coerceIn(0, 59) * 60 +
            seconds.coerceIn(0, 59)
        val total = rawTotal.coerceIn(5, 12 * 3600)
        if (rawTotal < 5) {
            onMessage("Minimum duration is 5s.")
        }
        tickerJob?.cancel()
        ambientPlayer.stopAll()
        ReminderEngine.cancelFocusTimerAlarm(context)
        FocusTimerService.stop(context)
        _state.value = _state.value.copy(
            totalSeconds = total,
            remainingSeconds = total,
            isRunning = false,
            isCompleted = false,
            isAlarmRinging = false,
            isPreviewingMusic = false
        )
    }

    fun setCustomLabel(label: String) {
        _state.value = _state.value.copy(customLabel = label.take(50))
    }

    fun setLinkedItem(title: String?) {
        _state.value = _state.value.copy(linkedItemTitle = title)
    }

    fun selectTrack(context: Context, track: FocusTrack) {
        val current = _state.value
        _state.value = current.copy(
            focusTrack = track,
            isAlarmRinging = false
        )
        if (current.isRunning) {
            if (track == FocusTrack.OFF) {
                ambientPlayer.stopFocusTrack()
            } else {
                ambientPlayer.startFocusTrack(
                    scope = scope,
                    track = track,
                    volume = current.focusVolume
                )
            }
            FocusTimerService.updateNotification(context)
        } else if (current.isPreviewingMusic) {
            if (track == FocusTrack.OFF) {
                ambientPlayer.stopFocusTrack()
                _state.value = _state.value.copy(isPreviewingMusic = false)
            } else {
                ambientPlayer.startFocusTrack(
                    scope = scope,
                    track = track,
                    volume = current.focusVolume,
                    maxDurationMs = 6000L,
                    onFinished = {
                        _state.value = _state.value.copy(isPreviewingMusic = false)
                    }
                )
            }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        ambientPlayer.setFocusVolume(clamped)
        _state.value = _state.value.copy(focusVolume = clamped)
    }

    fun togglePreviewTrack(onMessage: (String) -> Unit) {
        val current = _state.value
        if (current.isRunning) return
        if (current.focusTrack == FocusTrack.OFF) {
            onMessage("Select a track first.")
            return
        }
        if (current.isPreviewingMusic) {
            ambientPlayer.stopFocusTrack()
            _state.value = current.copy(isPreviewingMusic = false)
        } else {
            _state.value = current.copy(isPreviewingMusic = true, isAlarmRinging = false)
            ambientPlayer.startFocusTrack(
                scope = scope,
                track = current.focusTrack,
                volume = current.focusVolume,
                maxDurationMs = 6000L,
                onFinished = {
                    _state.value = _state.value.copy(isPreviewingMusic = false)
                }
            )
        }
    }

    fun selectCompletionChime(chime: CompletionChime) {
        ambientPlayer.stopCompletionReminder()
        _state.value = _state.value.copy(
            completionChime = chime,
            isAlarmRinging = false
        )
    }

    fun previewCompletionChime(context: Context, onMessage: (String) -> Unit) {
        val current = _state.value
        if (current.completionChime == CompletionChime.SILENT) {
            onMessage("End sound is Silent.")
            return
        }
        _state.value = current.copy(isAlarmRinging = true, isPreviewingMusic = false)
        ambientPlayer.playCompletionReminder(
            context = context.applicationContext,
            scope = scope,
            chime = current.completionChime,
            onFinished = {
                val latest = _state.value
                _state.value = latest.copy(isAlarmRinging = false)
                if (latest.isRunning && latest.focusTrack != FocusTrack.OFF) {
                    ambientPlayer.startFocusTrack(
                        scope = scope,
                        track = latest.focusTrack,
                        volume = latest.focusVolume
                    )
                }
            }
        )
    }

    fun stopCompletionAlarm() {
        ambientPlayer.stopCompletionReminder()
        _state.value = _state.value.copy(isAlarmRinging = false)
    }

    fun syncClockOnResume(context: Context, onCompletedMessage: (String) -> Unit = {}) {
        val current = _state.value
        if (!current.isRunning || focusEndElapsedMillis <= 0L) return
        val remaining = ((focusEndElapsedMillis - SystemClock.elapsedRealtime() + 999L) / 1000L)
            .toInt()
            .coerceAtLeast(0)
        if (remaining <= 0) {
            completeSession(context.applicationContext, onCompletedMessage)
        } else {
            _state.value = current.copy(remainingSeconds = remaining)
        }
    }

    fun pause(context: Context) {
        val current = _state.value
        if (!current.isRunning) return
        tickerJob?.cancel()
        ambientPlayer.stopFocusTrack()
        ReminderEngine.cancelFocusTimerAlarm(context)
        FocusTimerService.stop(context)
        _state.value = current.copy(
            isRunning = false,
            isAlarmRinging = false,
            isPreviewingMusic = false
        )
    }

    fun toggleRunning(context: Context, onCompletedMessage: (String) -> Unit = {}) {
        val appCtx = context.applicationContext
        val current = _state.value
        ambientPlayer.stopCompletionReminder()

        if (current.isRunning) {
            pause(appCtx)
            return
        }

        val startRemaining = if (current.isCompleted || current.remainingSeconds <= 0) {
            current.totalSeconds
        } else {
            current.remainingSeconds
        }

        focusEndElapsedMillis = SystemClock.elapsedRealtime() + startRemaining * 1000L
        val sessionName = resolveSessionLabel(current)
        ReminderEngine.scheduleFocusTimerAlarm(
            context = appCtx,
            triggerAtMillis = System.currentTimeMillis() + startRemaining * 1000L,
            title = "Time's Up · $sessionName",
            body = "Timer finished."
        )

        _state.value = current.copy(
            remainingSeconds = startRemaining,
            isRunning = true,
            isCompleted = false,
            isAlarmRinging = false,
            isPreviewingMusic = false
        )

        if (current.focusTrack != FocusTrack.OFF) {
            ambientPlayer.startFocusTrack(
                scope = scope,
                track = current.focusTrack,
                volume = current.focusVolume
            )
        } else {
            ambientPlayer.stopFocusTrack()
        }

        FocusTimerService.start(appCtx)

        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (_state.value.isRunning) {
                delay(250L)
                val latest = _state.value
                if (!latest.isRunning) break
                val next = ((focusEndElapsedMillis - SystemClock.elapsedRealtime() + 999L) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
                if (next == 0) {
                    completeSession(appCtx, onCompletedMessage)
                    break
                } else if (next != latest.remainingSeconds) {
                    _state.value = latest.copy(remainingSeconds = next)
                    FocusTimerService.updateNotification(appCtx)
                }
            }
        }
    }

    private fun completeSession(appCtx: Context, onCompletedMessage: (String) -> Unit = {}) {
        tickerJob?.cancel()
        ambientPlayer.stopFocusTrack()
        ReminderEngine.cancelFocusTimerAlarm(appCtx)
        FocusTimerService.stop(appCtx)

        val latest = _state.value
        val sessionName = resolveSessionLabel(latest)
        val modeTitle = "Time's Up · $sessionName"
        val isAudible = latest.completionChime != CompletionChime.SILENT

        _state.value = latest.copy(
            remainingSeconds = 0,
            isRunning = false,
            isCompleted = true,
            isAlarmRinging = isAudible,
            isPreviewingMusic = false,
            completedSessionsToday = latest.completedSessionsToday + 1
        )
        if (isAudible) {
            ambientPlayer.playCompletionReminder(
                context = appCtx,
                scope = scope,
                chime = latest.completionChime,
                onFinished = {
                    _state.value = _state.value.copy(isAlarmRinging = false)
                }
            )
        }
        ReminderEngine.postNotification(
            context = appCtx,
            notificationId = 9200,
            channelId = ReminderEngine.CHANNEL_FOCUS,
            title = modeTitle,
            body = "Timer finished.",
            launchTarget = HabitQuestWidgetProvider.TARGET_FOCUS,
            silent = !isAudible
        )
        onCompletedMessage("$modeTitle!")
    }

    fun reset(context: Context) {
        val appCtx = context.applicationContext
        tickerJob?.cancel()
        ambientPlayer.stopAll()
        ReminderEngine.cancelFocusTimerAlarm(appCtx)
        FocusTimerService.stop(appCtx)
        val current = _state.value
        _state.value = current.copy(
            remainingSeconds = current.totalSeconds,
            isRunning = false,
            isCompleted = false,
            isAlarmRinging = false,
            isPreviewingMusic = false
        )
    }

    fun stopAndClear(context: Context) {
        val appCtx = context.applicationContext
        tickerJob?.cancel()
        ambientPlayer.stopAll()
        ReminderEngine.cancelFocusTimerAlarm(appCtx)
        FocusTimerService.stop(appCtx)
        _state.value = FocusTimerUiState()
    }

    fun resolveSessionLabel(state: FocusTimerUiState): String {
        val custom = state.customLabel.trim()
        if (custom.isNotBlank()) return custom
        val linked = state.linkedItemTitle?.trim().orEmpty()
        if (linked.isNotBlank()) return linked
        return "Focus Session"
    }

    fun formatDuration(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
