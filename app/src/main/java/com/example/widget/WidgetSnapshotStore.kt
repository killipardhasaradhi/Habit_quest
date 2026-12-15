package com.example.widget

import android.content.Context
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitType
import com.example.engines.Engine2TrackingRepository
import com.example.ui.HabitQuestDashboardData
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class WidgetBadgeTone { GREEN, GOLD, MUTED }

data class WidgetDisplayPrefs(
    val showXpBadge: Boolean = true,
    val showTasks: Boolean = true
)

data class WidgetItemSummary(
    val id: String,
    val title: String,
    val kind: String, // "HABIT" or "TASK"
    val statusTag: String,
    val badgeTone: WidgetBadgeTone,
    val metaLabel: String,
    val startMinute: Int,
    val endMinute: Int,
    val anytime: Boolean,
    val sortBucket: Int
)

data class WidgetSnapshot(
    val signedIn: Boolean = false,
    val dateKey: String = "",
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

object WidgetSnapshotStore {
    private const val PREFS_NAME = "habitquest_widget_prefs"
    private const val KEY_SNAPSHOT_JSON = "snapshot_json"
    private const val KEY_SHOW_XP_BADGE = "show_xp_badge"
    private const val KEY_SHOW_TASKS = "show_tasks"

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
        val snapshot = buildSnapshot(data, nowMillis)
        saveSnapshot(context, snapshot)
        HabitQuestWidgetProvider.notifyWidgets(context)
    }

    fun clearOnSignOut(context: Context) {
        saveSnapshot(context, WidgetSnapshot(signedIn = false, updatedAtMillis = System.currentTimeMillis()))
        HabitQuestWidgetProvider.notifyWidgets(context)
    }

    fun buildSnapshot(
        data: HabitQuestDashboardData,
        nowMillis: Long = System.currentTimeMillis()
    ): WidgetSnapshot {
        val todayKey = data.todayDateKey
        val scheduledHabits = data.todayScheduledHabits
        val checkInMap = data.todayCheckInMap

        val openHabits = scheduledHabits.filter { habit ->
            val st = CheckInStatus.fromRaw(checkInMap[habit.id]?.status)
            st != CheckInStatus.COMPLETED && st != CheckInStatus.REST_DAY && st != CheckInStatus.MISSED
        }

        val todayTasks = data.tasks.filter {
            Engine2TrackingRepository.isTaskScheduledForDate(it, todayKey)
        }
        val openTasks = todayTasks.filter { !it.completed && !it.missed }

        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMinute = calNow.get(Calendar.HOUR_OF_DAY) * 60 + calNow.get(Calendar.MINUTE)

        val habitItems = openHabits.map { habit ->
            val ci = checkInMap[habit.id]
            val startMin = if (habit.anytimeToday) -1 else Engine2TrackingRepository.effectiveStartMinuteOfDay(habit)
            val endMin = if (habit.anytimeToday) -1 else Engine2TrackingRepository.effectiveEndMinuteOfDay(habit)
            val habitType = Engine2TrackingRepository.effectiveHabitType(habit)
            if (habit.anytimeToday) {
                val meta = if (habitType == HabitType.MEASURABLE) {
                    "${ci?.loggedValue ?: 0L}/${habit.targetValue} ${habit.unit}"
                } else {
                    "Anytime"
                }
                WidgetItemSummary(
                    id = habit.id,
                    title = habit.title,
                    kind = "HABIT",
                    statusTag = "OPEN",
                    badgeTone = WidgetBadgeTone.MUTED,
                    metaLabel = meta,
                    startMinute = startMin,
                    endMinute = endMin,
                    anytime = true,
                    sortBucket = 3
                )
            } else {
                val (sMs, eMs) = Engine2TrackingRepository.windowBoundsMillisForDate(habit, todayKey)
                val phase = Engine2TrackingRepository.windowPhaseAt(sMs, eMs, nowMillis)
                val timeState = computeItemTimeState(
                    kind = "HABIT",
                    startMinute = startMin,
                    endMinute = endMin,
                    nowMinute = nowMinute,
                    phaseOverride = phase
                )
                WidgetItemSummary(
                    id = habit.id,
                    title = habit.title,
                    kind = "HABIT",
                    statusTag = timeState.statusTag,
                    badgeTone = timeState.badgeTone,
                    metaLabel = timeState.metaLabel,
                    startMinute = startMin,
                    endMinute = endMin,
                    anytime = false,
                    sortBucket = timeState.sortBucket
                )
            }
        }

        val taskItems = openTasks.map { task ->
            val startMin = Engine2TrackingRepository.effectiveStartMinuteOfDay(task)
            val endMin = Engine2TrackingRepository.effectiveEndMinuteOfDay(task)
            val (sMs, eMs) = Engine2TrackingRepository.taskWindowBoundsMillis(task)
            val phase = Engine2TrackingRepository.windowPhaseAt(sMs, eMs, nowMillis)
            val timeState = computeItemTimeState(
                kind = "TASK",
                startMinute = startMin,
                endMinute = endMin,
                nowMinute = nowMinute,
                phaseOverride = phase
            )
            WidgetItemSummary(
                id = task.id,
                title = task.title,
                kind = "TASK",
                statusTag = timeState.statusTag,
                badgeTone = timeState.badgeTone,
                metaLabel = timeState.metaLabel,
                startMinute = startMin,
                endMinute = endMin,
                anytime = false,
                sortBucket = timeState.sortBucket
            )
        }

        val sortedItems = (habitItems + taskItems)
            .sortedWith(compareBy<WidgetItemSummary> { it.sortBucket }.thenBy { it.startMinute })
            .take(6)

        val habitsDone = data.todayCompletedHabitCount
        val habitsTotal = scheduledHabits.size
        val tasksDone = todayTasks.count { it.completed }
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
        val metaLabel: String
    )

    private fun computeItemTimeState(
        kind: String,
        startMinute: Int,
        endMinute: Int,
        nowMinute: Int,
        phaseOverride: Engine2TrackingRepository.Companion.HabitWindowPhase? = null
    ): ComputedTimeState {
        val phase = phaseOverride ?: when {
            nowMinute < startMinute -> Engine2TrackingRepository.Companion.HabitWindowPhase.UPCOMING
            nowMinute < endMinute -> Engine2TrackingRepository.Companion.HabitWindowPhase.IN_PROGRESS
            nowMinute <= endMinute + 10 -> Engine2TrackingRepository.Companion.HabitWindowPhase.AWAITING_CONFIRMATION
            else -> Engine2TrackingRepository.Companion.HabitWindowPhase.EXPIRED
        }
        return when (phase) {
            Engine2TrackingRepository.Companion.HabitWindowPhase.IN_PROGRESS -> ComputedTimeState(
                statusTag = "LIVE",
                badgeTone = WidgetBadgeTone.GREEN,
                sortBucket = 0,
                metaLabel = "Time left ${formatCompactDuration((endMinute - nowMinute).coerceAtLeast(1))}"
            )
            Engine2TrackingRepository.Companion.HabitWindowPhase.AWAITING_CONFIRMATION -> ComputedTimeState(
                statusTag = "CONFIRM",
                badgeTone = WidgetBadgeTone.GOLD,
                sortBucket = 1,
                metaLabel = "Confirm ${((endMinute + 10) - nowMinute).coerceAtLeast(1)}m left"
            )
            Engine2TrackingRepository.Companion.HabitWindowPhase.UPCOMING -> ComputedTimeState(
                statusTag = if (kind == "TASK") "TASK" else "NEXT",
                badgeTone = WidgetBadgeTone.MUTED,
                sortBucket = if (kind == "TASK") 3 else 2,
                metaLabel = "Starts in ${formatCompactDuration((startMinute - nowMinute).coerceAtLeast(1))}"
            )
            Engine2TrackingRepository.Companion.HabitWindowPhase.EXPIRED -> ComputedTimeState(
                statusTag = if (kind == "TASK") "TASK" else "DUE",
                badgeTone = WidgetBadgeTone.MUTED,
                sortBucket = 4,
                metaLabel = "Ended"
            )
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
     * Re-evaluates LIVE / CONFIRM / NEXT badges and remaining-time labels against the current clock.
     */
    fun loadFreshSnapshot(context: Context, nowMillis: Long = System.currentTimeMillis()): WidgetSnapshot {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SNAPSHOT_JSON, null)
            ?: return WidgetSnapshot(signedIn = false)

        val decoded = decodeSnapshot(raw) ?: return WidgetSnapshot(signedIn = false)
        if (!decoded.signedIn) return decoded

        val todayNow = Engine2TrackingRepository.todayDateKey()
        if (decoded.dateKey.isNotBlank() && decoded.dateKey != todayNow) {
            return decoded.copy(
                habitsDone = 0,
                tasksDone = 0,
                completionPercent = 0
            )
        }

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val refreshedItems = decoded.items.map { item ->
            if (item.anytime || item.startMinute < 0 || item.endMinute <= item.startMinute) {
                item
            } else {
                val timeState = computeItemTimeState(
                    kind = item.kind,
                    startMinute = item.startMinute,
                    endMinute = item.endMinute,
                    nowMinute = nowMinute
                )
                item.copy(
                    statusTag = timeState.statusTag,
                    badgeTone = timeState.badgeTone,
                    sortBucket = timeState.sortBucket,
                    metaLabel = timeState.metaLabel
                )
            }
        }.sortedWith(compareBy<WidgetItemSummary> { it.sortBucket }.thenBy { it.startMinute })

        return decoded.copy(items = refreshedItems)
    }

    private fun saveSnapshot(context: Context, snapshot: WidgetSnapshot) {
        val json = encodeSnapshot(snapshot)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SNAPSHOT_JSON, json)
            .apply()
    }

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
                    put("metaLabel", item.metaLabel)
                    put("startMinute", item.startMinute)
                    put("endMinute", item.endMinute)
                    put("anytime", item.anytime)
                    put("sortBucket", item.sortBucket)
                }
            )
        }
        return JSONObject().apply {
            put("signedIn", s.signedIn)
            put("dateKey", s.dateKey)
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
                        metaLabel = it.optString("metaLabel"),
                        startMinute = it.optInt("startMinute", -1),
                        endMinute = it.optInt("endMinute", -1),
                        anytime = it.optBoolean("anytime", true),
                        sortBucket = it.optInt("sortBucket", 3)
                    )
                )
            }
        }
        WidgetSnapshot(
            signedIn = obj.optBoolean("signedIn", false),
            dateKey = obj.optString("dateKey"),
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
