package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.example.ui.icons.filled.AccessTime
import androidx.compose.material.icons.filled.ArrowDropDown
import com.example.ui.icons.filled.CalendarToday
import com.example.ui.icons.filled.Flag
import com.example.ui.icons.filled.Keyboard
import com.example.ui.icons.filled.NotificationsActive
import com.example.ui.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.ReminderKind
import com.example.core.ReminderSchedule
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape

@Composable
fun SubScreenTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().statusBarsPadding()) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun PermissionPromptBanner(
    onGrantPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = ControlShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.secondary
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsOff,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp)
                    )
                }
                Text(
                    text = "Notifications paused",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val allowInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onGrantPermission,
                    interactionSource = allowInteraction,
                    shape = ControlShape,
                    modifier = Modifier
                        .height(48.dp)
                        .pressScale(allowInteraction)
                        .testTag("allow_notifications_button")
                ) {
                    Text("Allow Notifications", fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = onOpenSettings,
                    shape = ControlShape,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Settings")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    title: String = "Select time",
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onClear: (() -> Unit)? = null
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = false
    )
    var useKeyboardInput by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = { useKeyboardInput = !useKeyboardInput },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (useKeyboardInput) Icons.Default.AccessTime else Icons.Default.Keyboard,
                            contentDescription = if (useKeyboardInput) "Switch to clock dial" else "Switch to keyboard input",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val pickerColors = TimePickerDefaults.colors(
                    clockDialColor = MaterialTheme.colorScheme.surfaceVariant,
                    selectorColor = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.surface,
                    periodSelectorBorderColor = MaterialTheme.colorScheme.outline,
                    periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    periodSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    periodSelectorUnselectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    periodSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    timeSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    timeSelectorUnselectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    timeSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (useKeyboardInput) {
                    TimeInput(
                        state = timePickerState,
                        colors = pickerColors
                    )
                } else {
                    TimePicker(
                        state = timePickerState,
                        colors = pickerColors
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onClear != null) {
                        TextButton(
                            onClick = onClear,
                            shape = ControlShape,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("time_picker_clear_button")
                        ) {
                            Text("CLEAR", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = onDismiss,
                        shape = ControlShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("time_picker_cancel_button")
                    ) {
                        Text("CANCEL")
                    }
                    TextButton(
                        onClick = { onConfirm(timePickerState.hour, timePickerState.minute) },
                        shape = ControlShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("time_picker_done_button")
                    ) {
                        Text("DONE", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ReminderDaysPickerDialog(
    initialDays: List<Int>,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>) -> Unit
) {
    val selected = remember(initialDays) {
        mutableStateListOf<Int>().apply {
            addAll(ReminderSchedule.normalizeDays(initialDays))
        }
    }
    val allSelected = selected.size == 7

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = {
            Text(
                text = "Reminder days",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ControlShape)
                        .clickable {
                            selected.clear()
                            selected.addAll(ReminderSchedule.ALL_DAYS)
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = allSelected,
                        onCheckedChange = { checked ->
                            selected.clear()
                            if (checked) {
                                selected.addAll(ReminderSchedule.ALL_DAYS)
                            } else {
                                selected.addAll(listOf(1, 2, 3, 4, 5))
                            }
                        }
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Any day of the week",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                val weekDays = listOf(
                    7 to "Sunday",
                    1 to "Monday",
                    2 to "Tuesday",
                    3 to "Wednesday",
                    4 to "Thursday",
                    5 to "Friday",
                    6 to "Saturday"
                )
                weekDays.forEach { (dayNum, dayLabel) ->
                    val isChecked = selected.contains(dayNum)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ControlShape)
                            .clickable {
                                if (isChecked && selected.size > 1) {
                                    selected.remove(dayNum)
                                } else if (!isChecked) {
                                    selected.add(dayNum)
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { next ->
                                if (!next && selected.size > 1) {
                                    selected.remove(dayNum)
                                } else if (next && !selected.contains(dayNum)) {
                                    selected.add(dayNum)
                                }
                            }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(dayLabel, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(ReminderSchedule.normalizeDays(selected.toList())) },
                shape = ControlShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("DONE", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = ControlShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("CANCEL")
            }
        }
    )
}

@Composable
fun ReminderPickerRow(
    enabled: Boolean,
    hour: Int,
    minute: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onTimeChange: (hour: Int, minute: Int) -> Unit,
    label: String = "Reminder",
    showDaySelector: Boolean = false,
    daysOfWeek: List<Int> = ReminderSchedule.ALL_DAYS,
    onDaysChange: (List<Int>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showClockDialog by remember { mutableStateOf(false) }
    var showDaysDialog by remember { mutableStateOf(false) }

    val previewTime = remember(hour, minute) {
        ReminderSchedule(
            itemId = "",
            kind = ReminderKind.HABIT,
            title = "",
            subtitle = "",
            hour = hour,
            minute = minute,
            enabled = enabled
        ).formattedTime()
    }
    val daysLabel = remember(daysOfWeek) {
        ReminderSchedule.formatDaysLabel(daysOfWeek)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(ControlShape)
                .clickable { showClockDialog = true }
                .testTag("reminder_picker_button"),
            shape = ControlShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
                width = 1.dp,
                color = if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (enabled) previewTime else "Off",
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Choose reminder time",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AnimatedVisibility(
            visible = enabled && showDaySelector,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(ControlShape)
                    .clickable { showDaysDialog = true }
                    .testTag("reminder_days_picker_button"),
                shape = ControlShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = daysLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Choose reminder days",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showClockDialog) {
        ClockTimePickerDialog(
            initialHour = hour,
            initialMinute = minute,
            title = label,
            onDismiss = { showClockDialog = false },
            onConfirm = { pickedHour, pickedMinute ->
                onTimeChange(pickedHour, pickedMinute)
                if (!enabled) {
                    onToggleEnabled(true)
                }
                showClockDialog = false
            },
            onClear = {
                onToggleEnabled(false)
                showClockDialog = false
            }
        )
    }

    if (showDaysDialog) {
        ReminderDaysPickerDialog(
            initialDays = daysOfWeek,
            onDismiss = { showDaysDialog = false },
            onConfirm = { pickedDays ->
                onDaysChange(pickedDays)
                showDaysDialog = false
            }
        )
    }
}

@Composable
fun ClockTimeChip(
    label: String,
    hour: Int,
    minute: Int,
    onTimePicked: (hour: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
    dialogTitle: String = label
) {
    var showDialog by remember { mutableStateOf(false) }
    val formatted = remember(hour, minute) {
        ReminderSchedule(
            itemId = "",
            kind = ReminderKind.HABIT,
            title = "",
            subtitle = "",
            hour = hour,
            minute = minute
        ).formattedTime()
    }

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(ControlShape)
            .clickable { showDialog = true },
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AccessTime,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatted,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Pick $label",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showDialog) {
        ClockTimePickerDialog(
            initialHour = hour,
            initialMinute = minute,
            title = dialogTitle,
            onDismiss = { showDialog = false },
            onConfirm = { h, m ->
                onTimePicked(h, m)
                showDialog = false
            }
        )
    }
}

@Composable
fun InlineReportCard(
    defaultTargetType: String = "CHALLENGE",
    defaultTargetId: String = "",
    onCancel: () -> Unit,
    onSubmit: (targetType: String, targetId: String, reason: String, details: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var targetType by remember(defaultTargetType) { mutableStateOf(defaultTargetType) }
    val targetId = remember(defaultTargetId) { defaultTargetId.ifBlank { "general_platform" } }
    var reason by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = CardShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text("Report", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ISSUE" to "Issue",
                    "BUG" to "Bug",
                    "FEATURE" to "Idea",
                    "CHALLENGE" to "Challenge",
                    "USER" to "User",
                    "GROUP" to "Group",
                    "APPEAL" to "Appeal"
                ).forEach { (typeKey, label) ->
                    FilterChip(
                        selected = targetType == typeKey,
                        onClick = { targetType = typeKey },
                        shape = ControlShape,
                        label = { Text(label) }
                    )
                }
            }
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Reason") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = details,
                onValueChange = { details = it },
                label = { Text("Details") },
                minLines = 2,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onCancel,
                    shape = ControlShape,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = reason.trim().length >= 2 && targetId.isNotBlank(),
                    onClick = { onSubmit(targetType, targetId, reason, details) },
                    shape = ControlShape,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Submit", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
