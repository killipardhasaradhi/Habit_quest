package com.example.engines

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitDifficulty
import com.example.domain.model.HabitItem
import com.example.domain.model.HabitType
import com.example.domain.model.PriorityLevel
import com.example.domain.model.ScheduleType
import com.example.domain.model.TaskItem
import com.example.domain.model.VisibilityScope
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CheckInOutcome(
    val checkInId: String,
    val status: CheckInStatus,
    val newStreak: Long,
    val bestStreak: Long,
    val loggedDelta: Long,
    val newlyCompleted: Boolean
)

class Engine2TrackingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    companion object {
        const val CONFIRMATION_WINDOW_MILLIS = 10L * 60L * 1000L

        enum class HabitWindowPhase {
            UPCOMING,
            IN_PROGRESS,
            AWAITING_CONFIRMATION,
            EXPIRED
        }

        private val dateFormat = ThreadLocal.withInitial {
            SimpleDateFormat("yyyy-MM-dd", Locale.US)
        }

        fun todayDateKey(): String = dateFormat.get()!!.format(Date())

        fun dateKeyForMillis(millis: Long): String = dateFormat.get()!!.format(Date(millis))

        fun dateKeyDaysAgo(daysAgo: Int): String {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
            return dateFormat.get()!!.format(cal.time)
        }

        fun currentWeekSundayToSaturday(todayKey: String = todayDateKey()): List<Triple<String, String, String>> {
            val cal = Calendar.getInstance()
            val parsed = runCatching { dateFormat.get()!!.parse(todayKey) }.getOrNull()
            if (parsed != null) cal.time = parsed
            val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1 .. Sat=7
            cal.add(Calendar.DAY_OF_YEAR, -(dow - Calendar.SUNDAY))
            val dayLabels = listOf("S", "M", "T", "W", "T", "F", "S")
            val numFmt = SimpleDateFormat("d", Locale.US)
            return (0..6).map { offset ->
                val dk = dateFormat.get()!!.format(cal.time)
                val dayNum = numFmt.format(cal.time)
                cal.add(Calendar.DAY_OF_YEAR, 1)
                Triple(dk, dayLabels[offset], dayNum)
            }
        }

        fun dayOfWeekIso(dateKey: String = todayDateKey()): Long {
            val cal = Calendar.getInstance()
            val parsed = runCatching { dateFormat.get()!!.parse(dateKey) }.getOrNull()
            if (parsed != null) cal.time = parsed
            val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1..Sat=7
            return if (dow == Calendar.SUNDAY) 7L else (dow - 1L) // Mon=1..Sun=7
        }

        fun effectiveStartMinuteOfDay(habit: HabitItem): Int {
            val raw = habit.startMinuteOfDay
            return if (raw in 0L..1439L) raw.toInt() else 9 * 60
        }

        fun effectiveEndMinuteOfDay(habit: HabitItem): Int {
            val start = effectiveStartMinuteOfDay(habit)
            val raw = habit.endMinuteOfDay
            return if (raw in 1L..1440L && raw > start) raw.toInt() else (start + 60).coerceAtMost(1440)
        }

        fun formatMinuteOfDay(minuteOfDay: Int): String {
            val clamped = minuteOfDay.coerceIn(0, 1440)
            val normalized = if (clamped == 1440) 0 else clamped
            val h24 = normalized / 60
            val m = normalized % 60
            val period = if (h24 >= 12) "PM" else "AM"
            val h12 = when {
                h24 == 0 -> 12
                h24 > 12 -> h24 - 12
                else -> h24
            }
            return String.format(Locale.US, "%d:%02d %s", h12, m, period)
        }

        fun effectiveHabitType(habit: HabitItem): HabitType {
            return if (habit.habitType == HabitType.MEASURABLE.name || habit.targetValue > 1L) {
                HabitType.MEASURABLE
            } else {
                HabitType.YES_NO
            }
        }

        fun formatWindowLabel(habit: HabitItem): String {
            if (habit.anytimeToday) return "Anytime today"
            val start = effectiveStartMinuteOfDay(habit)
            val end = effectiveEndMinuteOfDay(habit)
            return "${formatMinuteOfDay(start)} – ${formatMinuteOfDay(end)}"
        }

        fun formatScheduleLabel(habit: HabitItem): String {
            return when (ScheduleType.fromRaw(habit.scheduleType)) {
                ScheduleType.DAILY -> "Every day"
                ScheduleType.FLEX_WEEKLY -> "${habit.weeklyTargetCount.coerceIn(1L, 7L)}x / week"
                ScheduleType.WEEKLY_DAYS -> {
                    if (habit.scheduledDays.size >= 7 || habit.scheduledDays.isEmpty()) {
                        "Every day"
                    } else {
                        val names = mapOf(
                            7L to "Sun", 1L to "Mon", 2L to "Tue", 3L to "Wed",
                            4L to "Thu", 5L to "Fri", 6L to "Sat"
                        )
                        listOf(7L, 1L, 2L, 3L, 4L, 5L, 6L)
                            .filter { it in habit.scheduledDays }
                            .mapNotNull { names[it] }
                            .joinToString(", ")
                    }
                }
            }
        }

        fun computeCheckInStatus(
            habit: HabitItem,
            newLoggedValue: Long,
            markRestDay: Boolean = false,
            markMissed: Boolean = false,
            confirmAtMostDone: Boolean = false
        ): CheckInStatus {
            val safeValue = if (markMissed) 0L else newLoggedValue.coerceIn(0L, 100000L)
            return when {
                markMissed -> CheckInStatus.MISSED
                markRestDay -> CheckInStatus.REST_DAY
                habit.reduceGoal -> {
                    when {
                        safeValue > habit.targetValue -> CheckInStatus.MISSED
                        confirmAtMostDone || effectiveHabitType(habit) == HabitType.YES_NO -> CheckInStatus.COMPLETED
                        else -> CheckInStatus.PARTIAL
                    }
                }
                safeValue >= habit.minCompletionValue -> CheckInStatus.COMPLETED
                safeValue > 0L -> CheckInStatus.PARTIAL
                else -> CheckInStatus.PENDING
            }
        }

        fun windowBoundsMillisForDate(habit: HabitItem, dateKey: String): Pair<Long, Long> {
            val baseCal = Calendar.getInstance()
            val parsed = runCatching { dateFormat.get()!!.parse(dateKey) }.getOrNull()
            if (parsed != null) baseCal.time = parsed
            baseCal.set(Calendar.HOUR_OF_DAY, 0)
            baseCal.set(Calendar.MINUTE, 0)
            baseCal.set(Calendar.SECOND, 0)
            baseCal.set(Calendar.MILLISECOND, 0)
            val dayStartMillis = baseCal.timeInMillis
            val startMin = effectiveStartMinuteOfDay(habit)
            val endMin = effectiveEndMinuteOfDay(habit)
            return (dayStartMillis + startMin * 60_000L) to (dayStartMillis + endMin * 60_000L)
        }

        fun effectiveStartMinuteOfDay(task: TaskItem): Int {
            val raw = task.startMinuteOfDay
            return if (raw in 0L..1439L) raw.toInt() else 10 * 60
        }

        fun effectiveEndMinuteOfDay(task: TaskItem): Int {
            val start = effectiveStartMinuteOfDay(task)
            val raw = task.endMinuteOfDay
            return if (raw in 1L..1440L && raw > start) raw.toInt() else (start + 60).coerceAtMost(1440)
        }

        fun formatTaskWindowLabel(task: TaskItem): String {
            val start = effectiveStartMinuteOfDay(task)
            val end = effectiveEndMinuteOfDay(task)
            return "${formatMinuteOfDay(start)} – ${formatMinuteOfDay(end)}"
        }

        fun taskWindowBoundsMillis(task: TaskItem): Pair<Long, Long> {
            val dateKey = dateKeyForMillis(task.dueDateMillis)
            val baseCal = Calendar.getInstance()
            val parsed = runCatching { dateFormat.get()!!.parse(dateKey) }.getOrNull()
            if (parsed != null) baseCal.time = parsed
            baseCal.set(Calendar.HOUR_OF_DAY, 0)
            baseCal.set(Calendar.MINUTE, 0)
            baseCal.set(Calendar.SECOND, 0)
            baseCal.set(Calendar.MILLISECOND, 0)
            val dayStartMillis = baseCal.timeInMillis
            val startMin = effectiveStartMinuteOfDay(task)
            val endMin = effectiveEndMinuteOfDay(task)
            return (dayStartMillis + startMin * 60_000L) to (dayStartMillis + endMin * 60_000L)
        }

        fun isTaskScheduledForDate(task: TaskItem, dateKey: String): Boolean =
            dateKeyForMillis(task.dueDateMillis) == dateKey

        fun windowPhaseAt(startMillis: Long, endMillis: Long, nowMillis: Long): HabitWindowPhase {
            return when {
                nowMillis < startMillis -> HabitWindowPhase.UPCOMING
                nowMillis < endMillis -> HabitWindowPhase.IN_PROGRESS
                nowMillis <= endMillis + CONFIRMATION_WINDOW_MILLIS -> HabitWindowPhase.AWAITING_CONFIRMATION
                else -> HabitWindowPhase.EXPIRED
            }
        }

        fun isHabitScheduledForDate(habit: HabitItem, dateKey: String): Boolean {
            if (habit.archived || habit.paused) return false
            if (habit.startDateKey.isNotBlank() && dateKey < habit.startDateKey) return false
            if (habit.endDateKey.isNotBlank() && dateKey > habit.endDateKey) return false
            return when (ScheduleType.fromRaw(habit.scheduleType)) {
                ScheduleType.DAILY -> true
                ScheduleType.FLEX_WEEKLY -> true
                ScheduleType.WEEKLY_DAYS -> {
                    val iso = dayOfWeekIso(dateKey)
                    habit.scheduledDays.isEmpty() || habit.scheduledDays.contains(iso)
                }
            }
        }

        /**
         * Rule 11: Rest days and unscheduled days never break a streak.
         * Computes current streak & best streak from check-ins.
         */
        fun computeStreak(habit: HabitItem, checkInsByDate: Map<String, HabitCheckIn>): Pair<Long, Long> {
            var current = 0L
            var streakAlive = true
            for (offset in 0..60) {
                val dk = dateKeyDaysAgo(offset)
                if (!isHabitScheduledForDate(habit, dk)) continue
                val ci = checkInsByDate[dk]
                val status = CheckInStatus.fromRaw(ci?.status)
                when {
                    status == CheckInStatus.COMPLETED -> if (streakAlive) current++
                    status == CheckInStatus.REST_DAY -> { /* Planned rest preserves streak without incrementing */ }
                    offset == 0 && (ci == null || status == CheckInStatus.PENDING || status == CheckInStatus.PARTIAL) -> {
                        // Today not finished yet does not break yesterday's streak
                    }
                    else -> {
                        streakAlive = false
                        break
                    }
                }
            }
            val best = maxOf(habit.bestStreak, current)
            return current to best
        }
    }

    // --- STREAMS ---

    fun observeTasks(userId: String): Flow<List<TaskItem>> = flow {
        val path = "users/$userId/tasks"
        db.collection("users").document(userId).collection("tasks")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(TaskItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    fun observeHabits(userId: String): Flow<List<HabitItem>> = flow {
        val path = "users/$userId/habits"
        db.collection("users").document(userId).collection("habits")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(HabitItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    fun observeCheckIns(userId: String): Flow<List<HabitCheckIn>> = flow {
        val path = "users/$userId/checkins"
        db.collection("users").document(userId).collection("checkins")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(HabitCheckIn::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
    }

    // --- ONE-TIME TASKS (Separate from Habits - Rule 1) ---

    suspend fun createTask(
        title: String,
        notes: String,
        category: String,
        priority: PriorityLevel,
        dueDateMillis: Long,
        subtasks: List<String>,
        startMinuteOfDay: Long = 10 * 60L,
        endMinuteOfDay: Long = 11 * 60L
    ): Result<String> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Task title must be 1-120 characters." }
            val safeStart = startMinuteOfDay.coerceIn(0L, 1425L)
            val safeEnd = endMinuteOfDay.coerceIn(safeStart + 15L, 1440L)
            val docRef = db.collection("users").document(uid).collection("tasks").document()
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().take(120),
                "notes" to notes.trim().take(1000),
                "category" to category.ifBlank { "Study" }.take(40),
                "priority" to priority.name,
                "dueDateMillis" to dueDateMillis.coerceAtLeast(0L),
                "startMinuteOfDay" to safeStart,
                "endMinuteOfDay" to safeEnd,
                "completed" to false,
                "missed" to false,
                "subtasks" to subtasks.map { it.trim() }.filter { it.isNotEmpty() }.take(20),
                "completedSubtasks" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(task: TaskItem, completed: Boolean): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            require(task.id.isNotBlank()) { "Invalid task ID" }
            val updates = mutableMapOf<String, Any>(
                "completed" to completed,
                "missed" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (completed) {
                updates["completedAtMillis"] = System.currentTimeMillis()
            }
            db.collection("users").document(uid).collection("tasks").document(task.id)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTaskMissed(task: TaskItem): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            require(task.id.isNotBlank()) { "Invalid task ID" }
            db.collection("users").document(uid).collection("tasks").document(task.id)
                .update(
                    mapOf(
                        "completed" to false,
                        "missed" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleSubtask(task: TaskItem, subtask: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val updated = task.completedSubtasks.toMutableList()
            if (updated.contains(subtask)) updated.remove(subtask) else updated.add(subtask)
            db.collection("users").document(uid).collection("tasks").document(task.id)
                .update(
                    mapOf(
                        "completedSubtasks" to updated.take(20),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rescheduleTask(taskId: String, newDueDateMillis: Long): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "dueDateMillis" to newDueDateMillis.coerceAtLeast(0L),
                        "missed" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTask(
        taskId: String,
        title: String,
        notes: String,
        category: String,
        priority: PriorityLevel,
        dueDateMillis: Long,
        subtasks: List<String>,
        startMinuteOfDay: Long,
        endMinuteOfDay: Long
    ): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Task title must be 1-120 characters." }
            val safeStart = startMinuteOfDay.coerceIn(0L, 1425L)
            val safeEnd = endMinuteOfDay.coerceIn(safeStart + 15L, 1440L)
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "title" to title.trim().take(120),
                        "notes" to notes.trim().take(1000),
                        "category" to category.ifBlank { "Study" }.take(40),
                        "priority" to priority.name,
                        "dueDateMillis" to dueDateMillis.coerceAtLeast(0L),
                        "startMinuteOfDay" to safeStart,
                        "endMinuteOfDay" to safeEnd,
                        "subtasks" to subtasks.map { it.trim() }.filter { it.isNotEmpty() }.take(20),
                        "missed" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("tasks").document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- PERSONAL HABITS (Rule 2: Explicit Units & Targets) ---

    suspend fun createHabit(
        title: String,
        description: String,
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
        stackAfterHabitId: String = "",
        habitType: HabitType = HabitType.YES_NO,
        anytimeToday: Boolean = false,
        colorHex: String = "#22C55E",
        promptQuestion: String = ""
    ): Result<String> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/habits"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Habit title must be 1-120 characters." }
            val safeUnit = if (habitType == HabitType.YES_NO) {
                unit.trim().ifBlank { "check-in" }.take(30)
            } else {
                unit.trim().also { require(it.isNotEmpty()) { "Measurable unit is required." } }.take(30)
            }
            val safeTarget = if (habitType == HabitType.YES_NO) 1L else targetValue.coerceIn(1L, 100000L)
            val safeMin = if (habitType == HabitType.YES_NO) 1L else if (reduceGoal) 1L else minCompletionValue.coerceIn(1L, safeTarget)
            val safeStartMin = if (anytimeToday) -1L else startMinuteOfDay.coerceIn(0L, 1425L)
            val safeEndMin = if (anytimeToday) -1L else endMinuteOfDay.coerceIn(safeStartMin + 15L, 1440L)
            val safeColorHex = colorHex.trim().takeIf { it.startsWith("#") && it.length in 4..9 } ?: "#22C55E"

            val docRef = db.collection("users").document(uid).collection("habits").document()
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().take(120),
                "description" to description.trim().take(400),
                "category" to category.ifBlank { "Study" }.take(40),
                "scheduleType" to scheduleType.name,
                "scheduledDays" to scheduledDays.take(7),
                "weeklyTargetCount" to weeklyTargetCount.coerceIn(1L, 7L),
                "targetValue" to safeTarget,
                "minCompletionValue" to safeMin,
                "unit" to safeUnit,
                "reduceGoal" to reduceGoal,
                "difficulty" to difficulty.name,
                "priority" to priority.name,
                "visibility" to visibility.name,
                "startMinuteOfDay" to safeStartMin,
                "endMinuteOfDay" to safeEndMin,
                "habitType" to habitType.name,
                "anytimeToday" to anytimeToday,
                "colorHex" to safeColorHex,
                "promptQuestion" to promptQuestion.trim().take(200),
                "stackAfterHabitId" to stackAfterHabitId.take(128),
                "paused" to false,
                "archived" to false,
                "currentStreak" to 0L,
                "bestStreak" to 0L,
                "startDateKey" to todayDateKey(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setHabitPausedOrArchived(
        habitId: String,
        paused: Boolean? = null,
        archived: Boolean? = null
    ): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/habits/$habitId"
        return try {
            val uid = requireUserId()
            val map = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (paused != null) map["paused"] = paused
            if (archived != null) map["archived"] = archived
            db.collection("users").document(uid).collection("habits").document(habitId).update(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateHabit(
        habitId: String,
        title: String,
        description: String,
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
        startMinuteOfDay: Long,
        endMinuteOfDay: Long,
        habitType: HabitType,
        anytimeToday: Boolean,
        colorHex: String,
        promptQuestion: String
    ): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/habits/$habitId"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Habit title must be 1-120 characters." }
            val safeUnit = if (habitType == HabitType.YES_NO) {
                unit.trim().ifBlank { "check-in" }.take(30)
            } else {
                unit.trim().also { require(it.isNotEmpty()) { "Measurable unit is required." } }.take(30)
            }
            val safeTarget = if (habitType == HabitType.YES_NO) 1L else targetValue.coerceIn(1L, 100000L)
            val safeMin = if (habitType == HabitType.YES_NO) 1L else if (reduceGoal) 1L else minCompletionValue.coerceIn(1L, safeTarget)
            val safeStartMin = if (anytimeToday) -1L else startMinuteOfDay.coerceIn(0L, 1425L)
            val safeEndMin = if (anytimeToday) -1L else endMinuteOfDay.coerceIn(safeStartMin + 15L, 1440L)
            val safeColorHex = colorHex.trim().takeIf { it.startsWith("#") && it.length in 4..9 } ?: "#22C55E"

            db.collection("users").document(uid).collection("habits").document(habitId)
                .update(
                    mapOf(
                        "title" to title.trim().take(120),
                        "description" to description.trim().take(400),
                        "category" to category.ifBlank { "Study" }.take(40),
                        "scheduleType" to scheduleType.name,
                        "scheduledDays" to scheduledDays.take(7),
                        "weeklyTargetCount" to weeklyTargetCount.coerceIn(1L, 7L),
                        "targetValue" to safeTarget,
                        "minCompletionValue" to safeMin,
                        "unit" to safeUnit,
                        "reduceGoal" to reduceGoal,
                        "difficulty" to difficulty.name,
                        "priority" to priority.name,
                        "startMinuteOfDay" to safeStartMin,
                        "endMinuteOfDay" to safeEndMin,
                        "habitType" to habitType.name,
                        "anytimeToday" to anytimeToday,
                        "colorHex" to safeColorHex,
                        "promptQuestion" to promptQuestion.trim().take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHabit(habitId: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/habits/$habitId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("habits").document(habitId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- IDEMPOTENT DAILY CHECK-IN, REST-DAY & MISSED HANDLER ---

    suspend fun recordCheckIn(
        habit: HabitItem,
        dateKey: String,
        newLoggedValue: Long,
        existingCheckIns: List<HabitCheckIn>,
        markRestDay: Boolean = false,
        markMissed: Boolean = false,
        editNote: String = "",
        confirmAtMostDone: Boolean = false
    ): Result<CheckInOutcome> {
        val checkInId = "${habit.id}_$dateKey"
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/checkins/$checkInId"
        return try {
            val uid = requireUserId()
            val safeValue = if (markMissed) 0L else newLoggedValue.coerceIn(0L, 100000L)
            val status = computeCheckInStatus(
                habit = habit,
                newLoggedValue = safeValue,
                markRestDay = markRestDay,
                markMissed = markMissed,
                confirmAtMostDone = confirmAtMostDone
            )

            val existing = existingCheckIns.firstOrNull { it.id == checkInId || (it.habitId == habit.id && it.dateKey == dateKey) }
            val checkInRef = db.collection("users").document(uid).collection("checkins").document(checkInId)
            val remoteSnap = if (existing == null) runCatching { checkInRef.get().await() }.getOrNull() else null
            val remoteExists = existing != null || (remoteSnap?.exists() == true)

            val previousValue = existing?.loggedValue ?: remoteSnap?.getLong("loggedValue") ?: 0L
            val wasCompleted = (existing?.status ?: remoteSnap?.getString("status")) == CheckInStatus.COMPLETED.name
            val currentEditCount = existing?.editCount ?: remoteSnap?.getLong("editCount") ?: 0L

            if (!remoteExists) {
                val payload = mapOf(
                    "userId" to uid,
                    "habitId" to habit.id,
                    "dateKey" to dateKey,
                    "loggedValue" to safeValue,
                    "targetValue" to habit.targetValue,
                    "status" to status.name,
                    "editCount" to 0L,
                    "lastEditNote" to editNote.ifBlank { null },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                checkInRef.set(payload).await()
            } else {
                val updateMap = mapOf(
                    "loggedValue" to safeValue,
                    "targetValue" to habit.targetValue,
                    "status" to status.name,
                    "editCount" to (currentEditCount + 1L),
                    "lastEditNote" to editNote.ifBlank { "Updated log to $safeValue ${habit.unit}" }.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                checkInRef.update(updateMap).await()
            }

            // Recompute streak including this updated check-in
            val simulatedCheckIn = HabitCheckIn(
                id = checkInId,
                userId = uid,
                habitId = habit.id,
                dateKey = dateKey,
                loggedValue = safeValue,
                targetValue = habit.targetValue,
                status = status.name
            )
            val byDate = existingCheckIns
                .filter { it.habitId == habit.id }
                .associateBy { it.dateKey }
                .toMutableMap()
            byDate[dateKey] = simulatedCheckIn
            val (newStreak, bestStreak) = computeStreak(habit, byDate)

            db.collection("users").document(uid).collection("habits").document(habit.id)
                .update(
                    mapOf(
                        "currentStreak" to newStreak,
                        "bestStreak" to bestStreak,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            Result.success(
                CheckInOutcome(
                    checkInId = checkInId,
                    status = status,
                    newStreak = newStreak,
                    bestStreak = bestStreak,
                    loggedDelta = (safeValue - previousValue).coerceAtLeast(0L),
                    newlyCompleted = (!wasCompleted && status == CheckInStatus.COMPLETED)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun undoHabitCheckIn(
        habit: HabitItem,
        dateKey: String,
        previousCheckIn: HabitCheckIn?,
        allCheckIns: List<HabitCheckIn>
    ): Result<Unit> {
        val checkInId = "${habit.id}_$dateKey"
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/checkins/$checkInId"
        return try {
            val uid = requireUserId()
            val checkInRef = db.collection("users").document(uid).collection("checkins").document(checkInId)
            val byDate = allCheckIns
                .filter { it.habitId == habit.id }
                .associateBy { it.dateKey }
                .toMutableMap()

            if (previousCheckIn == null) {
                checkInRef.delete().await()
                byDate.remove(dateKey)
            } else {
                val remoteSnap = runCatching { checkInRef.get().await() }.getOrNull()
                val currentEditCount = remoteSnap?.getLong("editCount") ?: previousCheckIn.editCount
                if (remoteSnap == null || !remoteSnap.exists()) {
                    val payload = mapOf(
                        "userId" to uid,
                        "habitId" to habit.id,
                        "dateKey" to dateKey,
                        "loggedValue" to previousCheckIn.loggedValue,
                        "targetValue" to habit.targetValue,
                        "status" to previousCheckIn.status,
                        "editCount" to 0L,
                        "lastEditNote" to "Reverted",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    checkInRef.set(payload).await()
                } else {
                    val updateMap = mapOf(
                        "loggedValue" to previousCheckIn.loggedValue,
                        "targetValue" to habit.targetValue,
                        "status" to previousCheckIn.status,
                        "editCount" to (currentEditCount + 1L),
                        "lastEditNote" to "Reverted",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    checkInRef.update(updateMap).await()
                }
                byDate[dateKey] = previousCheckIn
            }

            val (newStreak, bestStreak) = computeStreak(habit, byDate)
            db.collection("users").document(uid).collection("habits").document(habit.id)
                .update(
                    mapOf(
                        "currentStreak" to newStreak,
                        "bestStreak" to bestStreak,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
