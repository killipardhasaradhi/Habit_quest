package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.example.ui.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import com.example.ui.icons.filled.MusicNote
import com.example.ui.icons.filled.NotificationsActive
import com.example.ui.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import com.example.ui.icons.filled.Remove
import com.example.ui.icons.filled.Stop
import com.example.ui.icons.filled.Timer
import com.example.ui.icons.filled.VolumeOff
import com.example.ui.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CompletionChime
import com.example.core.FocusTrack
import com.example.ui.FocusTimerUiState
import com.example.ui.HabitQuestDashboardData
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreen
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldSoft
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class FocusPreset(
    val seconds: Int,
    val label: String
)

private val FOCUS_PRESETS = listOf(
    FocusPreset(15, "15s"),
    FocusPreset(60, "1m"),
    FocusPreset(5 * 60, "5m"),
    FocusPreset(10 * 60, "10m"),
    FocusPreset(15 * 60, "15m"),
    FocusPreset(25 * 60, "25m"),
    FocusPreset(45 * 60, "45m"),
    FocusPreset(60 * 60, "60m")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusTimerScreen(
    state: FocusTimerUiState,
    data: HabitQuestDashboardData,
    onSelectPresetSeconds: (Int) -> Unit,
    onAddMinutes: (Int) -> Unit,
    onApplyCustomDuration: (hours: Int, minutes: Int, seconds: Int) -> Unit,
    onCustomLabelChange: (String) -> Unit,
    onSelectFocusTrack: (FocusTrack) -> Unit,
    onFocusVolumeChange: (Float) -> Unit,
    onTogglePreviewMusic: () -> Unit,
    onSelectCompletionChime: (CompletionChime) -> Unit,
    onPreviewCompletionChime: () -> Unit,
    onStopAlarm: () -> Unit,
    onToggleRunning: () -> Unit,
    onReset: () -> Unit,
    onSelectLinkedItem: (String?) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showCustomBuilder by remember { mutableStateOf(false) }
    var customHrText by remember(state.totalSeconds) {
        mutableStateOf((state.totalSeconds / 3600).toString())
    }
    var customMinText by remember(state.totalSeconds) {
        mutableStateOf(((state.totalSeconds % 3600) / 60).toString())
    }
    var customSecText by remember(state.totalSeconds) {
        mutableStateOf((state.totalSeconds % 60).toString())
    }

    // Refresh displayed finish clock once per 15s when idle so "Ends at" stays accurate
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.isRunning, state.remainingSeconds) {
        nowMillis = System.currentTimeMillis()
        if (!state.isRunning) {
            while (true) {
                delay(15_000L)
                nowMillis = System.currentTimeMillis()
            }
        }
    }

    val endTimeLabel = remember(nowMillis, state.remainingSeconds, state.isCompleted) {
        if (state.isCompleted || state.remainingSeconds <= 0) {
            "Finished"
        } else {
            val endDate = Date(nowMillis + state.remainingSeconds * 1000L)
            "Ends ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(endDate)}"
        }
    }

    val accentColor = if (state.isAlarmRinging) GoldAccent else BrandGreen
    val accentSoft = if (state.isAlarmRinging) GoldSoft else BrandGreenSoft

    val fraction = if (state.totalSeconds > 0) {
        (state.remainingSeconds.toFloat() / state.totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedSweep by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "focusRingSweep"
    )

    val quickLinkItems = remember(data.todayScheduledHabits, data.tasks, data.todayDateKey) {
        val habits = data.todayScheduledHabits.take(3).map { it.title }
        val tasks = data.tasks.filter { !it.completed && !it.missed }.take(2).map { it.title }
        (habits + tasks).distinct().take(4)
    }

    val activeTitle = remember(state.customLabel, state.linkedItemTitle) {
        when {
            state.customLabel.isNotBlank() -> state.customLabel.trim()
            !state.linkedItemTitle.isNullOrBlank() -> state.linkedItemTitle
            else -> "Focus Session"
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Focus Timer",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Main Hero Countdown Card
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (state.isAlarmRinging || state.isRunning) 1.5.dp else 1.dp,
                    color = when {
                        state.isAlarmRinging -> GoldAccent
                        state.isRunning -> BrandGreen
                        else -> MaterialTheme.colorScheme.outline
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = activeTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (state.completedSessionsToday > 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    shape = ControlShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Text(
                                        text = "${state.completedSessionsToday} done",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                color = accentSoft,
                                contentColor = accentColor,
                                shape = ControlShape,
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = when {
                                        state.isAlarmRinging -> "TIME'S UP"
                                        state.isCompleted -> "COMPLETE"
                                        state.isRunning -> "ACTIVE"
                                        state.remainingSeconds < state.totalSeconds -> "PAUSED"
                                        else -> "READY"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Circular Countdown Dial
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    Box(
                        modifier = Modifier.size(226.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokePx = 11.dp.toPx()
                            drawArc(
                                color = trackColor,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = accentColor,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedSweep,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatCountdownSeconds(state.remainingSeconds),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = if (state.remainingSeconds >= 3600) 36.sp else 46.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("focus_timer_readout")
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = when {
                                    state.isAlarmRinging -> "Time's up"
                                    state.isCompleted -> "Finished"
                                    !state.isRunning && state.remainingSeconds < state.totalSeconds -> "Paused · ${formatDurationLabel(state.totalSeconds)}"
                                    else -> endTimeLabel
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }

                    // Quick +1m / +5m adjustments while running or paused (real timer app UX)
                    AnimatedVisibility(visible = state.isRunning || (!state.isCompleted && state.remainingSeconds < state.totalSeconds)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onAddMinutes(1) },
                                shape = ControlShape,
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("focus_add_1m_button")
                            ) {
                                Text("+1 min", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onAddMinutes(5) },
                                shape = ControlShape,
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("focus_add_5m_button")
                            ) {
                                Text("+5 min", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Completion / Gentle Chime Banner
                    AnimatedVisibility(visible = state.isCompleted || state.isAlarmRinging) {
                        Surface(
                            color = accentSoft,
                            shape = ControlShape,
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.isAlarmRinging) Icons.Default.NotificationsActive else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (state.isAlarmRinging) "Time's up" else "Timer finished",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = accentColor,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (state.isAlarmRinging) {
                                        Button(
                                            onClick = onStopAlarm,
                                            shape = ControlShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = GoldAccent,
                                                contentColor = MaterialTheme.colorScheme.onSecondary
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("focus_stop_alarm_button")
                                        ) {
                                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Stop", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onSelectPresetSeconds(5 * 60) },
                                        shape = ControlShape,
                                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("focus_quick_break_button")
                                    ) {
                                        Text(
                                            text = "5m Break",
                                            color = accentColor,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Primary Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onReset,
                            shape = ControlShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("focus_reset_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }

                        val startInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = onToggleRunning,
                            interactionSource = startInteraction,
                            shape = ControlShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = if (state.isAlarmRinging) {
                                    MaterialTheme.colorScheme.onSecondary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                }
                            ),
                            modifier = Modifier
                                .weight(1.6f)
                                .height(50.dp)
                                .pressScale(startInteraction)
                                .testTag("focus_start_pause_button")
                        ) {
                            Icon(
                                imageVector = if (state.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    state.isRunning -> "Pause"
                                    state.isCompleted -> "Restart"
                                    state.remainingSeconds < state.totalSeconds -> "Resume"
                                    else -> "Start"
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Duration Presets & Custom Hr / Min / Sec Picker
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Duration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(
                            onClick = { showCustomBuilder = !showCustomBuilder },
                            shape = ControlShape,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("focus_toggle_custom_button")
                        ) {
                            Text(
                                text = if (showCustomBuilder) "Hide Custom" else "Custom Time",
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FOCUS_PRESETS.forEach { preset ->
                            val selected = state.totalSeconds == preset.seconds && !showCustomBuilder
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    showCustomBuilder = false
                                    onSelectPresetSeconds(preset.seconds)
                                },
                                shape = ControlShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandGreenSoft,
                                    selectedLabelColor = BrandGreen
                                ),
                                label = {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = showCustomBuilder) {
                        Surface(
                            shape = ControlShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Custom Time",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = customHrText,
                                        onValueChange = { raw ->
                                            customHrText = raw.filter { it.isDigit() }.take(2)
                                        },
                                        label = { Text("Hr (0–12)", maxLines = 1) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        shape = ControlShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("focus_custom_hours_input")
                                    )
                                    OutlinedTextField(
                                        value = customMinText,
                                        onValueChange = { raw ->
                                            customMinText = raw.filter { it.isDigit() }.take(2)
                                        },
                                        label = { Text("Min (0–59)", maxLines = 1) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        shape = ControlShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("focus_custom_minutes_input")
                                    )
                                    OutlinedTextField(
                                        value = customSecText,
                                        onValueChange = { raw ->
                                            customSecText = raw.filter { it.isDigit() }.take(2)
                                        },
                                        label = { Text("Sec (0–59)", maxLines = 1) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        shape = ControlShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("focus_custom_seconds_input")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val curTotal = currentCustomTotal(customHrText, customMinText, customSecText)
                                            val next = (curTotal - 15).coerceAtLeast(5)
                                            customHrText = (next / 3600).toString()
                                            customMinText = ((next % 3600) / 60).toString()
                                            customSecText = (next % 60).toString()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        shape = ControlShape,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Subtract 15 seconds", modifier = Modifier.size(16.dp))
                                        Text("15s", maxLines = 1, softWrap = false)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            val curTotal = currentCustomTotal(customHrText, customMinText, customSecText)
                                            val next = (curTotal + 60).coerceAtMost(12 * 3600)
                                            customHrText = (next / 3600).toString()
                                            customMinText = ((next % 3600) / 60).toString()
                                            customSecText = (next % 60).toString()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        shape = ControlShape,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add 1 minute", modifier = Modifier.size(16.dp))
                                        Text("1m", maxLines = 1, softWrap = false)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            val curTotal = currentCustomTotal(customHrText, customMinText, customSecText)
                                            val next = (curTotal + 300).coerceAtMost(12 * 3600)
                                            customHrText = (next / 3600).toString()
                                            customMinText = ((next % 3600) / 60).toString()
                                            customSecText = (next % 60).toString()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        shape = ControlShape,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add 5 minutes", modifier = Modifier.size(16.dp))
                                        Text("5m", maxLines = 1, softWrap = false)
                                    }

                                    Button(
                                        onClick = {
                                            val hrs = (customHrText.toIntOrNull() ?: 0).coerceIn(0, 12)
                                            val mins = (customMinText.toIntOrNull() ?: 0).coerceIn(0, 59)
                                            val secs = (customSecText.toIntOrNull() ?: 0).coerceIn(0, 59)
                                            onApplyCustomDuration(hrs, mins, secs)
                                            showCustomBuilder = false
                                        },
                                        shape = ControlShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("focus_apply_custom_button")
                                    ) {
                                        Text("Set Timer", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Session Label & Optional Linked Habit/Task
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Session Label",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = state.customLabel,
                        onValueChange = onCustomLabelChange,
                        placeholder = {
                            Text(
                                text = "Label (optional)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        shape = ControlShape,
                        trailingIcon = {
                            if (state.customLabel.isNotEmpty()) {
                                IconButton(onClick = { onCustomLabelChange("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear session label")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("focus_custom_label_input")
                    )

                    if (quickLinkItems.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickLinkItems.forEach { title ->
                                val selected = state.linkedItemTitle == title
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectLinkedItem(if (selected) null else title) },
                                    shape = ControlShape,
                                    label = {
                                        Text(
                                            text = title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Continuous Focus Music (plays while timer runs, zero vibration)
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (state.focusTrack == FocusTrack.OFF) Icons.Default.VolumeOff else Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = accentColor
                            )
                            Text(
                                text = "Focus Music",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (state.focusTrack != FocusTrack.OFF) {
                            if (state.isRunning) {
                                Surface(
                                    color = BrandGreenSoft,
                                    contentColor = BrandGreen,
                                    shape = ControlShape,
                                    border = BorderStroke(1.dp, BrandGreen.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "Playing",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onTogglePreviewMusic,
                                    shape = ControlShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("focus_preview_music_button")
                                ) {
                                    Icon(
                                        imageVector = if (state.isPreviewingMusic) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = if (state.isPreviewingMusic) "Stop music" else "Preview music",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (state.isPreviewingMusic) "Stop" else "Preview",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FocusTrack.entries.forEach { track ->
                            val selected = state.focusTrack == track
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectFocusTrack(track) },
                                shape = ControlShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandGreenSoft,
                                    selectedLabelColor = BrandGreen
                                ),
                                label = {
                                    Text(
                                        text = track.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("focus_track_${track.name.lowercase()}")
                            )
                        }
                    }

                    if (state.focusTrack != FocusTrack.OFF) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (state.focusVolume <= 0.01f) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = "Music volume",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Slider(
                                value = state.focusVolume,
                                onValueChange = onFocusVolumeChange,
                                valueRange = 0f..1f,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("focus_music_volume_slider")
                            )
                            Text(
                                text = "${(state.focusVolume * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // End-of-Timer Chime Card
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (state.completionChime == CompletionChime.SILENT) Icons.Default.VolumeOff else Icons.Default.Alarm,
                                contentDescription = null,
                                tint = accentColor
                            )
                            Text(
                                text = "End Sound",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (state.completionChime != CompletionChime.SILENT) {
                            OutlinedButton(
                                onClick = {
                                    if (state.isAlarmRinging) onStopAlarm() else onPreviewCompletionChime()
                                },
                                shape = ControlShape,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("focus_test_chime_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isAlarmRinging) Icons.Default.Stop else Icons.Default.VolumeUp,
                                    contentDescription = if (state.isAlarmRinging) "Stop chime" else "Test chime",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (state.isAlarmRinging) "Stop" else "Preview",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompletionChime.entries.forEach { chime ->
                            val selected = state.completionChime == chime
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCompletionChime(chime) },
                                shape = ControlShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandGreenSoft,
                                    selectedLabelColor = BrandGreen
                                ),
                                label = {
                                    Text(
                                        text = chime.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("completion_chime_${chime.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun currentCustomTotal(hrText: String, minText: String, secText: String): Int {
    val hrs = (hrText.toIntOrNull() ?: 0).coerceIn(0, 12)
    val mins = (minText.toIntOrNull() ?: 0).coerceIn(0, 59)
    val secs = (secText.toIntOrNull() ?: 0).coerceIn(0, 59)
    return hrs * 3600 + mins * 60 + secs
}

fun formatCountdownSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

private fun formatDurationLabel(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(1)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return when {
        hrs > 0 && mins == 0 && secs == 0 -> "${hrs}h"
        hrs > 0 -> "${hrs}h ${mins}m"
        mins == 0 -> "${secs}s"
        secs == 0 -> "${mins}m"
        else -> "${mins}m ${secs}s"
    }
}
