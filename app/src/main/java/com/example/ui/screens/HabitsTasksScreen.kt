package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.example.ui.icons.filled.Archive
import com.example.ui.icons.filled.Bedtime
import com.example.ui.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import com.example.ui.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import com.example.ui.icons.filled.NotificationsActive
import com.example.ui.icons.filled.NotificationsNone
import com.example.ui.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import com.example.ui.icons.filled.Repeat
import com.example.ui.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AiUiState
import com.example.core.ReminderKind
import com.example.core.ReminderSchedule
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitItem
import com.example.domain.model.HabitType
import com.example.domain.model.TaskItem
import com.example.domain.model.VisibilityScope
import com.example.engines.AiCoachRecommendationResult
import com.example.engines.Engine2TrackingRepository
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ReminderPickerRow
import com.example.ui.components.SegmentedPillTabs
import com.example.ui.components.StatBadgeChip
import com.example.ui.components.bounceClick
import com.example.ui.components.formatShortDate
import com.example.ui.components.parseSafeColor
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.RedAlert
import com.example.ui.theme.RedSoft
import kotlinx.coroutines.delay
import java.util.Locale

private enum class TaskFilter { PENDING, COMPLETED, MISSED, OVERDUE }
private enum class HabitListFilter { ACTIVE, DONE, MISSED }
private enum class TrackComposerMode { LIST, NEW_TASK, EDIT_TASK, NEW_HABIT, EDIT_HABIT }

@Composable
fun HabitsTasksScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    aiCoachState: AiUiState<AiCoachRecommendationResult>,
    openCoachTabTrigger: Int,
    showAddTaskDialog: Boolean,
    onSetShowAddTaskDialog: (Boolean) -> Unit,
    showAddHabitDialog: Boolean,
    onSetShowAddHabitDialog: (Boolean) -> Unit,
    onHideAppChrome: (Boolean) -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var taskFilter by remember { mutableStateOf(TaskFilter.PENDING) }
    var habitFilter by remember { mutableStateOf(HabitListFilter.ACTIVE) }
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var editingHabit by remember { mutableStateOf<HabitItem?>(null) }

    LaunchedEffect(openCoachTabTrigger) {
        if (openCoachTabTrigger > 0) {
            selectedTab = 2
        }
    }

    val activeHabits = data.habits.filter { !it.archived }
    val composerMode = when {
        showAddTaskDialog -> TrackComposerMode.NEW_TASK
        editingTask != null -> TrackComposerMode.EDIT_TASK
        showAddHabitDialog -> TrackComposerMode.NEW_HABIT
        editingHabit != null -> TrackComposerMode.EDIT_HABIT
        else -> TrackComposerMode.LIST
    }

    LaunchedEffect(composerMode) {
        onHideAppChrome(composerMode != TrackComposerMode.LIST)
    }

    AnimatedContent(
        targetState = composerMode,
        transitionSpec = {
            if (targetState != TrackComposerMode.LIST) {
                (slideInHorizontally { it / 3 } + fadeIn(tween(150))) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut(tween(120)))
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn(tween(150))) togetherWith (slideOutHorizontally { it / 4 } + fadeOut(tween(120)))
            }
        },
        label = "trackComposerAnim"
    ) { mode ->
        when (mode) {
            TrackComposerMode.NEW_TASK -> CreateTaskScreen(
                onBack = { onSetShowAddTaskDialog(false) },
                onCreate = { title, notes, category, priority, daysFromNow, subtasks, startMin, endMin, remOn, remH, remM ->
                    val dueMillis = System.currentTimeMillis() + daysFromNow * 86_400_000L
                    viewModel.createTask(
                        title = title,
                        notes = notes,
                        category = category,
                        priority = priority,
                        dueDateMillis = dueMillis,
                        subtasks = subtasks,
                        startMinuteOfDay = startMin,
                        endMinuteOfDay = endMin,
                        reminderEnabled = remOn,
                        reminderHour = remH,
                        reminderMinute = remM
                    )
                    selectedTab = 1
                    onSetShowAddTaskDialog(false)
                }
            )

            TrackComposerMode.EDIT_TASK -> {
                val targetTask = editingTask
                if (targetTask != null) {
                    CreateTaskScreen(
                        initialTask = targetTask,
                        initialReminder = data.reminderByItemId[targetTask.id],
                        onBack = { editingTask = null },
                        onCreate = { title, notes, category, priority, daysFromNow, subtasks, startMin, endMin, remOn, remH, remM ->
                            val dueMillis = System.currentTimeMillis() + daysFromNow * 86_400_000L
                            viewModel.updateTask(
                                taskId = targetTask.id,
                                title = title,
                                notes = notes,
                                category = category,
                                priority = priority,
                                dueDateMillis = dueMillis,
                                subtasks = subtasks,
                                startMinuteOfDay = startMin,
                                endMinuteOfDay = endMin,
                                reminderEnabled = remOn,
                                reminderHour = remH,
                                reminderMinute = remM
                            )
                            selectedTab = 1
                            editingTask = null
                        }
                    )
                }
            }

            TrackComposerMode.NEW_HABIT -> CreateHabitScreen(
                existingHabits = activeHabits,
                onBack = { onSetShowAddHabitDialog(false) },
                onCreate = { title, desc, cat, sched, days, weeklyCount, target, minVal, unit, reduce, diff, prio, vis, startMin, endMin, stackId, remOn, remH, remM, hType, anytime, cHex, promptQ, remDays ->
                    viewModel.createHabit(
                        title, desc, cat, sched, days, weeklyCount, target, minVal, unit, reduce, diff, prio, vis,
                        startMin, endMin, stackId,
                        reminderEnabled = remOn, reminderHour = remH, reminderMinute = remM,
                        habitType = hType, anytimeToday = anytime, colorHex = cHex, promptQuestion = promptQ,
                        reminderDays = remDays
                    )
                    selectedTab = 0
                    onSetShowAddHabitDialog(false)
                }
            )

            TrackComposerMode.EDIT_HABIT -> {
                val targetHabit = editingHabit
                if (targetHabit != null) {
                    CreateHabitScreen(
                        existingHabits = activeHabits,
                        initialHabit = targetHabit,
                        initialReminder = data.reminderByItemId[targetHabit.id],
                        onBack = { editingHabit = null },
                        onCreate = { title, desc, cat, sched, days, weeklyCount, target, minVal, unit, reduce, diff, prio, _, startMin, endMin, _, remOn, remH, remM, hType, anytime, cHex, promptQ, remDays ->
                            viewModel.updateHabit(
                                habitId = targetHabit.id,
                                title = title,
                                description = desc,
                                category = cat,
                                scheduleType = sched,
                                scheduledDays = days,
                                weeklyTargetCount = weeklyCount,
                                targetValue = target,
                                minCompletionValue = minVal,
                                unit = unit,
                                reduceGoal = reduce,
                                difficulty = diff,
                                priority = prio,
                                startMinuteOfDay = startMin,
                                endMinuteOfDay = endMin,
                                habitType = hType,
                                anytimeToday = anytime,
                                colorHex = cHex,
                                promptQuestion = promptQ,
                                reminderEnabled = remOn,
                                reminderHour = remH,
                                reminderMinute = remM,
                                reminderDays = remDays
                            )
                            selectedTab = 0
                            editingHabit = null
                        }
                    )
                }
            }

            TrackComposerMode.LIST -> {
                var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(15_000L)
                        nowMillis = System.currentTimeMillis()
                    }
                }
                fun isTaskExpiredOrMissed(task: TaskItem): Boolean {
                    if (task.completed) return false
                    if (task.missed) return true
                    val taskKey = Engine2TrackingRepository.dateKeyForMillis(task.dueDateMillis)
                    if (taskKey == data.todayDateKey) {
                        val (s, e) = Engine2TrackingRepository.taskWindowBoundsMillis(task)
                        return Engine2TrackingRepository.windowPhaseAt(s, e, nowMillis) ==
                            Engine2TrackingRepository.Companion.HabitWindowPhase.EXPIRED
                    }
                    return false
                }
                val filteredTasks = remember(data.tasks, taskFilter, nowMillis, data.todayDateKey) {
                    when (taskFilter) {
                        TaskFilter.PENDING -> data.tasks.filter { !it.completed && !isTaskExpiredOrMissed(it) }
                        TaskFilter.COMPLETED -> data.tasks.filter { it.completed }
                        TaskFilter.MISSED -> data.tasks.filter { isTaskExpiredOrMissed(it) }
                        TaskFilter.OVERDUE -> data.tasks.filter {
                            !it.completed && !it.missed &&
                                Engine2TrackingRepository.dateKeyForMillis(it.dueDateMillis) < data.todayDateKey
                        }
                    }
                }
                val checkInsByHabit = remember(data.checkIns) { data.checkIns.groupBy { it.habitId } }

                val doneHabitsToday = remember(activeHabits, data.todayCheckInMap) {
                    activeHabits.filter { h ->
                        val st = CheckInStatus.fromRaw(data.todayCheckInMap[h.id]?.status)
                        st == CheckInStatus.COMPLETED || st == CheckInStatus.REST_DAY
                    }
                }
                val missedHabitsToday = remember(activeHabits, data.todayCheckInMap, data.todayDateKey, nowMillis) {
                    activeHabits.filter { h ->
                        val st = CheckInStatus.fromRaw(data.todayCheckInMap[h.id]?.status)
                        if (st == CheckInStatus.MISSED) {
                            true
                        } else if (!h.anytimeToday && st != CheckInStatus.COMPLETED && st != CheckInStatus.REST_DAY &&
                            Engine2TrackingRepository.isHabitScheduledForDate(h, data.todayDateKey)
                        ) {
                            val (startMs, endMs) = Engine2TrackingRepository.windowBoundsMillisForDate(h, data.todayDateKey)
                            Engine2TrackingRepository.windowPhaseAt(startMs, endMs, nowMillis) ==
                                Engine2TrackingRepository.Companion.HabitWindowPhase.EXPIRED
                        } else {
                            false
                        }
                    }
                }
                var loggingHabit by remember { mutableStateOf<HabitItem?>(null) }
                val doneIds = remember(doneHabitsToday) { doneHabitsToday.map { it.id }.toSet() }
                val missedIds = remember(missedHabitsToday) { missedHabitsToday.map { it.id }.toSet() }
                val activeOpenHabits = remember(activeHabits, doneIds, missedIds) {
                    activeHabits.filter { it.id !in doneIds && it.id !in missedIds }
                }
                val displayedHabits = when (habitFilter) {
                    HabitListFilter.ACTIVE -> activeOpenHabits
                    HabitListFilter.DONE -> doneHabitsToday
                    HabitListFilter.MISSED -> missedHabitsToday
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        SegmentedPillTabs(
                            tabs = listOf("Habits", "Tasks", "Coach"),
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it }
                        )

                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                            label = "trackListTabAnim"
                        ) { tab ->
                            when (tab) {
                                0 -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        item(key = "habit_filters") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                FilterChip(
                                                    selected = habitFilter == HabitListFilter.ACTIVE,
                                                    onClick = { habitFilter = HabitListFilter.ACTIVE },
                                                    shape = ControlShape,
                                                    label = {
                                                        Text(
                                                            "Active (${activeOpenHabits.size})",
                                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                            maxLines = 1
                                                        )
                                                    }
                                                )
                                                FilterChip(
                                                    selected = habitFilter == HabitListFilter.DONE,
                                                    onClick = { habitFilter = HabitListFilter.DONE },
                                                    shape = ControlShape,
                                                    label = {
                                                        Text(
                                                            "Done (${doneHabitsToday.size})",
                                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                            maxLines = 1
                                                        )
                                                    }
                                                )
                                                FilterChip(
                                                    selected = habitFilter == HabitListFilter.MISSED,
                                                    onClick = { habitFilter = HabitListFilter.MISSED },
                                                    shape = ControlShape,
                                                    label = {
                                                        Text(
                                                            "Missed (${missedHabitsToday.size})",
                                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                            maxLines = 1
                                                        )
                                                    }
                                                )
                                            }
                                        }

                                        if (activeHabits.isEmpty()) {
                                            item(key = "empty_habits_track") {
                                                EmptyStateCard(
                                                    icon = Icons.Default.Repeat,
                                                    title = "No habits yet",
                                                    actionLabel = "Open Coach",
                                                    onAction = { selectedTab = 2 }
                                                )
                                            }
                                        } else if (displayedHabits.isEmpty()) {
                                            item(key = "empty_filtered_habits_track") {
                                                EmptyStateCard(
                                                    icon = when (habitFilter) {
                                                        HabitListFilter.DONE -> Icons.Default.CheckCircle
                                                        HabitListFilter.MISSED -> Icons.Default.Close
                                                        HabitListFilter.ACTIVE -> Icons.Default.Repeat
                                                    },
                                                    title = when (habitFilter) {
                                                        HabitListFilter.DONE -> "None done today"
                                                        HabitListFilter.MISSED -> "No missed habits"
                                                        HabitListFilter.ACTIVE -> "All habits completed"
                                                    }
                                                )
                                            }
                                        } else {
                                            items(displayedHabits, key = { it.id }) { habit ->
                                                val todayCheckIn = data.todayCheckInMap[habit.id]
                                                HabitDetailCard(
                                                    habit = habit,
                                                    todayCheckIn = todayCheckIn,
                                                    todayStatus = when {
                                                        habit.id in doneIds -> {
                                                            val raw = CheckInStatus.fromRaw(todayCheckIn?.status)
                                                            if (raw == CheckInStatus.REST_DAY) CheckInStatus.REST_DAY else CheckInStatus.COMPLETED
                                                        }
                                                        habit.id in missedIds -> CheckInStatus.MISSED
                                                        else -> CheckInStatus.fromRaw(todayCheckIn?.status)
                                                            .takeIf { it == CheckInStatus.PARTIAL }
                                                    },
                                                    isScheduledToday = Engine2TrackingRepository.isHabitScheduledForDate(habit, data.todayDateKey),
                                                    checkIns = checkInsByHabit[habit.id].orEmpty(),
                                                    reminder = data.reminderByItemId[habit.id],
                                                    onQuickCompleteYesNo = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        viewModel.logHabitCheckIn(habit, habit.targetValue, confirmAtMostDone = true)
                                                    },
                                                    onIncrementMeasurable = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        val nextVal = ((todayCheckIn?.loggedValue ?: 0L) + 1L).coerceAtMost(100000L)
                                                        viewModel.logHabitCheckIn(habit, nextVal)
                                                    },
                                                    onOpenLogDialog = { loggingHabit = habit },
                                                    onConfirmAtMostDone = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        viewModel.logHabitCheckIn(
                                                            habit,
                                                            todayCheckIn?.loggedValue ?: 0L,
                                                            confirmAtMostDone = true
                                                        )
                                                    },
                                                    onMarkRestDay = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        viewModel.logHabitCheckIn(habit, todayCheckIn?.loggedValue ?: 0L, markRestDay = true)
                                                    },
                                                    onSaveReminder = { enabled, h, m, days ->
                                                        viewModel.saveItemReminder(
                                                            itemId = habit.id,
                                                            kind = ReminderKind.HABIT,
                                                            title = habit.title,
                                                            subtitle = "Goal: ${habit.targetValue} ${habit.unit}",
                                                            hour = h,
                                                            minute = m,
                                                            enabled = enabled,
                                                            daysOfWeek = days
                                                        )
                                                    },
                                                    onEdit = { editingHabit = habit },
                                                    onTogglePause = { viewModel.toggleHabitPaused(habit) },
                                                    onArchive = { viewModel.archiveHabit(habit) },
                                                    onDelete = { viewModel.deleteHabit(habit.id) },
                                                    modifier = Modifier.animateItem()
                                                )
                                            }
                                        }
                                    }
                                    val activeLogTarget = loggingHabit
                                    if (activeLogTarget != null) {
                                        HabitLogValueDialog(
                                            habit = activeLogTarget,
                                            currentValue = data.todayCheckInMap[activeLogTarget.id]?.loggedValue ?: 0L,
                                            onDismiss = { loggingHabit = null },
                                            onConfirmValue = { newVal ->
                                                viewModel.logHabitCheckIn(activeLogTarget, newVal)
                                                loggingHabit = null
                                            }
                                        )
                                    }
                                }

                                1 -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        item(key = "task_filters") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                TaskFilter.entries.forEach { f ->
                                                    FilterChip(
                                                        selected = taskFilter == f,
                                                        onClick = { taskFilter = f },
                                                        shape = ControlShape,
                                                        label = {
                                                            Text(
                                                                f.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() },
                                                                maxLines = 1
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        if (filteredTasks.isEmpty()) {
                                            item(key = "empty_tasks_track") {
                                                EmptyStateCard(
                                                    icon = Icons.Default.TaskAlt,
                                                    title = "No ${taskFilter.name.lowercase(Locale.US)} tasks",
                                                    actionLabel = "New Task",
                                                    onAction = { onSetShowAddTaskDialog(true) }
                                                )
                                            }
                                        } else {
                                            items(filteredTasks, key = { it.id }) { task ->
                                                ManageTaskCard(
                                                    task = task,
                                                    reminder = data.reminderByItemId[task.id],
                                                    onToggleComplete = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        viewModel.toggleTaskCompleted(task, !task.completed)
                                                    },
                                                    onToggleSubtask = { sub -> viewModel.toggleSubtask(task, sub) },
                                                    onEdit = { editingTask = task },
                                                    onRescheduleTomorrow = {
                                                        viewModel.rescheduleTask(task.id, System.currentTimeMillis() + 86_400_000L)
                                                    },
                                                    onSaveReminder = { enabled, h, m ->
                                                        viewModel.saveItemReminder(
                                                            itemId = task.id,
                                                            kind = ReminderKind.TASK,
                                                            title = task.title,
                                                            subtitle = "${task.category} deadline",
                                                            hour = h,
                                                            minute = m,
                                                            enabled = enabled,
                                                            triggerAtMillis = task.dueDateMillis
                                                        )
                                                    },
                                                    onDelete = { viewModel.deleteTask(task.id) },
                                                    modifier = Modifier.animateItem()
                                                )
                                            }
                                        }
                                    }
                                }

                                else -> HabitCoachTabContent(
                                    data = data,
                                    viewModel = viewModel,
                                    aiCoachState = aiCoachState
                                )
                            }
                        }
                    }

                    if (selectedTab != 2) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                if (selectedTab == 0) onSetShowAddHabitDialog(true) else onSetShowAddTaskDialog(true)
                            },
                            shape = ControlShape,
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text(if (selectedTab == 0) "New Habit" else "New Task", fontWeight = FontWeight.Bold) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            elevation = FloatingActionButtonDefaults.elevation(
                                defaultElevation = 4.dp,
                                pressedElevation = 6.dp
                            ),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp)
                                .shadow(4.dp, ControlShape)
                                .testTag(if (selectedTab == 0) "create_habit_button" else "add_task_icon_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitDetailCard(
    habit: HabitItem,
    todayCheckIn: HabitCheckIn?,
    todayStatus: CheckInStatus?,
    isScheduledToday: Boolean,
    checkIns: List<HabitCheckIn>,
    reminder: ReminderSchedule?,
    onQuickCompleteYesNo: () -> Unit,
    onIncrementMeasurable: () -> Unit,
    onOpenLogDialog: () -> Unit,
    onConfirmAtMostDone: () -> Unit,
    onMarkRestDay: () -> Unit,
    onSaveReminder: (enabled: Boolean, hour: Int, minute: Int, daysOfWeek: List<Int>) -> Unit,
    onEdit: () -> Unit,
    onTogglePause: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val byDate = remember(checkIns) { checkIns.associateBy { it.dateKey } }
    val habitType = remember(habit.habitType, habit.targetValue) {
        Engine2TrackingRepository.effectiveHabitType(habit)
    }
    val currentLogged = todayCheckIn?.loggedValue ?: 0L
    val targetVal = habit.targetValue.coerceAtLeast(1L)

    var showReminderEditor by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var confirmDeleteHabit by remember { mutableStateOf(false) }
    var remEnabled by remember(reminder?.enabled) { mutableStateOf(reminder?.enabled ?: false) }
    var remHour by remember(reminder?.hour) { mutableStateOf(reminder?.hour ?: 8) }
    var remMinute by remember(reminder?.minute) { mutableStateOf(reminder?.minute ?: 0) }
    var remDays by remember(reminder?.daysOfWeek) { mutableStateOf(reminder?.daysOfWeek ?: ReminderSchedule.ALL_DAYS) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(tween(180)),
        color = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = habit.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (habit.visibility == VisibilityScope.PRIVATE.name) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = "Private habit",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    val remText = if (reminder?.enabled == true) " · ${reminder.formattedTime()}" else ""
                    Text(
                        "${Engine2TrackingRepository.formatWindowLabel(habit)} · ${habit.targetValue} ${habit.unit}$remText",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (habit.paused) {
                            StatBadgeChip(
                                icon = Icons.Default.Pause,
                                label = "Paused",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when (todayStatus) {
                            CheckInStatus.COMPLETED -> StatBadgeChip(
                                icon = Icons.Default.CheckCircle,
                                label = "Done",
                                containerColor = BrandGreenSoft,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                            CheckInStatus.REST_DAY -> StatBadgeChip(
                                icon = Icons.Default.Bedtime,
                                label = "Rest Day",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.secondary
                            )
                            CheckInStatus.MISSED -> StatBadgeChip(
                                icon = Icons.Default.Close,
                                label = "Missed",
                                containerColor = RedSoft,
                                contentColor = RedAlert
                            )
                            else -> Unit
                        }
                        if (habit.currentStreak > 0L) {
                            StatBadgeChip(
                                icon = Icons.Default.LocalFireDepartment,
                                label = "${habit.currentStreak}d",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showReminderEditor = !showReminderEditor }) {
                        Icon(
                            imageVector = if (reminder?.enabled == true) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                            contentDescription = "Reminder",
                            tint = if (reminder?.enabled == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_habit_${habit.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit habit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("habit_more_${habit.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More habit options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            if (!habit.paused && todayStatus != CheckInStatus.COMPLETED && todayStatus != CheckInStatus.REST_DAY) {
                                DropdownMenuItem(
                                    text = { Text("Take Rest Day") },
                                    leadingIcon = { Icon(Icons.Default.Bedtime, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onMarkRestDay()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (habit.paused) "Resume Habit" else "Pause Habit") },
                                leadingIcon = {
                                    Icon(
                                        if (habit.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onTogglePause()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Archive Habit") },
                                leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onArchive()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Habit", color = RedAlert) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = RedAlert) },
                                onClick = {
                                    showOverflowMenu = false
                                    confirmDeleteHabit = true
                                }
                            )
                        }
                    }
                }
            }

            if (!habit.paused && isScheduledToday && todayStatus != CheckInStatus.REST_DAY && todayStatus != CheckInStatus.MISSED) {
                if (habitType == HabitType.MEASURABLE) {
                    val progressRatio = (currentLogged.toFloat() / targetVal.toFloat()).coerceIn(0f, 1f)
                    val maxTag = if (habit.reduceGoal) " max" else ""
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$currentLogged / ${habit.targetValue}$maxTag ${habit.unit}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = onIncrementMeasurable,
                                    shape = ControlShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .testTag("track_plus_one_habit_${habit.id}")
                                ) {
                                    Text("+1", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onOpenLogDialog,
                                    shape = ControlShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .testTag("track_log_value_habit_${habit.id}")
                                ) {
                                    Text("Log", fontWeight = FontWeight.SemiBold)
                                }
                                if (habit.reduceGoal && currentLogged <= habit.targetValue && todayStatus != CheckInStatus.COMPLETED) {
                                    Button(
                                        onClick = onConfirmAtMostDone,
                                        shape = ControlShape,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .testTag("track_confirm_atmost_${habit.id}")
                                    ) {
                                        Text("Done", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progressRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )
                    }
                } else if (todayStatus != CheckInStatus.COMPLETED) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onQuickCompleteYesNo,
                            shape = ControlShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("track_complete_habit_${habit.id}")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mark Done", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onMarkRestDay,
                            shape = ControlShape,
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("track_rest_habit_${habit.id}")
                        ) {
                            Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rest", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "14D",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (offset in 13 downTo 0) {
                        val dk = Engine2TrackingRepository.dateKeyDaysAgo(offset)
                        val st = CheckInStatus.fromRaw(byDate[dk]?.status)
                        val boxColor = when (st) {
                            CheckInStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                            CheckInStatus.REST_DAY -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                            CheckInStatus.MISSED -> RedAlert.copy(alpha = 0.55f)
                            CheckInStatus.PARTIAL -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val isToday = offset == 0
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(boxColor)
                                .then(
                                    if (isToday) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
                                    else Modifier
                                )
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showReminderEditor,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                ReminderPickerRow(
                    enabled = remEnabled,
                    hour = remHour,
                    minute = remMinute,
                    onToggleEnabled = { next ->
                        remEnabled = next
                        onSaveReminder(next, remHour, remMinute, remDays)
                    },
                    onTimeChange = { h, m ->
                        remHour = h
                        remMinute = m
                        remEnabled = true
                        onSaveReminder(true, h, m, remDays)
                    },
                    label = "Reminder",
                    showDaySelector = true,
                    daysOfWeek = remDays,
                    onDaysChange = { days ->
                        remDays = days
                        if (remEnabled) onSaveReminder(true, remHour, remMinute, days)
                    }
                )
            }
        }
    }

    if (confirmDeleteHabit) {
        AlertDialog(
            onDismissRequest = { confirmDeleteHabit = false },
            shape = CardShape,
            title = { Text("Delete Habit?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Delete \"${habit.title}\"? Archive it to keep past history.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteHabit = false
                        onDelete()
                    },
                    shape = ControlShape,
                    colors = ButtonDefaults.buttonColors(containerColor = RedAlert, contentColor = Color.White)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteHabit = false }, shape = ControlShape) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ManageTaskCard(
    task: TaskItem,
    reminder: ReminderSchedule?,
    onToggleComplete: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onEdit: () -> Unit,
    onRescheduleTomorrow: () -> Unit,
    onSaveReminder: (enabled: Boolean, hour: Int, minute: Int) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showReminderEditor by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var confirmDeleteTask by remember { mutableStateOf(false) }
    var remEnabled by remember(reminder?.enabled) { mutableStateOf(reminder?.enabled ?: false) }
    var remHour by remember(reminder?.hour) { mutableStateOf(reminder?.hour ?: 9) }
    var remMinute by remember(reminder?.minute) { mutableStateOf(reminder?.minute ?: 0) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(tween(180)),
        color = MaterialTheme.colorScheme.surface,
        shape = CardShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (task.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    shadowElevation = 4.dp,
                    border = BorderStroke(
                        width = 1.5.dp,
                        color = if (task.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .size(24.dp)
                        .bounceClick(pressedScale = 0.97f) { onToggleComplete() }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        if (task.completed) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Completed",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                    )
                    val remText = if (reminder?.enabled == true) " · ${reminder.formattedTime()}" else ""
                    Text(
                        "${Engine2TrackingRepository.formatTaskWindowLabel(task)} · ${formatShortDate(task.dueDateMillis)}$remText",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (task.missed && !task.completed) {
                        Box(modifier = Modifier.padding(top = 4.dp)) {
                            StatBadgeChip(
                                icon = Icons.Default.Close,
                                label = "Missed",
                                containerColor = RedSoft,
                                contentColor = RedAlert
                            )
                        }
                    }
                }
                if (!task.completed) {
                    IconButton(onClick = { showReminderEditor = !showReminderEditor }) {
                        Icon(
                            if (reminder?.enabled == true) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                            contentDescription = "Task reminder",
                            tint = if (reminder?.enabled == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("task_more_${task.id}")
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Task options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        if (!task.completed) {
                            DropdownMenuItem(
                                text = { Text("Edit Task") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onEdit()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Move to Tomorrow") },
                                leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onRescheduleTomorrow()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete Task", color = RedAlert) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = RedAlert) },
                            onClick = {
                                showOverflowMenu = false
                                confirmDeleteTask = true
                            }
                        )
                    }
                }
            }
            if (task.notes.isNotBlank()) {
                Text(task.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            task.subtasks.forEach { sub ->
                val checked = task.completedSubtasks.contains(sub)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ControlShape)
                        .bounceClick(pressedScale = 0.97f) { onToggleSubtask(sub) }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shadowElevation = 4.dp,
                        border = BorderStroke(
                            1.5.dp,
                            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.size(18.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            if (checked) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                    Text(
                        sub,
                        style = MaterialTheme.typography.bodySmall,
                        textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                    )
                }
            }
            AnimatedVisibility(visible = showReminderEditor && !task.completed) {
                ReminderPickerRow(
                    enabled = remEnabled,
                    hour = remHour,
                    minute = remMinute,
                    onToggleEnabled = { next ->
                        remEnabled = next
                        onSaveReminder(next, remHour, remMinute)
                    },
                    onTimeChange = { h, m ->
                        remHour = h
                        remMinute = m
                        remEnabled = true
                        onSaveReminder(true, h, m)
                    },
                    label = "Reminder",
                    showDaySelector = false
                )
            }
        }
    }

    if (confirmDeleteTask) {
        AlertDialog(
            onDismissRequest = { confirmDeleteTask = false },
            shape = CardShape,
            title = { Text("Delete Task?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${task.title}\" permanently?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteTask = false
                        onDelete()
                    },
                    shape = ControlShape,
                    colors = ButtonDefaults.buttonColors(containerColor = RedAlert, contentColor = Color.White)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTask = false }, shape = ControlShape) {
                    Text("Cancel")
                }
            }
        )
    }
}
