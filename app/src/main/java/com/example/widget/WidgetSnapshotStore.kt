package com.example.widget

import android.content.Context
import com.example.domain.model.CheckInStatus
import com.example.domain.model.PriorityLevel
import com.example.engines.Engine2TrackingRepository
import com.example.ui.HabitQuestDashboardData
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

enum class WidgetBadgeTone { GREEN, GOLD, MUTED }

data class WidgetDisplayPrefs(
    val showXpBadge: Boolean = true,
    val showTasks: Boolean = true
)

data class WidgetItemSummary(
    val id: String,
    val title: String,
    val kind: String, // "HABIT" or "TASK"
    val statusTag: String, // "LIVE", "CONFIRM", "NEXT", "OPEN"
    val badgeTone: WidgetBadgeTone,
    val windowLabel: String = "",
    val metaLabel: String,
    val progressPercent: Int = -1, // 0..100 for LIVE timed items, -1 otherwise
    val startMinute: Int,
    val endMinute: Int,
    val startMillis: Long = 0L,
    val endMillis: Long = 0L,
    val anytime: Boolean,
    val sortBucket: Int,
    val category: String = "",
    val rightTag: String = "", // Streak "3d" for habits, Priority "HIGH"/"MEDIUM"/"LOW" for tasks
    val rightTagTone: String = "MUTED", // "GOLD", "RED", "MUTED"
    val scheduleNote: String = "" // Schedule string for anytime habits or category for tasks
)

data class WidgetSnapshot(
    val signedIn: Boolean = false,
    val dateKey: String = "",
    val dateLabel: String = "",
    val habitsDone: Int = 0,
    val habitsTotal: Int = 0,
    val tasksDone: Int = 0,
    val tasksTotal: Int = 0,
    val remainingHabitsCount: Int = 0,
    val remainingTasksCount: Int = 0,
    val completionPercent: Int = 0,
    val level: Long = 1L,
    val xp: Long = 0L,
    val bestStreak: Long = 0L,
    val items: List<WidgetItemSummary> = emptyList(),
    val updatedAtMillis: Long = 0L
)

data class PendingWidgetCompletion(
    val id: String,
    val kind: String,
    val dateKey: String,
    val createdAtMillis: Long
)

sealed interface WidgetListEntry {
    data class SectionHeader(val title: String, val countLabel: String) : WidgetListEntry
    data class ItemCard(val item: WidgetItemSummary) : WidgetListEntry
}

object WidgetSnapshotStore {
    private const val PREFS_NAME = "habitquest_widget_prefs"
    private const val KEY_SNAPSHOT_JSON = "snapshot_json"
    private const val KEY_PENDING_COMPLETIONS_JSON = "pending_completions_json"
    private const val KEY_SHOW_XP_BADGE = "show_xp_badge"
    private const val KEY_SHOW_TASKS = "show_tasks"

    @Volatile
    private var cachedSnapshot: WidgetSnapshot? = null

    private val _widgetSyncSignals = MutableSharedFlow<Long>(extraBufferCapacity = 16)
    val widgetSyncSignals: SharedFlow<Long> = _widgetSyncSignals.asSharedFlow()

    fun loadDisplayPrefs(context: Context): WidgetDisplayPrefs {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetDisplayPrefs(
            showXpBadge = prefs.getBoolean(KEY_SHOW_XP_BADGE, true),
            showTasks = prefs.getBoolean(KEY_SHOW_TASKS, true)
        )
    }

    fun updateDisplayPrefs(context: Context, showXpBadge: Boolean, showTasks: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_XP_BADGE, showXpBadge)
            .putBoolean(KEY_SHOW_TASKS, showTasks)
            .apply()
        HabitQuestWidgetProvider.notifyWidgets(context)
    }

    fun saveFromDashboard(
        context: Context,
        data: HabitQuestDashboardData,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val pending = loadPendingCompletions(context, data.todayDateKey)
        val pendingKeys = pending.map { pendingKey(it.id, it.kind) }.toSet()
        val snapshot = buildSnapshot(data, nowMillis, pendingKeys)
        saveSnapshot(context, snapshot)
        HabitQuestWidgetProvider.notifyWidgets(context)
    }

    fun clearOnSignOut(context: Context) {
        synchronized(this) {
            cachedSnapshot = WidgetSnapshot(signedIn = false, updatedAtMillis = System.currentTimeMillis())
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_PENDING_COMPLETIONS_JSON)
                .putString(KEY_SNAPSHOT_JSON, encodeSnapshot(cachedSnapshot!!))
                .apply()
        }
        HabitQuestWidgetProvider.notifyWidgets(context)
    }

    fun canQuickComplete(item: WidgetItemSummary): Boolean =
        item.statusTag == "OPEN" || item.statusTag == "CONFIRM" || item.kind == "TASK"

    fun pendingKey(id: String, kind: String): String = "${kind}_$id"

    fun loadPendingCompletions(
        context: Context,
        todayKey: String = Engine2TrackingRepository.todayDateKey()
    ): List<PendingWidgetCompletion> = synchronized(this) {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PENDING_COMPLETIONS_JSON, null)
            ?: return emptyList()
        val decoded = decodePendingList(raw)
        val valid = decoded.filter { it.dateKey == todayKey && it.id.isNotBlank() && it.kind.isNotBlank() }
        if (valid.size != decoded.size) {
            savePendingListLocked(context, valid)
        }
        valid
    }

    fun recordPendingCompletion(
        context: Context,
        itemId: String,
        kind: String,
        dateKey: String = Engine2TrackingRepository.todayDateKey(),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        synchronized(this) {
            val current = loadPendingCompletions(context, dateKey).toMutableList()
            current.removeAll { it.id == itemId && it.kind == kind && it.dateKey == dateKey }
            current.add(
                PendingWidgetCompletion(
                    id = itemId,
                    kind = kind,
                    dateKey = dateKey,
                    createdAtMillis = nowMillis
                )
            )
            savePendingListLocked(context, current)
        }
        _widgetSyncSignals.tryEmit(nowMillis)
    }

    fun clearPendingCompletion(
        context: Context,
        itemId: String,
        kind: String,
        dateKey: String = Engine2TrackingRepository.todayDateKey()
    ) {
        synchronized(this) {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PENDING_COMPLETIONS_JSON, null)
                ?: return
            val current = decodePendingList(raw)
            val filtered = current.filterNot {
                (it.id == itemId && it.kind == kind && it.dateKey == dateKey) || it.dateKey != dateKey
            }
            if (filtered.size != current.size) {
                savePendingListLocked(context, filtered)
            }
        }
    }

    fun markItemDoneLocally(
        context: Context,
        itemId: String,
        kind: String,
        nowMillis: Long = System.currentTimeMillis()
    ): WidgetSnapshot? {
        val todayKey = Engine2TrackingRepository.dateKeyForMillis(nowMillis)
        recordPendingCompletion(context, itemId, kind, todayKey, nowMillis)
        val current = loadFreshSnapshot(context, nowMillis)
        if (!current.signedIn) return null
        val target = current.items.firstOrNull { it.id == itemId && it.kind == kind } ?: return current
        val remainingItems = current.items.filterNot { it.id == itemId && it.kind == kind }
        val nextHabitsDone = if (target.kind == "HABIT") {
            (current.habitsDone + 1).coerceAtMost(maxOf(current.habitsTotal, current.habitsDone + 1))
        } else {
            current.habitsDone
        }
        val nextTasksDone = if (target.kind == "TASK") {
            (current.tasksDone + 1).coerceAtMost(maxOf(current.tasksTotal, current.tasksDone + 1))
        } else {
            current.tasksDone
        }
        val nextRemHabits = if (target.kind == "HABIT") {
            (current.remainingHabitsCount - 1).coerceAtLeast(0)
        } else {
            current.remainingHabitsCount
        }
        val nextRemTasks = if (target.kind == "TASK") {
            (current.remainingTasksCount - 1).coerceAtLeast(0)
        } else {
            current.remainingTasksCount
        }
        val totalAll = current.habitsTotal + current.tasksTotal
        val doneAll = nextHabitsDone + nextTasksDone
        val nextPct = if (totalAll == 0) 0 else ((doneAll * 100) / totalAll).coerceIn(0, 100)

        val updated = current.copy(
            habitsDone = nextHabitsDone,
            tasksDone = nextTasksDone,
            remainingHabitsCount = nextRemHabits,
            remainingTasksCount = nextRemTasks,
            completionPercent = nextPct,
            items = remainingItems,
            updatedAtMillis = nowMillis
        )
        saveSnapshot(context, updated)
        HabitQuestWidgetProvider.notifyWidgets(context)
        return updated
    }

    fun buildSnapshot(
        data: HabitQuestDashboardData,
        nowMillis: Long = System.currentTimeMillis(),
        pendingCompletionKeys: Set<String> = emptySet()
    ): WidgetSnapshot {
        val todayKey = data.todayDateKey
        val dateLabel = SimpleDateFormat("EEE, MMM d", Locale.US)
            .format(Date(nowMillis))
            .uppercase(Locale.US)
        val scheduledHabits = data.todayScheduledHabits
        val checkInMap = data.todayCheckInMap

        val openHabits = scheduledHabits.filter { habit ->
            val st = CheckInStatus.fromRaw(checkInMap[habit.id]?.status)
            val isAlreadyDone = st == CheckInStatus.COMPLETED || st == CheckInStatus.REST_DAY || st == CheckInStatus.MISSED
            val isPendingDone = pendingCompletionKeys.contains(pendingKey(habit.id, "HABIT"))
            !isAlreadyDone && !isPendingDone
        }

        val todayTasks = data.tasks.filter {
            Engine2TrackingRepository.isTaskScheduledForDate(it, todayKey)
        }
        val openTasks = todayTasks.filter {
            !it.completed && !it.missed && !pendingCompletionKeys.contains(pendingKey(it.id, "TASK"))
        }

        val habitItems = openHabits.mapNotNull { habit ->
            val streakTag = if (habit.currentStreak > 0L) "${habit.currentStreak}d" else ""
            if (habit.anytimeToday) {
                WidgetItemSummary(
                    id = habit.id,
                    title = habit.title,
                    kind = "HABIT",
                    statusTag = "OPEN",
                    badgeTone = WidgetBadgeTone.MUTED,
                    windowLabel = Engine2TrackingRepository.formatWindowLabel(habit),
                    metaLabel = "Anytime",
                    progressPercent = -1,
                    startMinute = -1,
                    endMinute = -1,
                    startMillis = 0L,
                    endMillis = 0L,
                    anytime = true,
                    sortBucket = 3,
                    category = habit.category,
                    rightTag = streakTag,
                    rightTagTone = if (streakTag.isNotEmpty()) "GOLD" else "MUTED",
                    scheduleNote = Engine2TrackingRepository.formatScheduleLabel(habit)
                )
            } else {
                val startMin = Engine2TrackingRepository.effectiveStartMinuteOfDay(habit)
                val endMin = Engine2TrackingRepository.effectiveEndMinuteOfDay(habit)
                val (sMs, eMs) = Engine2TrackingRepository.windowBoundsMillisForDate(habit, todayKey)
                val timeState = computeItemTimeState(
                    startMillis = sMs,
                    endMillis = eMs,
                    nowMillis = nowMillis
                ) ?: return@mapNotNull null
                WidgetItemSummary(
                    id = habit.id,
                    title = habit.title,
                    kind = "HABIT",
                    statusTag = timeState.statusTag,
                    badgeTone = timeState.badgeTone,
                    windowLabel = Engine2TrackingRepository.formatWindowLabel(habit),
                    metaLabel = timeState.metaLabel,
                    progressPercent = timeState.progressPercent,
                    startMinute = startMin,
                    endMinute = endMin,
                    startMillis = sMs,
                    endMillis = eMs,
                    anytime = false,
                    sortBucket = timeState.sortBucket,
                    category = habit.category,
                    rightTag = streakTag,
                    rightTagTone = if (streakTag.isNotEmpty()) "GOLD" else "MUTED",
                    scheduleNote = ""
                )
            }
        }

        val taskItems = openTasks.mapNotNull { task ->
            val startMin = Engine2TrackingRepository.effectiveStartMinuteOfDay(task)
            val endMin = Engine2TrackingRepository.effectiveEndMinuteOfDay(task)
            val (sMs, eMs) = Engine2TrackingRepository.taskWindowBoundsMillis(task)
            val timeState = computeItemTimeState(
                startMillis = sMs,
                endMillis = eMs,
                nowMillis = nowMillis
            ) ?: return@mapNotNull null
            val priority = PriorityLevel.fromRaw(task.priority)
            val priorityTone = when (priority) {
                PriorityLevel.HIGH -> "RED"
                PriorityLevel.MEDIUM -> "GOLD"
                PriorityLevel.LOW -> "MUTED"
            }
            WidgetItemSummary(
                id = task.id,
                title = task.title,
                kind = "TASK",
                statusTag = timeState.statusTag,
                badgeTone = timeState.badgeTone,
                windowLabel = Engine2TrackingRepository.formatTaskWindowLabel(task),
                metaLabel = timeState.metaLabel,
                progressPercent = timeState.progressPercent,
                startMinute = startMin,
                endMinute = endMin,
                startMillis = sMs,
                endMillis = eMs,
                anytime = false,
                sortBucket = timeState.sortBucket,
                category = task.category,
                rightTag = priority.name,
                rightTagTone = priorityTone,
                scheduleNote = task.category
            )
        }

        val sortedItems = (habitItems + taskItems)
            .sortedWith(
                compareBy<WidgetItemSummary> { if (it.kind == "HABIT") 0 else 1 }
                    .thenBy { it.sortBucket }
                    .thenBy { it.startMinute }
                    .thenBy { it.endMinute }
                    .thenBy { it.title }
            )
            .take(50)

        val pendingCompletedHabits = scheduledHabits.count { habit ->
            val st = CheckInStatus.fromRaw(checkInMap[habit.id]?.status)
            st != CheckInStatus.COMPLETED &&
                st != CheckInStatus.REST_DAY &&
                st != CheckInStatus.MISSED &&
                pendingCompletionKeys.contains(pendingKey(habit.id, "HABIT"))
        }
        val pendingCompletedTasks = todayTasks.count {
            !it.completed && !it.missed && pendingCompletionKeys.contains(pendingKey(it.id, "TASK"))
        }
        val habitsDone = (data.todayCompletedHabitCount + pendingCompletedHabits).coerceAtMost(scheduledHabits.size)
        val habitsTotal = scheduledHabits.size
        val tasksDone = (todayTasks.count { it.completed } + pendingCompletedTasks).coerceAtMost(todayTasks.size)
        val tasksTotal = todayTasks.size
        val totalAll = habitsTotal + tasksTotal
        val doneAll = habitsDone + tasksDone
        val overallPercent = if (totalAll == 0) {
            data.todayHabitCompletionPercent
        } else {
            ((doneAll * 100) / totalAll).coerceIn(0, 100)
        }

        return WidgetSnapshot(
            signedIn = true,
            dateKey = todayKey,
            dateLabel = dateLabel,
            habitsDone = habitsDone,
            habitsTotal = habitsTotal,
            tasksDone = tasksDone,
            tasksTotal = tasksTotal,
            remainingHabitsCount = openHabits.size,
            remainingTasksCount = openTasks.size,
            completionPercent = overallPercent,
            level = data.profile?.level ?: 1L,
            xp = data.profile?.xp ?: 0L,
            bestStreak = data.bestStreakAcrossHabits,
            items = sortedItems,
            updatedAtMillis = nowMillis
        )
    }

    private data class ComputedTimeState(
        val statusTag: String,
        val badgeTone: WidgetBadgeTone,
        val sortBucket: Int,
        val metaLabel: String,
        val progressPercent: Int
    )

    private fun computeItemTimeState(
        startMillis: Long,
        endMillis: Long,
        nowMillis: Long
    ): ComputedTimeState? {
        val phase = Engine2TrackingRepository.windowPhaseAt(startMillis, endMillis, nowMillis)
        return when (phase) {
            Engine2TrackingRepository.Companion.HabitWindowPhase.IN_PROGRESS -> {
                val totalDuration = (endMillis - startMillis).coerceAtLeast(1L)
                val elapsed = (nowMillis - startMillis).coerceIn(0L, totalDuration)
                val pct = ((elapsed.toFloat() / totalDuration.toFloat()) * 100f).toInt().coerceIn(0, 100)
                val remMin = ceil(((endMillis - nowMillis).coerceAtLeast(1L)).toDouble() / 60_000.0)
                    .toInt()
                    .coerceAtLeast(1)
                ComputedTimeState(
                    statusTag = "LIVE",
                    badgeTone = WidgetBadgeTone.GREEN,
                    sortBucket = 0,
                    metaLabel = "Time left ${formatCompactDuration(remMin)}",
                    progressPercent = pct
                )
            }
            Engine2TrackingRepository.Companion.HabitWindowPhase.AWAITING_CONFIRMATION -> {
                val deadline = endMillis + Engine2TrackingRepository.CONFIRMATION_WINDOW_MILLIS
                val remMin = ceil(((deadline - nowMillis).coerceAtLeast(1L)).toDouble() / 60_000.0)
                    .toInt()
                    .coerceAtLeast(1)
                ComputedTimeState(
                    statusTag = "CONFIRM",
                    badgeTone = WidgetBadgeTone.GOLD,
                    sortBucket = 1,
                    metaLabel = "Confirm ${remMin}m left",
                    progressPercent = -1
                )
            }
            Engine2TrackingRepository.Companion.HabitWindowPhase.UPCOMING -> {
                val remMin = ceil(((startMillis - nowMillis).coerceAtLeast(1L)).toDouble() / 60_000.0)
                    .toInt()
                    .coerceAtLeast(1)
                ComputedTimeState(
                    statusTag = "NEXT",
                    badgeTone = WidgetBadgeTone.MUTED,
                    sortBucket = 2,
                    metaLabel = "Starts in ${formatCompactDuration(remMin)}",
                    progressPercent = -1
                )
            }
            Engine2TrackingRepository.Companion.HabitWindowPhase.EXPIRED -> null
        }
    }

    fun formatCompactDuration(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(1)
        val hours = safe / 60
        val minutes = safe % 60
        return when {
            hours > 0 && minutes == 0 -> "${hours}h"
            hours > 0 -> "${hours}h ${minutes}m"
            else -> "${minutes}m"
        }
    }

    /**
     * Formats the status chip identically to TodayScreen's cards:
     * "LIVE · STUDY", "NEXT · STUDY", "CONFIRM", "OPEN", or "LIVE · TASK", "CONFIRM TASK", "NEXT · TASK".
     */
    fun displayStatusBadge(item: WidgetItemSummary): String {
        return if (item.kind == "TASK") {
            when (item.statusTag) {
                "LIVE" -> "LIVE · TASK"
                "CONFIRM" -> "CONFIRM TASK"
                "NEXT" -> "NEXT · TASK"
                else -> item.statusTag
            }
        } else {
            val cat = item.category.trim().uppercase(Locale.US)
            when (item.statusTag) {
                "LIVE" -> if (cat.isNotEmpty()) "LIVE · $cat" else "LIVE"
                "NEXT" -> if (cat.isNotEmpty()) "NEXT · $cat" else "NEXT"
                else -> item.statusTag
            }
        }
    }

    /**
     * Formats the schedule window subtitle identically to TodayScreen's cards.
     */
    fun displayWindowLine(item: WidgetItemSummary): String {
        return when {
            item.anytime -> {
                val base = item.windowLabel.ifBlank { "Anytime" }
                if (item.scheduleNote.isNotBlank()) "$base · ${item.scheduleNote}" else base
            }
            item.kind == "TASK" -> {
                if (item.category.isNotBlank() && item.windowLabel.isNotBlank()) {
                    "${item.windowLabel} · ${item.category}"
                } else {
                    item.windowLabel
                }
            }
            else -> item.windowLabel
        }
    }

    /**
     * Builds Today-style sectioned entries ("Habits" section followed by "Tasks" section)
     * used by both the home screen ListView widget and the live preview in HomeWidgetSubScreen.
     */
    fun sectionedEntries(snapshot: WidgetSnapshot, showTasks: Boolean): List<WidgetListEntry> {
        if (!snapshot.signedIn) return emptyList()
        val habits = snapshot.items.filter { it.kind == "HABIT" }
        val tasks = if (showTasks) snapshot.items.filter { it.kind == "TASK" } else emptyList()
        return buildList {
            if (habits.isNotEmpty()) {
                val habitSummary = "${snapshot.habitsDone}/${snapshot.habitsTotal} done"
                add(WidgetListEntry.SectionHeader("Habits", habitSummary))
                habits.forEach { add(WidgetListEntry.ItemCard(it)) }
            }
            if (tasks.isNotEmpty()) {
                val taskSummary = "${snapshot.tasksDone}/${snapshot.tasksTotal} done"
                add(WidgetListEntry.SectionHeader("Tasks", taskSummary))
                tasks.forEach { add(WidgetListEntry.ItemCard(it)) }
            }
        }
    }

    /**
     * Re-evaluates LIVE / CONFIRM / NEXT badges, progress bars, and remaining-time labels
     * against the current clock, hiding items whose confirmation window has expired.
     */
    fun loadFreshSnapshot(context: Context, nowMillis: Long = System.currentTimeMillis()): WidgetSnapshot {
        val decoded = synchronized(this) {
            cachedSnapshot ?: context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SNAPSHOT_JSON, null)
                ?.let(::decodeSnapshot)
                ?.also { cachedSnapshot = it }
        } ?: return WidgetSnapshot(signedIn = false)

        if (!decoded.signedIn) return decoded

        val todayNow = Engine2TrackingRepository.dateKeyForMillis(nowMillis)
        val todayLabel = SimpleDateFormat("EEE, MMM d", Locale.US)
            .format(Date(nowMillis))
            .uppercase(Locale.US)
        if (decoded.dateKey.isNotBlank() && decoded.dateKey != todayNow) {
            return decoded.copy(
                dateKey = todayNow,
                dateLabel = todayLabel,
                habitsDone = 0,
                tasksDone = 0,
                completionPercent = 0,
                items = decoded.items.filter { it.anytime }
            )
        }

        val refreshedItems = decoded.items.mapNotNull { item ->
            if (item.anytime) {
                item.copy(
                    statusTag = "OPEN",
                    badgeTone = WidgetBadgeTone.MUTED,
                    metaLabel = "Anytime",
                    progressPercent = -1
                )
            } else {
                val (sMs, eMs) = resolveItemMillis(item, nowMillis) ?: return@mapNotNull item
                val timeState = computeItemTimeState(
                    startMillis = sMs,
                    endMillis = eMs,
                    nowMillis = nowMillis
                ) ?: return@mapNotNull null
                item.copy(
                    statusTag = timeState.statusTag,
                    badgeTone = timeState.badgeTone,
                    sortBucket = timeState.sortBucket,
                    metaLabel = timeState.metaLabel,
                    progressPercent = timeState.progressPercent,
                    startMillis = sMs,
                    endMillis = eMs
                )
            }
        }.sortedWith(
            compareBy<WidgetItemSummary> { if (it.kind == "HABIT") 0 else 1 }
                .thenBy { it.sortBucket }
                .thenBy { it.startMinute }
                .thenBy { it.endMinute }
                .thenBy { it.title }
        )

        return decoded.copy(
            dateLabel = decoded.dateLabel.ifBlank { todayLabel },
            items = refreshedItems
        )
    }

    /**
     * Returns the earliest upcoming transition timestamp (window start, window end, or confirmation end)
     * so the provider can schedule a lightweight widget refresh when a habit/task changes phase.
     */
    fun nextTransitionMillis(snapshot: WidgetSnapshot, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (!snapshot.signedIn) return null
        val candidates = mutableListOf<Long>()
        for (item in snapshot.items) {
            if (item.anytime || item.startMillis <= 0L || item.endMillis <= item.startMillis) continue
            val confirmEnd = item.endMillis + Engine2TrackingRepository.CONFIRMATION_WINDOW_MILLIS
            when {
                nowMillis < item.startMillis -> candidates.add(item.startMillis)
                nowMillis < item.endMillis -> candidates.add(item.endMillis)
                nowMillis < confirmEnd -> candidates.add(confirmEnd)
            }
        }
        return candidates.minOrNull()
    }

    private fun resolveItemMillis(item: WidgetItemSummary, nowMillis: Long): Pair<Long, Long>? {
        if (item.startMillis > 0L && item.endMillis > item.startMillis) {
            return item.startMillis to item.endMillis
        }
        if (item.startMinute < 0 || item.endMinute <= item.startMinute) return null
        val base = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return (base + item.startMinute * 60_000L) to (base + item.endMinute * 60_000L)
    }

    private fun saveSnapshot(context: Context, snapshot: WidgetSnapshot) {
        synchronized(this) {
            cachedSnapshot = snapshot
            val json = encodeSnapshot(snapshot)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SNAPSHOT_JSON, json)
                .apply()
        }
    }

    private fun savePendingListLocked(context: Context, list: List<PendingWidgetCompletion>) {
        val arr = JSONArray()
        list.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("kind", entry.kind)
                    put("dateKey", entry.dateKey)
                    put("createdAtMillis", entry.createdAtMillis)
                }
            )
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_COMPLETIONS_JSON, arr.toString())
            .commit()
    }

    private fun decodePendingList(raw: String): List<PendingWidgetCompletion> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    PendingWidgetCompletion(
                        id = obj.optString("id"),
                        kind = obj.optString("kind"),
                        dateKey = obj.optString("dateKey"),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encodeSnapshot(s: WidgetSnapshot): String {
        val arr = JSONArray()
        s.items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("kind", item.kind)
                    put("statusTag", item.statusTag)
                    put("badgeTone", item.badgeTone.name)
                    put("windowLabel", item.windowLabel)
                    put("metaLabel", item.metaLabel)
                    put("progressPercent", item.progressPercent)
                    put("startMinute", item.startMinute)
                    put("endMinute", item.endMinute)
                    put("startMillis", item.startMillis)
                    put("endMillis", item.endMillis)
                    put("anytime", item.anytime)
                    put("sortBucket", item.sortBucket)
                    put("category", item.category)
                    put("rightTag", item.rightTag)
                    put("rightTagTone", item.rightTagTone)
                    put("scheduleNote", item.scheduleNote)
                }
            )
        }
        return JSONObject().apply {
            put("signedIn", s.signedIn)
            put("dateKey", s.dateKey)
            put("dateLabel", s.dateLabel)
            put("habitsDone", s.habitsDone)
            put("habitsTotal", s.habitsTotal)
            put("tasksDone", s.tasksDone)
            put("tasksTotal", s.tasksTotal)
            put("remainingHabitsCount", s.remainingHabitsCount)
            put("remainingTasksCount", s.remainingTasksCount)
            put("completionPercent", s.completionPercent)
            put("level", s.level)
            put("xp", s.xp)
            put("bestStreak", s.bestStreak)
            put("updatedAtMillis", s.updatedAtMillis)
            put("items", arr)
        }.toString()
    }

    private fun decodeSnapshot(raw: String): WidgetSnapshot? = runCatching {
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("items") ?: JSONArray()
        val items = buildList {
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                val toneRaw = it.optString("badgeTone", WidgetBadgeTone.MUTED.name)
                val tone = WidgetBadgeTone.entries.firstOrNull { t -> t.name == toneRaw } ?: WidgetBadgeTone.MUTED
                add(
                    WidgetItemSummary(
                        id = it.optString("id"),
                        title = it.optString("title"),
                        kind = it.optString("kind", "HABIT"),
                        statusTag = it.optString("statusTag", "OPEN"),
                        badgeTone = tone,
                        windowLabel = it.optString("windowLabel"),
                        metaLabel = it.optString("metaLabel"),
                        progressPercent = it.optInt("progressPercent", -1),
                        startMinute = it.optInt("startMinute", -1),
                        endMinute = it.optInt("endMinute", -1),
                        startMillis = it.optLong("startMillis", 0L),
                        endMillis = it.optLong("endMillis", 0L),
                        anytime = it.optBoolean("anytime", true),
                        sortBucket = it.optInt("sortBucket", 3),
                        category = it.optString("category"),
                        rightTag = it.optString("rightTag"),
                        rightTagTone = it.optString("rightTagTone", "MUTED"),
                        scheduleNote = it.optString("scheduleNote")
                    )
                )
            }
        }
        WidgetSnapshot(
            signedIn = obj.optBoolean("signedIn", false),
            dateKey = obj.optString("dateKey"),
            dateLabel = obj.optString("dateLabel"),
            habitsDone = obj.optInt("habitsDone", 0),
            habitsTotal = obj.optInt("habitsTotal", 0),
            tasksDone = obj.optInt("tasksDone", 0),
            tasksTotal = obj.optInt("tasksTotal", 0),
            remainingHabitsCount = obj.optInt("remainingHabitsCount", 0),
            remainingTasksCount = obj.optInt("remainingTasksCount", 0),
            completionPercent = obj.optInt("completionPercent", 0),
            level = obj.optLong("level", 1L),
            xp = obj.optLong("xp", 0L),
            bestStreak = obj.optLong("bestStreak", 0L),
            items = items,
            updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
        )
    }.getOrNull()

    fun summaryLine(snapshot: WidgetSnapshot, showTasks: Boolean): String {
        if (!snapshot.signedIn) return "Sign in to sync Today's progress"
        val habitPart = "${snapshot.habitsDone}/${snapshot.habitsTotal} habits"
        val remainingTasks = snapshot.remainingTasksCount
        return if (!showTasks || snapshot.tasksTotal == 0) {
            val remH = snapshot.remainingHabitsCount
            if (remH > 0) "$habitPart · $remH left" else "$habitPart · All done"
        } else {
            val taskWord = if (remainingTasks == 1) "task" else "tasks"
            if (remainingTasks > 0) "$habitPart · $remainingTasks $taskWord left" else "$habitPart · All tasks done"
        }
    }
}
