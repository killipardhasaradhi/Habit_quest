package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitDifficulty
import com.example.domain.model.HabitItem
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.PriorityLevel
import com.example.domain.model.ScheduleType
import com.example.domain.model.TaskItem
import com.example.domain.model.VisibilityScope
import com.example.engines.Engine2TrackingRepository
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatShortDate
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberStreak
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseAlert

private enum class TaskFilter { PENDING, COMPLETED, OVERDUE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsTasksScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    showAddTaskDialog: Boolean,
    onSetShowAddTaskDialog: (Boolean) -> Unit,
    showAddHabitDialog: Boolean,
    onSetShowAddHabitDialog: (Boolean) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var taskFilter by remember { mutableStateOf(TaskFilter.PENDING) }
    var showAddRoutineDialog by remember { mutableStateOf(false) }

    val now = remember { System.currentTimeMillis() }
    val filteredTasks = remember(data.tasks, taskFilter) {
        when (taskFilter) {
            TaskFilter.PENDING -> data.tasks.filter { !it.completed }
            TaskFilter.COMPLETED -> data.tasks.filter { it.completed }
            TaskFilter.OVERDUE -> data.tasks.filter { !it.completed && it.dueDateMillis < now - 86_400_000L }
        }
    }

    val activeHabits = data.habits.filter { !it.archived }
    val checkInsByHabit = remember(data.checkIns) { data.checkIns.groupBy { it.habitId } }

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Habits & Routines (${activeHabits.size})") },
                modifier = Modifier.testTag("tab_habits")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("One-Time Tasks (${data.tasks.size})") },
                modifier = Modifier.testTag("tab_tasks")
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSetShowAddHabitDialog(true) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("create_habit_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Custom Habit")
                        }
                        OutlinedButton(
                            onClick = { showAddRoutineDialog = true },
                            enabled = activeHabits.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("create_routine_button")
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New Routine")
                        }
                    }
                }

                // Ready-made Student Habit Templates (HAB-12)
                item {
                    SectionHeader(
                        title = "Starter Habit Templates",
                        subtitle = "One-tap measurable habits with explicit units"
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(PlatformCatalogs.habitTemplates, key = { it.id }) { tpl ->
                            Card(
                                modifier = Modifier.width(220.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(tpl.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(tpl.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        "${tpl.targetValue} ${tpl.unit} · Min ${tpl.minCompletionValue}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.addHabitFromTemplate(tpl) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Add Habit")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "Your Habits (${activeHabits.size})",
                        subtitle = "14-day consistency matrix · Private by default"
                    )
                }

                if (activeHabits.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Repeat,
                            title = "No habits created yet",
                            message = "Add a template above or design a habit with your own target and unit."
                        )
                    }
                } else {
                    items(activeHabits, key = { it.id }) { habit ->
                        HabitDetailCard(
                            habit = habit,
                            checkIns = checkInsByHabit[habit.id].orEmpty(),
                            onTogglePause = { viewModel.toggleHabitPaused(habit) },
                            onArchive = { viewModel.archiveHabit(habit) }
                        )
                    }
                }

                if (data.routines.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Saved Routines (${data.routines.size})",
                            subtitle = "Ordered sequence of habits"
                        )
                    }
                    items(data.routines, key = { it.id }) { routine ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(routine.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${routine.orderedHabitIds.size} steps · ${routine.reminderTime}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteRoutine(routine.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete routine")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TaskFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = taskFilter == f,
                                    onClick = { taskFilter = f },
                                    label = { Text(f.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                        IconButton(
                            onClick = { onSetShowAddTaskDialog(true) },
                            modifier = Modifier.testTag("add_task_icon_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add task")
                        }
                    }
                }

                if (filteredTasks.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.TaskAlt,
                            title = "No ${taskFilter.name.lowercase()} tasks",
                            message = "One-time tasks keep assignments and deadlines separate from habit streaks.",
                            actionLabel = "Create Task",
                            onAction = { onSetShowAddTaskDialog(true) }
                        )
                    }
                } else {
                    items(filteredTasks, key = { it.id }) { task ->
                        ManageTaskCard(
                            task = task,
                            onToggleComplete = { viewModel.toggleTaskCompleted(task, !task.completed) },
                            onToggleSubtask = { sub -> viewModel.toggleSubtask(task, sub) },
                            onRescheduleTomorrow = {
                                viewModel.rescheduleTask(task.id, System.currentTimeMillis() + 86_400_000L)
                            },
                            onDelete = { viewModel.deleteTask(task.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddTaskDialog) {
        CreateTaskDialog(
            onDismiss = { onSetShowAddTaskDialog(false) },
            onCreate = { title, notes, category, priority, daysFromNow, subtasks ->
                val dueMillis = System.currentTimeMillis() + daysFromNow * 86_400_000L
                viewModel.createTask(title, notes, category, priority, dueMillis, subtasks)
                onSetShowAddTaskDialog(false)
            }
        )
    }

    if (showAddHabitDialog) {
        CreateHabitDialog(
            existingHabits = activeHabits,
            onDismiss = { onSetShowAddHabitDialog(false) },
            onCreate = { title, desc, cat, sched, days, weeklyCount, target, minVal, unit, reduce, diff, prio, vis, stackId ->
                viewModel.createHabit(
                    title, desc, cat, sched, days, weeklyCount, target, minVal, unit, reduce, diff, prio, vis, stackId
                )
                onSetShowAddHabitDialog(false)
            }
        )
    }

    if (showAddRoutineDialog) {
        CreateRoutineDialog(
            habits = activeHabits,
            onDismiss = { showAddRoutineDialog = false },
            onCreate = { title, desc, orderedIds, reminder ->
                viewModel.createRoutine(title, desc, orderedIds, reminder)
                showAddRoutineDialog = false
            }
        )
    }
}

@Composable
private fun HabitDetailCard(
    habit: HabitItem,
    checkIns: List<HabitCheckIn>,
    onTogglePause: () -> Unit,
    onArchive: () -> Unit
) {
    val byDate = remember(checkIns) { checkIns.associateBy { it.dateKey } }
    val recentEdits = remember(checkIns) { checkIns.filter { it.editCount > 0L }.take(2) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(habit.title, style = MaterialTheme.typography.titleMedium)
                        if (habit.visibility == VisibilityScope.PRIVATE.name) {
                            Icon(Icons.Default.Lock, contentDescription = "Private habit", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        "${habit.category} · ${habit.targetValue} ${habit.unit} · ${habit.scheduleType} · Streak ${habit.currentStreak}d (Best ${habit.bestStreak}d)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            if (habit.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (habit.paused) "Resume habit" else "Pause habit"
                        )
                    }
                    IconButton(onClick = onArchive) {
                        Icon(Icons.Default.Archive, contentDescription = "Archive habit")
                    }
                }
            }

            // 14-day habit calendar dot matrix (TRK-09)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("14d", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (offset in 13 downTo 0) {
                        val dk = Engine2TrackingRepository.dateKeyDaysAgo(offset)
                        val st = CheckInStatus.fromRaw(byDate[dk]?.status)
                        val dotColor = when (st) {
                            CheckInStatus.COMPLETED -> EmeraldSuccess
                            CheckInStatus.REST_DAY -> AmberStreak
                            CheckInStatus.PARTIAL -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }

            if (recentEdits.isNotEmpty()) {
                val edit = recentEdits.first()
                Text(
                    text = "Audit (${edit.dateKey}): edited ${edit.editCount}x — ${edit.lastEditNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ManageTaskCard(
    task: TaskItem,
    onToggleComplete: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onRescheduleTomorrow: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleComplete) {
                    Icon(
                        if (task.completed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = "Toggle complete",
                        tint = if (task.completed) EmeraldSuccess else MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                    )
                    Text(
                        "${task.category} · ${task.priority} · Due ${formatShortDate(task.dueDateMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!task.completed) {
                    IconButton(onClick = onRescheduleTomorrow) {
                        Icon(Icons.Default.CalendarToday, contentDescription = "Reschedule +1 day")
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete task", tint = RoseAlert)
                }
            }
            if (task.notes.isNotBlank()) {
                Text(task.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            task.subtasks.forEach { sub ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = task.completedSubtasks.contains(sub),
                        onCheckedChange = { onToggleSubtask(sub) }
                    )
                    Text(sub, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun CreateTaskDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, notes: String, category: String, priority: PriorityLevel, daysFromNow: Long, subtasks: List<String>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Study") }
    var priority by remember { mutableStateOf(PriorityLevel.MEDIUM) }
    var daysFromNow by remember { mutableStateOf(1L) }
    var subtaskLine by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New One-Time Task") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("task_title_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformCatalogs.categories.take(5).forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                Text("Priority & Deadline", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PriorityLevel.entries.forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.name) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0L to "Today", 1L to "Tomorrow", 3L to "In 3d", 7L to "In 7d").forEach { (d, label) ->
                        FilterChip(selected = daysFromNow == d, onClick = { daysFromNow = d }, label = { Text(label) })
                    }
                }
                OutlinedTextField(
                    value = subtaskLine,
                    onValueChange = { subtaskLine = it },
                    label = { Text("Subtasks (comma-separated, optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty(),
                onClick = {
                    val subs = subtaskLine.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onCreate(title, notes, category, priority, daysFromNow, subs)
                },
                modifier = Modifier.testTag("save_task_button")
            ) {
                Text("Save Task")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateHabitDialog(
    existingHabits: List<HabitItem>,
    onDismiss: () -> Unit,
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
        stackAfterHabitId: String
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Study") }
    var scheduleType by remember { mutableStateOf(ScheduleType.DAILY) }
    var targetStr by remember { mutableStateOf("20") }
    var minStr by remember { mutableStateOf("5") }
    var unit by remember { mutableStateOf("minutes") }
    var reduceGoal by remember { mutableStateOf(false) }
    var difficulty by remember { mutableStateOf(HabitDifficulty.MEDIUM) }
    var visibility by remember { mutableStateOf(VisibilityScope.PRIVATE) }
    var stackAfterId by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Measurable Habit") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Habit name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("habit_title_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description / cue") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetStr,
                        onValueChange = { targetStr = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Target") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minStr,
                        onValueChange = { minStr = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("Min") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit (minutes, pages, questions...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformCatalogs.categories.take(6).forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                    }
                }
                Text("Schedule", style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScheduleType.entries.forEach { st ->
                        FilterChip(selected = scheduleType == st, onClick = { scheduleType = st }, label = { Text(st.name) })
                    }
                }
                Text("Privacy (Private by default)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisibilityScope.entries.forEach { v ->
                        FilterChip(selected = visibility == v, onClick = { visibility = v }, label = { Text(v.name) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reduce / avoid behaviour goal", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = reduceGoal, onCheckedChange = { reduceGoal = it })
                }
                if (existingHabits.isNotEmpty()) {
                    Text("Stack after habit (optional)", style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = stackAfterId.isBlank(), onClick = { stackAfterId = "" }, label = { Text("None") })
                        existingHabits.take(5).forEach { h ->
                            FilterChip(selected = stackAfterId == h.id, onClick = { stackAfterId = h.id }, label = { Text(h.title.take(16)) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty() && unit.trim().isNotEmpty(),
                onClick = {
                    val target = (targetStr.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                    val minVal = (minStr.toLongOrNull() ?: 1L).coerceIn(1L, target)
                    onCreate(
                        title,
                        desc,
                        category,
                        scheduleType,
                        listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
                        if (scheduleType == ScheduleType.FLEX_WEEKLY) 3L else 7L,
                        target,
                        minVal,
                        unit,
                        reduceGoal,
                        difficulty,
                        PriorityLevel.MEDIUM,
                        visibility,
                        stackAfterId
                    )
                },
                modifier = Modifier.testTag("save_habit_button")
            ) {
                Text("Save Habit")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateRoutineDialog(
    habits: List<HabitItem>,
    onDismiss: () -> Unit,
    onCreate: (title: String, desc: String, orderedIds: List<String>, reminderTime: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var reminder by remember { mutableStateOf("07:30") }
    val selectedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Ordered Routine") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Routine title (e.g. Morning Study Block)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reminder,
                    onValueChange = { reminder = it },
                    label = { Text("Reminder cue time (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Tap habits in sequence:", style = MaterialTheme.typography.labelLarge)
                habits.forEach { h ->
                    val idx = selectedIds.indexOf(h.id)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = idx >= 0,
                            onCheckedChange = { checked ->
                                if (checked) selectedIds.add(h.id) else selectedIds.remove(h.id)
                            }
                        )
                        Text(
                            text = if (idx >= 0) "${idx + 1}. ${h.title}" else h.title,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty() && selectedIds.isNotEmpty(),
                onClick = { onCreate(title, "Ordered student habit sequence", selectedIds.toList(), reminder) }
            ) {
                Text("Save Routine")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
