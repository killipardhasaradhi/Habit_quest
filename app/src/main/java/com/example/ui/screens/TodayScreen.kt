package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import com.example.ui.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import com.example.ui.icons.filled.Repeat
import com.example.ui.icons.filled.Schedule
import com.example.ui.icons.filled.TaskAlt
import com.example.ui.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ReminderSchedule
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitItem
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.PriorityLevel
import com.example.domain.model.TaskItem
import com.example.engines.Engine2TrackingRepository
import com.example.engines.Engine2TrackingRepository.Companion.HabitWindowPhase
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.OnboardingHabitTemplate
import com.example.ui.OnboardingTimeWindow
import com.example.ui.components.HeroProgressBanner
import com.example.ui.components.PermissionPromptBanner
import com.example.ui.components.WeekStripCalendar
import com.example.ui.components.bounceClick
import com.example.ui.components.parseSafeColor
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import com.example.ui.theme.RedAlert
import com.example.ui.theme.RedSoft
import kotlinx.coroutines.delay
import java.util.Locale

private data class ScheduledHabitWindow(
    val habit: HabitItem,
    val startMillis: Long,
    val endMillis: Long,
    val phase: HabitWindowPhase
)

private data class ScheduledTaskWindow(
    val task: TaskItem,
    val startMillis: Long,
    val endMillis: Long,
    val phase: HabitWindowPhase
)

@Composable
fun TodayScreen(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onNavigateToTrack: () -> Unit,
    onOpenAiCoach: () -> Unit,
    onQuickAddTask: () -> Unit,
    onQuickAddHabit: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()
    var selectedDateKey by remember { mutableStateOf(data.todayDateKey) }
    var lastKnownTodayKey by remember { mutableStateOf(data.todayDateKey) }
    LaunchedEffect(data.todayDateKey) {
        if (selectedDateKey == lastKnownTodayKey) {
            selectedDateKey = data.todayDateKey
        }
        lastKnownTodayKey = data.todayDateKey
    }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val profile = data.profile
    val currentLevel = profile?.level ?: 1L
    val currentXp = profile?.xp ?: 0L
    val levelFloor = PlatformCatalogs.xpThresholdForLevel(currentLevel)
    val nextLevelXp = PlatformCatalogs.xpThresholdForLevel(currentLevel + 1L)

    val selectedDateTasks = remember(data.tasks, selectedDateKey) {
        data.tasks.filter { Engine2TrackingRepository.isTaskScheduledForDate(it, selectedDateKey) }
    }
    val scheduledHabits = remember(data.activeHabits, selectedDateKey) {
        data.activeHabits.filter { Engine2TrackingRepository.isHabitScheduledForDate(it, selectedDateKey) }
    }
    val selectedCheckInMap = remember(data.checkIns, selectedDateKey) {
        data.checkIns.filter { it.dateKey == selectedDateKey }.associateBy { it.habitId }
    }
    val isViewingToday = selectedDateKey == data.todayDateKey

    val unresolvedWindows = remember(scheduledHabits, selectedCheckInMap, nowMillis, isViewingToday, data.todayDateKey) {
        if (!isViewingToday) {
            emptyList()
        } else {
            scheduledHabits
                .filter { habit ->
                    val status = CheckInStatus.fromRaw(selectedCheckInMap[habit.id]?.status)
                    !habit.anytimeToday &&
                        status != CheckInStatus.COMPLETED &&
                        status != CheckInStatus.REST_DAY &&
                        status != CheckInStatus.MISSED
                }
                .map { habit ->
                    val (startMs, endMs) = Engine2TrackingRepository.windowBoundsMillisForDate(habit, data.todayDateKey)
                    val phase = Engine2TrackingRepository.windowPhaseAt(startMs, endMs, nowMillis)
                    ScheduledHabitWindow(habit, startMs, endMs, phase)
                }
        }
    }

    val anytimeOpenHabits = remember(scheduledHabits, selectedCheckInMap, isViewingToday) {
        if (!isViewingToday) {
            emptyList()
        } else {
            scheduledHabits.filter { habit ->
                val status = CheckInStatus.fromRaw(selectedCheckInMap[habit.id]?.status)
                habit.anytimeToday &&
                    status != CheckInStatus.COMPLETED &&
                    status != CheckInStatus.REST_DAY &&
                    status != CheckInStatus.MISSED
            }
        }
    }

    val inProgressHabits = remember(unresolvedWindows) {
        unresolvedWindows
            .filter { it.phase == HabitWindowPhase.IN_PROGRESS }
            .sortedWith(compareBy<ScheduledHabitWindow> { it.startMillis }.thenBy { it.endMillis }.thenBy { it.habit.title })
    }
    val awaitingHabits = remember(unresolvedWindows) {
        unresolvedWindows
            .filter { it.phase == HabitWindowPhase.AWAITING_CONFIRMATION }
            .sortedWith(compareBy<ScheduledHabitWindow> { it.endMillis }.thenBy { it.habit.title })
    }
    val upcomingHabits = remember(unresolvedWindows) {
        unresolvedWindows
            .filter { it.phase == HabitWindowPhase.UPCOMING }
            .sortedWith(compareBy<ScheduledHabitWindow> { it.startMillis }.thenBy { it.endMillis }.thenBy { it.habit.title })
    }

    val unresolvedTaskWindows = remember(selectedDateTasks, nowMillis, isViewingToday) {
        if (!isViewingToday) {
            emptyList()
        } else {
            selectedDateTasks
                .filter { !it.completed && !it.missed }
                .map { task ->
                    val (startMs, endMs) = Engine2TrackingRepository.taskWindowBoundsMillis(task)
                    val phase = Engine2TrackingRepository.windowPhaseAt(startMs, endMs, nowMillis)
                    ScheduledTaskWindow(task, startMs, endMs, phase)
                }
        }
    }

    val inProgressTasks = remember(unresolvedTaskWindows) {
        unresolvedTaskWindows
            .filter { it.phase == HabitWindowPhase.IN_PROGRESS }
            .sortedWith(compareBy<ScheduledTaskWindow> { it.startMillis }.thenBy { it.endMillis }.thenBy { it.task.title })
    }
    val awaitingTasks = remember(unresolvedTaskWindows) {
        unresolvedTaskWindows
            .filter { it.phase == HabitWindowPhase.AWAITING_CONFIRMATION }
            .sortedWith(compareBy<ScheduledTaskWindow> { it.endMillis }.thenBy { it.task.title })
    }
    val upcomingTasks = remember(unresolvedTaskWindows) {
        unresolvedTaskWindows
            .filter { it.phase == HabitWindowPhase.UPCOMING }
            .sortedWith(compareBy<ScheduledTaskWindow> { it.startMillis }.thenBy { it.endMillis }.thenBy { it.task.title })
    }
    val futureOpenTaskCount = remember(data.tasks, data.todayDateKey) {
        data.tasks.count {
            !it.completed && !it.missed &&
                Engine2TrackingRepository.dateKeyForMillis(it.dueDateMillis) > data.todayDateKey
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasNotificationPermission) {
            item(key = "perm_banner") {
                PermissionPromptBanner(
                    onGrantPermission = onRequestPermission,
                    onOpenSettings = onOpenSystemSettings
                )
            }
        }

        item(key = "hero_banner") {
            HeroProgressBanner(
                displayName = profile?.displayName ?: "Student",
                photoBase64 = profile?.avatarPhotoBase64.orEmpty(),
                avatarColorHex = profile?.avatarColorHex ?: "#22C55E",
                level = currentLevel,
                xp = currentXp,
                nextLevelXp = nextLevelXp,
                currentLevelXpFloor = levelFloor,
                coins = profile?.coins ?: 0L,
                todayEarnedXp = data.todayEarnedXp,
                dailyXpCap = PlatformCatalogs.DAILY_XP_CAP,
                todayHabitPercent = data.todayHabitCompletionPercent,
                completedToday = data.todayCompletedHabitCount,
                totalToday = data.todayScheduledHabits.size
            )
        }

        item(key = "week_strip") {
            WeekStripCalendar(
                checkIns = data.checkIns,
                selectedDateKey = selectedDateKey,
                todayKey = data.todayDateKey,
                onSelectDateKey = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedDateKey = it
                }
            )
        }

        item(key = "header_habits") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isViewingToday) "Habits" else "Habits · $selectedDateKey",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isViewingToday) {
                        TextButton(
                            onClick = { selectedDateKey = data.todayDateKey },
                            shape = ControlShape,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Today", maxLines = 1, softWrap = false)
                        }
                    }
                    val addHabitInteraction = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = onQuickAddHabit,
                        interactionSource = addHabitInteraction,
                        shape = ControlShape,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .pressScale(addHabitInteraction)
                            .testTag("today_add_habit_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Habit", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (!isViewingToday) {
            item(key = "history_habits_card") {
                DateHistorySummaryCard(
                    scheduledHabits = scheduledHabits,
                    checkInMap = selectedCheckInMap,
                    onBackToToday = { selectedDateKey = data.todayDateKey }
                )
            }
        } else {
            if (inProgressHabits.isNotEmpty()) {
                items(
                    count = inProgressHabits.size,
                    key = { idx -> "habit_window_${inProgressHabits[idx].habit.id}" }
                ) { idx ->
                    val w = inProgressHabits[idx]
                    ActiveHabitSpotlightCard(
                        window = w,
                        nowMillis = nowMillis,
                        reminder = data.reminderByItemId[w.habit.id]
                    )
                }
            }

            if (awaitingHabits.isNotEmpty()) {
                items(
                    count = awaitingHabits.size,
                    key = { idx -> "habit_window_${awaitingHabits[idx].habit.id}" }
                ) { idx ->
                    val w = awaitingHabits[idx]
                    val currentLogged = selectedCheckInMap[w.habit.id]?.loggedValue ?: 0L
                    ConfirmHabitWindowCard(
                        window = w,
                        nowMillis = nowMillis,
                        onConfirmTick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val targetVal = if (w.habit.reduceGoal) currentLogged else w.habit.targetValue
                            viewModel.logHabitCheckIn(
                                w.habit,
                                loggedValue = targetVal,
                                confirmAtMostDone = true
                            )
                        },
                        onConfirmWrong = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.markHabitMissed(w.habit)
                        }
                    )
                }
            }

            if (upcomingHabits.isNotEmpty()) {
                items(
                    count = upcomingHabits.size,
                    key = { idx -> "habit_window_${upcomingHabits[idx].habit.id}" }
                ) { idx ->
                    val w = upcomingHabits[idx]
                    ActiveHabitSpotlightCard(
                        window = w,
                        nowMillis = nowMillis,
                        reminder = data.reminderByItemId[w.habit.id]
                    )
                }
            }

            if (anytimeOpenHabits.isNotEmpty()) {
                items(
                    count = anytimeOpenHabits.size,
                    key = { idx -> "anytime_${anytimeOpenHabits[idx].id}" }
                ) { idx ->
                    val habit = anytimeOpenHabits[idx]
                    val todayCi = selectedCheckInMap[habit.id]
                    TodayAnytimeHabitCard(
                        habit = habit,
                        onQuickComplete = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val targetVal = if (habit.reduceGoal) (todayCi?.loggedValue ?: 0L) else habit.targetValue
                            viewModel.logHabitCheckIn(habit, targetVal, confirmAtMostDone = true)
                        }
                    )
                }
            }

            if (data.activeHabits.isEmpty()) {
                if (!onboardingCompleted) {
                    item(key = "quick_start_onboarding") {
                        QuickStartOnboardingCard(
                            onCompleteOnboarding = { templates, window, enableReminders ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.completeOnboarding(templates, window, enableReminders)
                            },
                            onSkip = { viewModel.skipOnboarding() },
                            onCustomHabit = onQuickAddHabit
                        )
                    }
                } else {
                    item(key = "habits_empty_new_account") {
                        NewAccountHabitsPromptCard(
                            onCreateHabit = onQuickAddHabit,
                            onAskAiCoach = onOpenAiCoach
                        )
                    }
                }
            } else if (scheduledHabits.isEmpty()) {
                item(key = "habits_empty_today") {
                    CompactEmptyBanner(
                        icon = Icons.Default.Repeat,
                        title = "No habits today",
                        countTag = null,
                        actionLabel = "Add Habit",
                        onAction = onQuickAddHabit
                    )
                }
            } else {
                item(key = "habits_summary_link") {
                    TodaySummaryLinkCard(
                        icon = Icons.Default.Repeat,
                        title = "${data.todayCompletedHabitCount}/${scheduledHabits.size} habits done",
                        subtitle = "${data.todayHabitCompletionPercent}%",
                        actionLabel = "View Track",
                        onClick = onNavigateToTrack
                    )
                }
            }
        }

        item(key = "header_tasks") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isViewingToday) "Tasks" else "Tasks · $selectedDateKey",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isViewingToday && futureOpenTaskCount > 0) {
                        Surface(
                            shape = ControlShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = "+$futureOpenTaskCount later",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onNavigateToTrack,
                        shape = ControlShape,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("All", maxLines = 1, softWrap = false)
                    }
                    val addTaskInteraction = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = onQuickAddTask,
                        interactionSource = addTaskInteraction,
                        shape = ControlShape,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .pressScale(addTaskInteraction)
                            .testTag("today_add_task_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Task", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (!isViewingToday) {
            item(key = "history_tasks_card") {
                DateTasksSummaryCard(
                    tasks = selectedDateTasks,
                    onBackToToday = { selectedDateKey = data.todayDateKey }
                )
            }
        } else {
            if (inProgressTasks.isNotEmpty()) {
                items(
                    count = inProgressTasks.size,
                    key = { idx -> "task_window_${inProgressTasks[idx].task.id}" }
                ) { idx ->
                    val w = inProgressTasks[idx]
                    ActiveTaskSpotlightCard(
                        window = w,
                        nowMillis = nowMillis,
                        reminder = data.reminderByItemId[w.task.id],
                        onToggleComplete = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleTaskCompleted(w.task, !w.task.completed)
                        },
                        onToggleSubtask = { sub -> viewModel.toggleSubtask(w.task, sub) }
                    )
                }
            }

            if (awaitingTasks.isNotEmpty()) {
                items(
                    count = awaitingTasks.size,
                    key = { idx -> "task_window_${awaitingTasks[idx].task.id}" }
                ) { idx ->
                    val w = awaitingTasks[idx]
                    ConfirmTaskWindowCard(
                        window = w,
                        nowMillis = nowMillis,
                        onConfirmTick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleTaskCompleted(w.task, true)
                        },
                        onConfirmWrong = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.markTaskMissed(w.task)
                        }
                    )
                }
            }

            if (upcomingTasks.isNotEmpty()) {
                items(
                    count = upcomingTasks.size,
                    key = { idx -> "task_window_${upcomingTasks[idx].task.id}" }
                ) { idx ->
                    val w = upcomingTasks[idx]
                    ActiveTaskSpotlightCard(
                        window = w,
                        nowMillis = nowMillis,
                        reminder = data.reminderByItemId[w.task.id],
                        onToggleComplete = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleTaskCompleted(w.task, !w.task.completed)
                        },
                        onToggleSubtask = { sub -> viewModel.toggleSubtask(w.task, sub) }
                    )
                }
            }

            if (selectedDateTasks.isEmpty()) {
                item(key = "empty_tasks") {
                    CompactEmptyBanner(
                        icon = Icons.Default.TaskAlt,
                        title = "No tasks today",
                        countTag = if (futureOpenTaskCount > 0) "$futureOpenTaskCount upcoming" else null,
                        actionLabel = "Add Task",
                        onAction = onQuickAddTask
                    )
                }
            } else {
                val doneTasksCount = selectedDateTasks.count { it.completed }
                val remainingTasksCount = selectedDateTasks.count { !it.completed && !it.missed }
                item(key = "tasks_summary_link") {
                    TodaySummaryLinkCard(
                        icon = Icons.Default.TaskAlt,
                        title = "$doneTasksCount/${selectedDateTasks.size} tasks done",
                        subtitle = if (remainingTasksCount > 0) "$remainingTasksCount remaining" else "All tasks finished",
                        actionLabel = "View Track",
                        onClick = onNavigateToTrack
                    )
                }
            }
        }
    }
}

@Composable
private fun TodaySummaryLinkCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .bounceClick(pressedScale = 0.98f, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(ControlShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = actionLabel,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveHabitSpotlightCard(
    window: ScheduledHabitWindow,
    nowMillis: Long,
    reminder: ReminderSchedule?
) {
    val habit = window.habit
    val isLive = window.phase == HabitWindowPhase.IN_PROGRESS
    val totalDuration = (window.endMillis - window.startMillis).coerceAtLeast(1L)
    val elapsedMillis = (nowMillis - window.startMillis).coerceIn(0L, totalDuration)
    val rawProgress = (elapsedMillis.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "habitWindowProgressAnim"
    )
    val remainingMillis = (window.endMillis - nowMillis).coerceAtLeast(0L)
    val startsInMillis = (window.startMillis - nowMillis).coerceAtLeast(0L)
    val percentComplete = (rawProgress * 100f).toInt().coerceIn(0, 100)

    val liveGlowColor = MaterialTheme.colorScheme.primary
    val pulseAlpha = if (isLive) {
        val transition = rememberInfiniteTransition(label = "liveHabitPulse")
        transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "liveHabitDotAlpha"
        ).value
    } else 1f

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isLive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_habit_spotlight_${habit.id}")
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (isLive) {
                        Modifier.drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(liveGlowColor.copy(alpha = 0.13f), Color.Transparent),
                                    center = Offset(size.width * 0.12f, size.height * 0.15f),
                                    radius = size.width * 0.58f
                                ),
                                center = Offset(size.width * 0.12f, size.height * 0.15f),
                                radius = size.width * 0.58f
                            )
                        }
                    } else Modifier
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = ControlShape,
                    color = if (isLive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isLive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isLive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isLive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(liveGlowColor.copy(alpha = pulseAlpha))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = if (isLive) "LIVE · ${habit.category.uppercase(Locale.US)}" else "NEXT · ${habit.category.uppercase(Locale.US)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                if (habit.currentStreak > 0L) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Default.LocalFireDepartment,
                            contentDescription = "Streak",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${habit.currentStreak}d",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = habit.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Engine2TrackingRepository.formatWindowLabel(habit),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isLive) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$percentComplete%",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Time left: ${formatDurationLeft(remainingMillis)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Starts in ${formatDurationLeft(startsInMillis)}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (reminder != null && reminder.enabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.Notifications,
                                contentDescription = "Reminder",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = reminder.formattedTime(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayAnytimeHabitCard(
    habit: HabitItem,
    onQuickComplete: () -> Unit
) {
    val habitAccent = remember(habit.colorHex) { parseSafeColor(habit.colorHex) }

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_anytime_habit_${habit.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(habitAccent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(habitAccent)
                            )
                            Text(
                                text = habit.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (habit.currentStreak > 0L) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        Icons.Default.LocalFireDepartment,
                                        contentDescription = "Streak",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "${habit.currentStreak}d",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                        if (habit.promptQuestion.isNotBlank()) {
                            Text(
                                text = habit.promptQuestion,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${Engine2TrackingRepository.formatWindowLabel(habit)} · ${Engine2TrackingRepository.formatScheduleLabel(habit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.width(10.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.5.dp, habitAccent),
                        modifier = Modifier
                            .size(48.dp)
                            .bounceClick(pressedScale = 0.93f, onClick = onQuickComplete)
                            .testTag("today_check_habit_${habit.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Mark ${habit.title} done",
                                tint = habitAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmHabitWindowCard(
    window: ScheduledHabitWindow,
    nowMillis: Long,
    onConfirmTick: () -> Unit,
    onConfirmWrong: () -> Unit
) {
    val habit = window.habit
    val deadlineMillis = window.endMillis + Engine2TrackingRepository.CONFIRMATION_WINDOW_MILLIS
    val confirmRemaining = (deadlineMillis - nowMillis).coerceAtLeast(0L)

    val confirmGlow = MaterialTheme.colorScheme.secondary
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, confirmGlow),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confirm_habit_card_${habit.id}")
    ) {
        Column(
            modifier = Modifier
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(confirmGlow.copy(alpha = 0.11f), Color.Transparent),
                            center = Offset(size.width * 0.12f, size.height * 0.15f),
                            radius = size.width * 0.55f
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.15f),
                        radius = size.width * 0.55f
                    )
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = ControlShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.secondary,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "CONFIRM",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "Confirm · ${formatDurationLeft(confirmRemaining)} left",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = habit.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Engine2TrackingRepository.formatWindowLabel(habit),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val wrongInteraction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = onConfirmWrong,
                    interactionSource = wrongInteraction,
                    shape = ControlShape,
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RedAlert),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(wrongInteraction)
                        .testTag("confirm_wrong_habit_${habit.id}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Not Done", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Missed", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                }

                val tickInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onConfirmTick,
                    interactionSource = tickInteraction,
                    shape = ControlShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(tickInteraction)
                        .testTag("confirm_tick_habit_${habit.id}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Done", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Done", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun NewAccountHabitsPromptCard(
    onCreateHabit: () -> Unit,
    onAskAiCoach: () -> Unit
) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "No habits yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val createInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onCreateHabit,
                    interactionSource = createInteraction,
                    shape = ControlShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(createInteraction)
                        .testTag("empty_create_habit_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Habit", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                }
                val coachInteraction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = onAskAiCoach,
                    interactionSource = coachInteraction,
                    shape = ControlShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(coachInteraction)
                        .testTag("today_ask_ai_coach_button")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Habit Coach", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickStartOnboardingCard(
    onCompleteOnboarding: (List<OnboardingHabitTemplate>, OnboardingTimeWindow, Boolean) -> Unit,
    onSkip: () -> Unit,
    onCustomHabit: () -> Unit
) {
    val starters = remember { OnboardingHabitTemplate.starters() }
    var selectedIds by remember { mutableStateOf(setOf("study", "move")) }
    var selectedWindow by remember { mutableStateOf(OnboardingTimeWindow.MORNING) }
    var enableReminders by remember { mutableStateOf(true) }

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_start_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quick Start",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pick up to 3 habits and when you usually do them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onSkip,
                    shape = ControlShape,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quick_start_skip_button")
                ) {
                    Text("Skip", fontWeight = FontWeight.SemiBold)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                starters.forEach { template ->
                    val isSelected = template.id in selectedIds
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedIds = if (isSelected) {
                                selectedIds - template.id
                            } else if (selectedIds.size < 3) {
                                selectedIds + template.id
                            } else {
                                selectedIds
                            }
                        },
                        label = {
                            Text(
                                text = template.title,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("quick_start_template_${template.id}")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Preferred Time",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OnboardingTimeWindow.entries.forEach { window ->
                        val isSelected = selectedWindow == window
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedWindow = window },
                            label = {
                                Text(
                                    text = window.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("quick_start_window_${window.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = selectedWindow.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!selectedWindow.anytime) {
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
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Daily reminder",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = enableReminders,
                        onCheckedChange = { enableReminders = it }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val submitInteraction = remember { MutableInteractionSource() }
                val selectedList = starters.filter { it.id in selectedIds }
                Button(
                    onClick = { onCompleteOnboarding(selectedList, selectedWindow, enableReminders) },
                    enabled = selectedList.isNotEmpty(),
                    interactionSource = submitInteraction,
                    shape = ControlShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(submitInteraction)
                        .testTag("quick_start_submit_button")
                ) {
                    Text(
                        text = if (selectedList.isEmpty()) "Pick a habit" else "Start Routine (${selectedList.size})",
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onCustomHabit,
                    shape = ControlShape,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("quick_start_custom_button")
                ) {
                    Text("Custom", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun DateHistorySummaryCard(
    scheduledHabits: List<HabitItem>,
    checkInMap: Map<String, com.example.domain.model.HabitCheckIn>,
    onBackToToday: () -> Unit
) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (scheduledHabits.isEmpty()) {
                Text(
                    text = "No habits scheduled.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                scheduledHabits.forEachIndexed { index, habit ->
                    val status = CheckInStatus.fromRaw(checkInMap[habit.id]?.status)
                    val (label, bg, fg) = when (status) {
                        CheckInStatus.COMPLETED -> Triple("Done", BrandGreenSoft, MaterialTheme.colorScheme.primary)
                        CheckInStatus.REST_DAY -> Triple("Rest", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondary)
                        CheckInStatus.MISSED -> Triple("Missed", RedSoft, RedAlert)
                        else -> Triple("Open", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(habit.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                Engine2TrackingRepository.formatWindowLabel(habit),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = ControlShape,
                            color = bg,
                            contentColor = fg,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (index < scheduledHabits.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
            TextButton(
                onClick = onBackToToday,
                shape = ControlShape,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Back to Today")
            }
        }
    }
}

@Composable
private fun CompactEmptyBanner(
    icon: ImageVector,
    title: String,
    countTag: String?,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(ControlShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!countTag.isNullOrBlank()) {
                    Text(
                        text = countTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(
                onClick = onAction,
                shape = ControlShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun ActiveTaskSpotlightCard(
    window: ScheduledTaskWindow,
    nowMillis: Long,
    reminder: ReminderSchedule?,
    onToggleComplete: () -> Unit,
    onToggleSubtask: (String) -> Unit
) {
    val task = window.task
    val isLive = window.phase == HabitWindowPhase.IN_PROGRESS
    val totalDuration = (window.endMillis - window.startMillis).coerceAtLeast(1L)
    val elapsedMillis = (nowMillis - window.startMillis).coerceIn(0L, totalDuration)
    val rawProgress = (elapsedMillis.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "taskWindowProgressAnim"
    )
    val remainingMillis = (window.endMillis - nowMillis).coerceAtLeast(0L)
    val startsInMillis = (window.startMillis - nowMillis).coerceAtLeast(0L)
    val percentComplete = (rawProgress * 100f).toInt().coerceIn(0, 100)
    val priority = PriorityLevel.fromRaw(task.priority)
    val priorityColor = when (priority) {
        PriorityLevel.HIGH -> RedAlert
        PriorityLevel.MEDIUM -> MaterialTheme.colorScheme.secondary
        PriorityLevel.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val liveTaskGlow = MaterialTheme.colorScheme.primary
    val taskPulseAlpha = if (isLive) {
        val transition = rememberInfiniteTransition(label = "liveTaskPulse")
        transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "liveTaskDotAlpha"
        ).value
    } else 1f

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isLive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_task_spotlight_${task.id}")
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (isLive) {
                        Modifier.drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(liveTaskGlow.copy(alpha = 0.13f), Color.Transparent),
                                    center = Offset(size.width * 0.12f, size.height * 0.15f),
                                    radius = size.width * 0.58f
                                ),
                                center = Offset(size.width * 0.12f, size.height * 0.15f),
                                radius = size.width * 0.58f
                            )
                        }
                    } else Modifier
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = ControlShape,
                    color = if (isLive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isLive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isLive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isLive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(liveTaskGlow.copy(alpha = taskPulseAlpha))
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.TaskAlt,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = if (isLive) "LIVE · TASK" else "NEXT · TASK",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = priority.name.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = priorityColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(ControlShape)
                        .bounceClick(pressedScale = 0.94f, onClick = onToggleComplete)
                        .testTag("spotlight_task_checkbox_${task.id}")
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (task.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shadowElevation = 4.dp,
                        border = BorderStroke(
                            width = 1.5.dp,
                            color = if (task.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            if (task.completed) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Completed",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${Engine2TrackingRepository.formatTaskWindowLabel(task)} · ${task.category}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isLive) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$percentComplete%",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Time left: ${formatDurationLeft(remainingMillis)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Starts in ${formatDurationLeft(startsInMillis)}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (reminder != null && reminder.enabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.Notifications,
                                contentDescription = "Reminder",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = reminder.formattedTime(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (task.subtasks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    task.subtasks.forEach { sub ->
                        val checked = task.completedSubtasks.contains(sub)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(ControlShape)
                                .bounceClick(pressedScale = 0.97f) {
                                    onToggleSubtask(sub)
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                shadowElevation = 4.dp,
                                border = BorderStroke(
                                    width = 1.5.dp,
                                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.size(20.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    if (checked) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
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
private fun ConfirmTaskWindowCard(
    window: ScheduledTaskWindow,
    nowMillis: Long,
    onConfirmTick: () -> Unit,
    onConfirmWrong: () -> Unit
) {
    val task = window.task
    val deadlineMillis = window.endMillis + Engine2TrackingRepository.CONFIRMATION_WINDOW_MILLIS
    val confirmRemaining = (deadlineMillis - nowMillis).coerceAtLeast(0L)

    val confirmTaskGlow = MaterialTheme.colorScheme.secondary
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, confirmTaskGlow),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confirm_task_card_${task.id}")
    ) {
        Column(
            modifier = Modifier
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(confirmTaskGlow.copy(alpha = 0.11f), Color.Transparent),
                            center = Offset(size.width * 0.12f, size.height * 0.15f),
                            radius = size.width * 0.55f
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.15f),
                        radius = size.width * 0.55f
                    )
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = ControlShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.secondary,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "CONFIRM TASK",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "Confirm · ${formatDurationLeft(confirmRemaining)} left",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${Engine2TrackingRepository.formatTaskWindowLabel(task)} · ${task.category}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val wrongInteraction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = onConfirmWrong,
                    interactionSource = wrongInteraction,
                    shape = ControlShape,
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RedAlert),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(wrongInteraction)
                        .testTag("confirm_wrong_task_${task.id}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Not Done", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Missed", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                }

                val tickInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onConfirmTick,
                    interactionSource = tickInteraction,
                    shape = ControlShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(tickInteraction)
                        .testTag("confirm_tick_task_${task.id}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Done", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Done", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DateTasksSummaryCard(
    tasks: List<TaskItem>,
    onBackToToday: () -> Unit
) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (tasks.isEmpty()) {
                Text(
                    text = "No tasks scheduled.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                tasks.forEachIndexed { index, task ->
                    val (label, bg, fg) = when {
                        task.completed -> Triple("Done", BrandGreenSoft, MaterialTheme.colorScheme.primary)
                        task.missed -> Triple("Missed", RedSoft, RedAlert)
                        else -> Triple("Open", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                Engine2TrackingRepository.formatTaskWindowLabel(task),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = ControlShape,
                            color = bg,
                            contentColor = fg,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (index < tasks.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
            TextButton(
                onClick = onBackToToday,
                shape = ControlShape,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Back to Today")
            }
        }
    }
}

private fun formatDurationLeft(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%dh %02dm", hours, minutes)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
