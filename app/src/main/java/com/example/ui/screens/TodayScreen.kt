package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitItem
import com.example.domain.model.HabitRoutine
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.PriorityLevel
import com.example.domain.model.TaskItem
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HeroProgressBanner
import com.example.ui.components.LogHabitDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatBadgeChip
import com.example.ui.components.formatShortDate
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberStreak
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.RoseSoft

@Composable
fun TodayScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    onNavigateToTrack: () -> Unit,
    onQuickAddTask: () -> Unit,
    onQuickAddHabit: () -> Unit
) {
    var loggingHabit by remember { mutableStateOf<HabitItem?>(null) }

    val profile = data.profile
    val currentLevel = profile?.level ?: 1L
    val currentXp = profile?.xp ?: 0L
    val levelFloor = PlatformCatalogs.xpThresholdForLevel(currentLevel)
    val nextLevelXp = PlatformCatalogs.xpThresholdForLevel(currentLevel + 1L)

    val openTasks = data.tasks.filter { !it.completed }
    val scheduledHabits = data.todayScheduledHabits
    val habitMap = remember(data.habits) { data.habits.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            HeroProgressBanner(
                displayName = profile?.displayName ?: "Student",
                level = currentLevel,
                xp = currentXp,
                nextLevelXp = nextLevelXp,
                currentLevelXpFloor = levelFloor,
                coins = profile?.coins ?: 0L,
                todayEarnedXp = data.todayEarnedXp,
                dailyXpCap = PlatformCatalogs.DAILY_XP_CAP,
                todayHabitPercent = data.todayHabitCompletionPercent
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onQuickAddTask,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("today_add_task_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Task")
                }
                Button(
                    onClick = onQuickAddHabit,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("today_add_habit_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Habit")
                }
            }
        }

        // --- SECTION 1: ONE-TIME TASKS (Separate tracking logic - Rule 1) ---
        item {
            SectionHeader(
                title = "One-Time Tasks",
                subtitle = "Deadlines tracked independently from habit streaks",
                actionLabel = "All (${data.tasks.size})",
                onAction = onNavigateToTrack
            )
        }

        if (openTasks.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.TaskAlt,
                    title = "No pending one-time tasks",
                    message = "Add an assignment, lab submission, or errand with a deadline.",
                    actionLabel = "Add Task",
                    onAction = onQuickAddTask
                )
            }
        } else {
            items(openTasks.take(5), key = { "task_${it.id}" }) { task ->
                TodayTaskCard(
                    task = task,
                    onToggleComplete = { viewModel.toggleTaskCompleted(task, !task.completed) },
                    onToggleSubtask = { sub -> viewModel.toggleSubtask(task, sub) }
                )
            }
        }

        // --- SECTION 2: SCHEDULED HABITS TODAY ---
        item {
            SectionHeader(
                title = "Today's Habits",
                subtitle = "Rest days preserve streaks · Explicit targets & units",
                actionLabel = "Manage",
                onAction = onNavigateToTrack
            )
        }

        if (scheduledHabits.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Repeat,
                    title = "No habits scheduled today",
                    message = "Create a custom habit or start quickly from student templates.",
                    actionLabel = "Create Habit",
                    onAction = onQuickAddHabit
                )
            }
        } else {
            items(scheduledHabits, key = { "habit_${it.id}" }) { habit ->
                val checkIn = data.todayCheckInMap[habit.id]
                TodayHabitCard(
                    habit = habit,
                    loggedValue = checkIn?.loggedValue ?: 0L,
                    status = CheckInStatus.fromRaw(checkIn?.status),
                    onOpenLogger = { loggingHabit = habit },
                    onQuickComplete = {
                        viewModel.logHabitCheckIn(habit, loggedValue = habit.targetValue)
                    },
                    onToggleRestDay = {
                        val currentlyRest = CheckInStatus.fromRaw(checkIn?.status) == CheckInStatus.REST_DAY
                        viewModel.logHabitCheckIn(
                            habit = habit,
                            loggedValue = 0L,
                            markRestDay = !currentlyRest
                        )
                    }
                )
            }
        }

        // --- SECTION 3: HABIT ROUTINES (Rule 3: No Duplicate Completions) ---
        if (data.routines.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Ordered Routines",
                    subtitle = "Steps sync directly to your habit check-ins (no double XP)"
                )
            }
            items(data.routines, key = { "routine_${it.id}" }) { routine ->
                RoutineRunnerCard(
                    routine = routine,
                    habitMap = habitMap,
                    todayCheckIns = data.todayCheckInMap,
                    onCompleteStep = { h -> viewModel.completeRoutineStep(routine, h) }
                )
            }
        }
    }

    loggingHabit?.let { habit ->
        LogHabitDialog(
            habit = habit,
            existingCheckIn = data.todayCheckInMap[habit.id],
            onDismiss = { loggingHabit = null },
            onSubmit = { amount, isRest, note ->
                viewModel.logHabitCheckIn(
                    habit = habit,
                    loggedValue = amount,
                    markRestDay = isRest,
                    editNote = note
                )
                loggingHabit = null
            }
        )
    }
}

@Composable
private fun TodayTaskCard(
    task: TaskItem,
    onToggleComplete: () -> Unit,
    onToggleSubtask: (String) -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    val isOverdue = !task.completed && task.dueDateMillis < now - 86_400_000L
    val priority = PriorityLevel.fromRaw(task.priority)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleComplete,
                    modifier = Modifier.testTag("complete_task_${task.id}")
                ) {
                    Icon(
                        imageVector = if (task.completed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (task.completed) "Mark incomplete" else "Mark task completed",
                        tint = if (task.completed) EmeraldSuccess else MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${task.category} · Due ${formatShortDate(task.dueDateMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOverdue) RoseAlert else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = when (priority) {
                        PriorityLevel.HIGH -> RoseSoft
                        PriorityLevel.MEDIUM -> AmberSoft
                        PriorityLevel.LOW -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when (priority) {
                        PriorityLevel.HIGH -> RoseAlert
                        PriorityLevel.MEDIUM -> AmberStreak
                        PriorityLevel.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isOverdue) "OVERDUE" else priority.name,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (task.subtasks.isNotEmpty()) {
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    task.subtasks.forEach { sub ->
                        val checked = task.completedSubtasks.contains(sub)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleSubtask(sub) }
                            )
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayHabitCard(
    habit: HabitItem,
    loggedValue: Long,
    status: CheckInStatus,
    onOpenLogger: () -> Unit,
    onQuickComplete: () -> Unit,
    onToggleRestDay: () -> Unit
) {
    val progressRatio = if (habit.targetValue <= 0L) 0f else {
        (loggedValue.toFloat() / habit.targetValue.toFloat()).coerceIn(0f, 1f)
    }
    val isDone = status == CheckInStatus.COMPLETED
    val isRest = status == CheckInStatus.REST_DAY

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
                    Text(
                        text = habit.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (habit.reduceGoal) {
                            "${habit.category} · Max ${habit.targetValue} ${habit.unit}"
                        } else {
                            "${habit.category} · $loggedValue / ${habit.targetValue} ${habit.unit}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                StatBadgeChip(
                    icon = Icons.Default.LocalFireDepartment,
                    label = "${habit.currentStreak}d",
                    containerColor = AmberSoft,
                    contentColor = AmberStreak
                )
            }

            LinearProgressIndicator(
                progress = { if (isDone || isRest) 1f else progressRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50)),
                color = when {
                    isRest -> AmberStreak
                    isDone -> EmeraldSuccess
                    else -> MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = when {
                        isDone -> EmeraldSoft
                        isRest -> AmberSoft
                        status == CheckInStatus.PARTIAL -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = when {
                            isDone -> "COMPLETED"
                            isRest -> "REST DAY"
                            status == CheckInStatus.PARTIAL -> "PARTIAL"
                            else -> "PENDING"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isDone -> EmeraldSuccess
                            isRest -> AmberStreak
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onToggleRestDay,
                    modifier = Modifier.testTag("rest_habit_${habit.id}")
                ) {
                    Icon(
                        Icons.Default.Hotel,
                        contentDescription = "Mark rest day",
                        tint = if (isRest) AmberStreak else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = onOpenLogger,
                    modifier = Modifier.testTag("log_habit_${habit.id}")
                ) {
                    Text("Log ${habit.unit}")
                }

                if (!isDone && !isRest) {
                    FilledTonalButton(
                        onClick = onQuickComplete,
                        modifier = Modifier.testTag("quick_done_habit_${habit.id}")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Quick complete", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutineRunnerCard(
    routine: HabitRoutine,
    habitMap: Map<String, HabitItem>,
    todayCheckIns: Map<String, com.example.domain.model.HabitCheckIn>,
    onCompleteStep: (HabitItem) -> Unit
) {
    val steps = routine.orderedHabitIds.mapNotNull { habitMap[it] }
    val completedSteps = steps.count { h ->
        val st = CheckInStatus.fromRaw(todayCheckIns[h.id]?.status)
        st == CheckInStatus.COMPLETED || st == CheckInStatus.REST_DAY
    }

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
                    Text(routine.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${routine.reminderTime} · $completedSteps/${steps.size} steps completed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatBadgeChip(
                    icon = Icons.Default.PlayArrow,
                    label = "${steps.size} steps",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            steps.forEachIndexed { index, habit ->
                val done = CheckInStatus.fromRaw(todayCheckIns[habit.id]?.status) == CheckInStatus.COMPLETED
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${index + 1}. ${habit.title} (${habit.targetValue} ${habit.unit})",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (done) EmeraldSuccess else MaterialTheme.colorScheme.onSurface
                    )
                    if (!done) {
                        OutlinedButton(onClick = { onCompleteStep(habit) }) {
                            Text("Done")
                        }
                    } else {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Step completed",
                            tint = EmeraldSuccess,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
