package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.example.ui.icons.filled.Remove
import com.example.ui.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.ReminderSchedule
import com.example.domain.model.HabitDifficulty
import com.example.domain.model.HabitItem
import com.example.domain.model.HabitType
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.PriorityLevel
import com.example.domain.model.ScheduleType
import com.example.domain.model.TaskItem
import com.example.domain.model.VisibilityScope
import com.example.engines.Engine2TrackingRepository
import com.example.ui.components.ClockTimeChip
import com.example.ui.components.ReminderPickerRow
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.formatShortDate
import com.example.ui.components.parseSafeColor
import com.example.ui.components.pressScale
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import java.util.Calendar
import java.util.Locale

@Composable
fun CreateTaskScreen(
    initialTask: TaskItem? = null,
    initialReminder: ReminderSchedule? = null,
    onBack: () -> Unit,
    onCreate: (
        title: String,
        notes: String,
        category: String,
        priority: PriorityLevel,
        daysFromNow: Long,
        subtasks: List<String>,
        startMinuteOfDay: Long,
        endMinuteOfDay: Long,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int
    ) -> Unit
) {
    BackHandler(onBack = onBack)

    val initialCal = remember { Calendar.getInstance() }
    val defaultStartMin = remember {
        val raw = initialCal.get(Calendar.HOUR_OF_DAY) * 60 + (initialCal.get(Calendar.MINUTE) / 15) * 15
        raw.coerceIn(0, 1380)
    }
    val defaultEndMin = remember { (defaultStartMin + 60).coerceAtMost(1440) }
    val initialDayOffset = remember(initialTask?.id) {
        if (initialTask == null) {
            0L
        } else {
            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val startOfDue = Calendar.getInstance().apply {
                timeInMillis = initialTask.dueDateMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            ((startOfDue - startOfToday) / 86_400_000L)
        }
    }

    var title by remember(initialTask?.id) { mutableStateOf(initialTask?.title ?: "") }
    var notes by remember(initialTask?.id) { mutableStateOf(initialTask?.notes ?: "") }
    var category by remember(initialTask?.id) { mutableStateOf(initialTask?.category?.takeIf { it.isNotBlank() } ?: "Study") }
    var priority by remember(initialTask?.id) { mutableStateOf(PriorityLevel.fromRaw(initialTask?.priority)) }
    var daysFromNow by remember(initialTask?.id) { mutableStateOf(initialDayOffset) }
    var subtaskLine by remember(initialTask?.id) { mutableStateOf(initialTask?.subtasks?.joinToString(", ") ?: "") }
    var startMinuteOfDay by remember(initialTask?.id) {
        mutableIntStateOf(initialTask?.let { Engine2TrackingRepository.effectiveStartMinuteOfDay(it) } ?: defaultStartMin)
    }
    var endMinuteOfDay by remember(initialTask?.id) {
        mutableIntStateOf(initialTask?.let { Engine2TrackingRepository.effectiveEndMinuteOfDay(it) } ?: defaultEndMin)
    }
    var reminderEnabled by remember(initialTask?.id, initialReminder?.enabled) {
        mutableStateOf(initialReminder?.enabled ?: (initialTask == null))
    }
    var reminderHour by remember(initialTask?.id, initialReminder?.hour) {
        mutableIntStateOf(initialReminder?.hour ?: (startMinuteOfDay / 60))
    }
    var reminderMinute by remember(initialTask?.id, initialReminder?.minute) {
        mutableIntStateOf(initialReminder?.minute ?: (startMinuteOfDay % 60))
    }
    var reminderCustomized by remember(initialTask?.id) { mutableStateOf(initialReminder != null) }

    fun applyTaskStartTime(newStart: Int) {
        val duration = (endMinuteOfDay - startMinuteOfDay).coerceAtLeast(15)
        val clampedStart = newStart.coerceIn(0, 1435)
        startMinuteOfDay = clampedStart
        endMinuteOfDay = (clampedStart + duration).coerceIn(clampedStart + 5, 1440)
        if (!reminderCustomized) {
            reminderHour = clampedStart / 60
            reminderMinute = clampedStart % 60
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = if (initialTask != null) "Edit Task" else "New Task",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Task title") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_title_input")
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                minLines = 2,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Category", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlatformCatalogs.categories.take(6).forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        shape = ControlShape,
                        label = { Text(cat) }
                    )
                }
            }

            Text("Priority", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PriorityLevel.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        shape = ControlShape,
                        label = { Text(p.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            Text("Due date", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val baseOptions = listOf(0L to "Today", 1L to "Tomorrow", 3L to "In 3d", 7L to "In 7d")
                val dayOptions = if (initialTask != null && baseOptions.none { it.first == initialDayOffset }) {
                    listOf(initialDayOffset to formatShortDate(initialTask.dueDateMillis)) + baseOptions
                } else {
                    baseOptions
                }
                dayOptions.forEach { (d, label) ->
                    FilterChip(
                        selected = daysFromNow == d,
                        onClick = { daysFromNow = d },
                        shape = ControlShape,
                        label = { Text(label) }
                    )
                }
            }

            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Time Window", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${Engine2TrackingRepository.formatMinuteOfDay(startMinuteOfDay)} – " +
                                    "${Engine2TrackingRepository.formatMinuteOfDay(endMinuteOfDay)} " +
                                    "(${endMinuteOfDay - startMinuteOfDay}m)",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Now (+1h)" to (defaultStartMin to defaultEndMin),
                            "9–10 AM" to (540 to 600),
                            "2–3 PM" to (840 to 900),
                            "6–7 PM" to (1080 to 1140)
                        ).forEach { (label, range) ->
                            val selected = startMinuteOfDay == range.first && endMinuteOfDay == range.second
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    startMinuteOfDay = range.first
                                    endMinuteOfDay = range.second
                                    if (!reminderCustomized) {
                                        reminderHour = range.first / 60
                                        reminderMinute = range.first % 60
                                    }
                                },
                                shape = ControlShape,
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ClockTimeChip(
                            label = "Start",
                            hour = (startMinuteOfDay / 60).coerceIn(0, 23),
                            minute = (startMinuteOfDay % 60).coerceIn(0, 59),
                            dialogTitle = "Start time",
                            onTimePicked = { h, m -> applyTaskStartTime(h * 60 + m) },
                            modifier = Modifier.weight(1f)
                        )
                        val endDisplayHour = if (endMinuteOfDay >= 1440) 23 else endMinuteOfDay / 60
                        val endDisplayMinute = if (endMinuteOfDay >= 1440) 59 else endMinuteOfDay % 60
                        ClockTimeChip(
                            label = "End",
                            hour = endDisplayHour,
                            minute = endDisplayMinute,
                            dialogTitle = "End time",
                            onTimePicked = { h, m ->
                                val raw = h * 60 + m
                                endMinuteOfDay = if (raw == 0 && startMinuteOfDay > 0) {
                                    1440
                                } else {
                                    raw.coerceIn(startMinuteOfDay + 1, 1440)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = subtaskLine,
                onValueChange = { subtaskLine = it },
                label = { Text("Subtasks (comma-separated)") },
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )

            ReminderPickerRow(
                enabled = reminderEnabled,
                hour = reminderHour,
                minute = reminderMinute,
                onToggleEnabled = { reminderEnabled = it },
                onTimeChange = { h, m ->
                    reminderCustomized = true
                    reminderHour = h
                    reminderMinute = m
                },
                label = "Reminder",
                showDaySelector = false
            )

            Spacer(Modifier.height(4.dp))

            val saveInteraction = remember { MutableInteractionSource() }
            Button(
                enabled = title.trim().isNotEmpty(),
                onClick = {
                    val subs = subtaskLine.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onCreate(
                        title, notes, category, priority, daysFromNow, subs,
                        startMinuteOfDay.toLong(), endMinuteOfDay.toLong(),
                        reminderEnabled, reminderHour, reminderMinute
                    )
                },
                interactionSource = saveInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(saveInteraction)
                    .testTag("save_task_button")
            ) {
                Text(if (initialTask != null) "Save Changes" else "Save Task", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun CreateHabitScreen(
    existingHabits: List<HabitItem>,
    initialHabit: HabitItem? = null,
    initialReminder: ReminderSchedule? = null,
    onBack: () -> Unit,
    onCreate: (
        title: String,
        desc: String,
        category: String,
        scheduleType: ScheduleType,
        scheduledDays: List<Long>,
        weeklyTargetCount: Long,
        targetValue: Long,
        minCompletionValue: Long,
        unit: String,
        reduceGoal: Boolean,
        difficulty: HabitDifficulty,
        priority: PriorityLevel,
        visibility: VisibilityScope,
        startMinuteOfDay: Long,
        endMinuteOfDay: Long,
        stackAfterHabitId: String,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        habitType: HabitType,
        anytimeToday: Boolean,
        colorHex: String,
        promptQuestion: String,
        reminderDays: List<Int>
    ) -> Unit
) {
    BackHandler(onBack = onBack)

    val initialCal = remember { Calendar.getInstance() }
    val defaultStartMin = remember {
        val raw = initialCal.get(Calendar.HOUR_OF_DAY) * 60 + (initialCal.get(Calendar.MINUTE) / 15) * 15
        raw.coerceIn(0, 1380)
    }
    val defaultEndMin = remember { (defaultStartMin + 60).coerceAtMost(1440) }

    var title by remember(initialHabit?.id) { mutableStateOf(initialHabit?.title ?: "") }
    var desc by remember(initialHabit?.id) { mutableStateOf(initialHabit?.description ?: "") }
    var category by remember(initialHabit?.id) { mutableStateOf(initialHabit?.category?.takeIf { it.isNotBlank() } ?: "Study") }
    var scheduleType by remember(initialHabit?.id) {
        mutableStateOf(
            when (ScheduleType.fromRaw(initialHabit?.scheduleType)) {
                ScheduleType.WEEKLY_DAYS -> ScheduleType.WEEKLY_DAYS
                else -> ScheduleType.DAILY
            }
        )
    }
    val selectedDays = remember(initialHabit?.id) {
        mutableStateListOf<Long>().apply {
            val seed = initialHabit?.scheduledDays?.takeIf { it.isNotEmpty() } ?: listOf(1L, 2L, 3L, 4L, 5L)
            addAll(seed)
        }
    }
    var targetStr by remember(initialHabit?.id) {
        mutableStateOf((initialHabit?.targetValue ?: 30L).coerceAtLeast(1L).toString())
    }
    var unit by remember(initialHabit?.id) { mutableStateOf(initialHabit?.unit?.takeIf { it.isNotBlank() } ?: "minutes") }
    val difficulty by remember(initialHabit?.id) { mutableStateOf(HabitDifficulty.fromRaw(initialHabit?.difficulty)) }
    var visibility by remember(initialHabit?.id) { mutableStateOf(VisibilityScope.fromRaw(initialHabit?.visibility)) }
    var startMinuteOfDay by remember(initialHabit?.id) {
        mutableIntStateOf(initialHabit?.let { Engine2TrackingRepository.effectiveStartMinuteOfDay(it) } ?: defaultStartMin)
    }
    var endMinuteOfDay by remember(initialHabit?.id) {
        mutableIntStateOf(initialHabit?.let { Engine2TrackingRepository.effectiveEndMinuteOfDay(it) } ?: defaultEndMin)
    }
    var anytimeToday by remember(initialHabit?.id) { mutableStateOf(initialHabit?.anytimeToday ?: false) }
    var stackAfterId by remember(initialHabit?.id) { mutableStateOf(initialHabit?.stackAfterHabitId ?: "") }
    var reminderEnabled by remember(initialHabit?.id, initialReminder?.enabled) {
        mutableStateOf(initialReminder?.enabled ?: (initialHabit == null))
    }
    var reminderHour by remember(initialHabit?.id, initialReminder?.hour) {
        mutableIntStateOf(initialReminder?.hour ?: (startMinuteOfDay / 60))
    }
    var reminderMinute by remember(initialHabit?.id, initialReminder?.minute) {
        mutableIntStateOf(initialReminder?.minute ?: (startMinuteOfDay % 60))
    }
    var reminderDays by remember(initialHabit?.id, initialReminder?.daysOfWeek) {
        mutableStateOf(initialReminder?.daysOfWeek ?: ReminderSchedule.ALL_DAYS)
    }
    var reminderCustomized by remember(initialHabit?.id) { mutableStateOf(initialReminder != null) }

    fun applyStartTime(newStart: Int) {
        anytimeToday = false
        val duration = (endMinuteOfDay - startMinuteOfDay).coerceAtLeast(15)
        val clampedStart = newStart.coerceIn(0, 1435)
        startMinuteOfDay = clampedStart
        endMinuteOfDay = (clampedStart + duration).coerceIn(clampedStart + 5, 1440)
        if (!reminderCustomized) {
            reminderHour = clampedStart / 60
            reminderMinute = clampedStart % 60
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = if (initialHabit != null) "Edit Habit" else "New Habit",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Habit title") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("habit_title_input")
            )

            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Cue / notes (optional)") },
                singleLine = true,
                shape = ControlShape,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Category", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlatformCatalogs.categories.take(6).forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        shape = ControlShape,
                        label = { Text(cat) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = targetStr,
                    onValueChange = { targetStr = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text("Daily target") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = ControlShape,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("habit_target_input")
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it.take(30) },
                    label = { Text("Unit") },
                    singleLine = true,
                    shape = ControlShape,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("habit_unit_input")
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("minutes", "pages", "questions", "sessions", "km").forEach { preset ->
                    FilterChip(
                        selected = unit.equals(preset, ignoreCase = true),
                        onClick = { unit = preset },
                        shape = ControlShape,
                        label = { Text(preset) }
                    )
                }
            }

            Text("Frequency", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ScheduleType.DAILY to "Every day",
                    ScheduleType.WEEKLY_DAYS to "Specific days"
                ).forEach { (st, label) ->
                    FilterChip(
                        selected = scheduleType == st,
                        onClick = { scheduleType = st },
                        shape = ControlShape,
                        label = { Text(label) }
                    )
                }
            }

            AnimatedVisibility(visible = scheduleType == ScheduleType.WEEKLY_DAYS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf(
                        7L to "S", 1L to "M", 2L to "T", 3L to "W",
                        4L to "T", 5L to "F", 6L to "S"
                    ).forEach { (dayNum, label) ->
                        val active = selectedDays.contains(dayNum)
                        Surface(
                            shape = ControlShape,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .size(44.dp)
                                .clip(ControlShape)
                                .clickable {
                                    if (active && selectedDays.size > 1) selectedDays.remove(dayNum)
                                    else if (!active) selectedDays.add(dayNum)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Time Window", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (anytimeToday) {
                                    "Anytime today (flexible)"
                                } else {
                                    "${Engine2TrackingRepository.formatMinuteOfDay(startMinuteOfDay)} – " +
                                        "${Engine2TrackingRepository.formatMinuteOfDay(endMinuteOfDay)} " +
                                        "(${endMinuteOfDay - startMinuteOfDay}m)"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Now (+1h)" to (defaultStartMin to defaultEndMin),
                            "9–10 AM" to (540 to 600),
                            "2–3 PM" to (840 to 900),
                            "6–7 PM" to (1080 to 1140)
                        ).forEach { (label, range) ->
                            val selected = !anytimeToday && startMinuteOfDay == range.first && endMinuteOfDay == range.second
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    anytimeToday = false
                                    startMinuteOfDay = range.first
                                    endMinuteOfDay = range.second
                                    if (!reminderCustomized) {
                                        reminderHour = range.first / 60
                                        reminderMinute = range.first % 60
                                    }
                                },
                                shape = ControlShape,
                                label = { Text(label) }
                            )
                        }
                        FilterChip(
                            selected = anytimeToday,
                            onClick = { anytimeToday = !anytimeToday },
                            shape = ControlShape,
                            label = { Text("Anytime") }
                        )
                    }

                    AnimatedVisibility(visible = !anytimeToday) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ClockTimeChip(
                                label = "Start",
                                hour = (startMinuteOfDay / 60).coerceIn(0, 23),
                                minute = (startMinuteOfDay % 60).coerceIn(0, 59),
                                dialogTitle = "Start time",
                                onTimePicked = { h, m -> applyStartTime(h * 60 + m) },
                                modifier = Modifier.weight(1f)
                            )
                            val endDisplayHour = if (endMinuteOfDay >= 1440) 23 else endMinuteOfDay / 60
                            val endDisplayMinute = if (endMinuteOfDay >= 1440) 59 else endMinuteOfDay % 60
                            ClockTimeChip(
                                label = "End",
                                hour = endDisplayHour,
                                minute = endDisplayMinute,
                                dialogTitle = "End time",
                                onTimePicked = { h, m ->
                                    val raw = h * 60 + m
                                    endMinuteOfDay = if (raw == 0 && startMinuteOfDay > 0) {
                                        1440
                                    } else {
                                        raw.coerceIn(startMinuteOfDay + 1, 1440)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Text("Privacy", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VisibilityScope.entries.forEach { v ->
                    FilterChip(
                        selected = visibility == v,
                        onClick = { visibility = v },
                        shape = ControlShape,
                        label = { Text(v.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            val stackCandidates = remember(existingHabits, initialHabit?.id) {
                existingHabits.filter { it.id != initialHabit?.id }
            }
            if (stackCandidates.isNotEmpty()) {
                Text("Stack after", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = stackAfterId.isBlank(),
                        onClick = { stackAfterId = "" },
                        shape = ControlShape,
                        label = { Text("None") }
                    )
                    stackCandidates.take(5).forEach { h ->
                        FilterChip(
                            selected = stackAfterId == h.id,
                            onClick = { stackAfterId = h.id },
                            shape = ControlShape,
                            label = { Text(h.title.take(18)) }
                        )
                    }
                }
            }

            ReminderPickerRow(
                enabled = reminderEnabled,
                hour = reminderHour,
                minute = reminderMinute,
                onToggleEnabled = { reminderEnabled = it },
                onTimeChange = { h, m ->
                    reminderCustomized = true
                    reminderHour = h
                    reminderMinute = m
                },
                label = "Reminder",
                showDaySelector = true,
                daysOfWeek = reminderDays,
                onDaysChange = { reminderDays = it }
            )

            Spacer(Modifier.height(4.dp))

            val isTargetValid = unit.trim().isNotEmpty() && (targetStr.toLongOrNull() ?: 0L) >= 1L
            val saveInteraction = remember { MutableInteractionSource() }
            Button(
                enabled = title.trim().isNotEmpty() && isTargetValid,
                onClick = {
                    val target = (targetStr.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                    val days = if (scheduleType == ScheduleType.WEEKLY_DAYS) selectedDays.sorted() else listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L)
                    val hType = if (target > 1L) HabitType.MEASURABLE else HabitType.YES_NO
                    onCreate(
                        title, desc, category, scheduleType, days,
                        days.size.toLong(),
                        target, target, unit.trim(),
                        initialHabit?.reduceGoal ?: false,
                        difficulty,
                        PriorityLevel.fromRaw(initialHabit?.priority),
                        visibility,
                        startMinuteOfDay.toLong(),
                        endMinuteOfDay.toLong(),
                        stackAfterId, reminderEnabled, reminderHour, reminderMinute,
                        hType,
                        anytimeToday,
                        initialHabit?.colorHex ?: "#22C55E",
                        initialHabit?.promptQuestion ?: "",
                        reminderDays
                    )
                },
                interactionSource = saveInteraction,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(saveInteraction)
                    .testTag("save_habit_button")
            ) {
                Text(if (initialHabit != null) "Save Changes" else "Save Habit", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun HabitLogValueDialog(
    habit: HabitItem,
    currentValue: Long,
    onDismiss: () -> Unit,
    onConfirmValue: (Long) -> Unit
) {
    var inputStr by remember(habit.id, currentValue) {
        mutableStateOf(currentValue.coerceAtLeast(0L).toString())
    }
    val parsed = inputStr.toLongOrNull()?.coerceIn(0L, 100000L)
    val accentColor = remember(habit.colorHex) { parseSafeColor(habit.colorHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = {
            Text(
                text = habit.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = habit.promptQuestion.ifBlank {
                        val qualifier = if (habit.reduceGoal) "At most " else ""
                        "Target: $qualifier${habit.targetValue} ${habit.unit}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputStr,
                    onValueChange = { inputStr = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text("Logged ${habit.unit}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("habit_log_value_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val base = parsed ?: 0L
                    listOf(
                        "+1" to (base + 1L),
                        "+5" to (base + 5L),
                        "Target (${habit.targetValue})" to habit.targetValue
                    ).forEach { (label, targetNum) ->
                        FilterChip(
                            selected = parsed == targetNum,
                            onClick = { inputStr = targetNum.coerceIn(0L, 100000L).toString() },
                            shape = ControlShape,
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = parsed != null,
                onClick = { if (parsed != null) onConfirmValue(parsed) },
                shape = ControlShape,
                modifier = Modifier.testTag("confirm_habit_log_value_button")
            ) {
                Text("Save", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = ControlShape) {
                Text("Cancel", color = accentColor)
            }
        }
    )
}

