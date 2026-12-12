package com.example.engines

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitDifficulty
import com.example.domain.model.HabitItem
import com.example.domain.model.HabitRoutine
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
        private val dateFormat = ThreadLocal.withInitial {
            SimpleDateFormat("yyyy-MM-dd", Locale.US)
        }

        fun todayDateKey(): String = dateFormat.get()!!.format(Date())

        fun dateKeyDaysAgo(daysAgo: Int): String {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
            return dateFormat.get()!!.format(cal.time)
        }

        fun dayOfWeekIso(dateKey: String = todayDateKey()): Long {
            val cal = Calendar.getInstance()
            val parsed = runCatching { dateFormat.get()!!.parse(dateKey) }.getOrNull()
            if (parsed != null) cal.time = parsed
            val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1..Sat=7
            return if (dow == Calendar.SUNDAY) 7L else (dow - 1L) // Mon=1..Sun=7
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

    fun observeRoutines(userId: String): Flow<List<HabitRoutine>> = flow {
        val path = "users/$userId/routines"
        db.collection("users").document(userId).collection("routines")
            .snapshots()
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { snap ->
                emit(snap.toObjects(HabitRoutine::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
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
        subtasks: List<String>
    ): Result<String> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Task title must be 1-120 characters." }
            val docRef = db.collection("users").document(uid).collection("tasks").document()
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().take(120),
                "notes" to notes.trim().take(1000),
                "category" to category.ifBlank { "Study" }.take(40),
                "priority" to priority.name,
                "dueDateMillis" to dueDateMillis.coerceAtLeast(0L),
                "completed" to false,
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
        stackAfterHabitId: String = ""
    ): Result<String> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/habits"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Habit title must be 1-120 characters." }
            require(unit.trim().isNotEmpty()) { "Measurable unit is required (Rule 2)." }
            val safeTarget = targetValue.coerceIn(1L, 100000L)
            val safeMin = minCompletionValue.coerceIn(1L, safeTarget)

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
                "unit" to unit.trim().take(30),
                "reduceGoal" to reduceGoal,
                "difficulty" to difficulty.name,
                "priority" to priority.name,
                "visibility" to visibility.name,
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

    // --- HABIT ROUTINES (Rule 3: No Duplicate Completions) ---

    suspend fun createRoutine(
        title: String,
        description: String,
        orderedHabitIds: List<String>,
        reminderTime: String
    ): Result<String> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/routines"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..100) { "Routine title must be 1-100 characters." }
            val docRef = db.collection("users").document(uid).collection("routines").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().take(100),
                    "description" to description.trim().take(300),
                    "orderedHabitIds" to orderedHabitIds.distinct().take(20),
                    "reminderTime" to reminderTime.take(20),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoutine(routineId: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/routines/$routineId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("routines").document(routineId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- IDEMPOTENT DAILY CHECK-IN & REST-DAY HANDLER (Rules 3, 11, 13, 14) ---

    suspend fun recordCheckIn(
        habit: HabitItem,
        dateKey: String,
        newLoggedValue: Long,
        existingCheckIns: List<HabitCheckIn>,
        markRestDay: Boolean = false,
        sourceRoutineId: String = "",
        editNote: String = ""
    ): Result<CheckInOutcome> {
        val checkInId = "${habit.id}_$dateKey"
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/checkins/$checkInId"
        return try {
            val uid = requireUserId()
            val safeValue = newLoggedValue.coerceIn(0L, 100000L)
            val status = when {
                markRestDay -> CheckInStatus.REST_DAY
                habit.reduceGoal -> {
                    if (safeValue <= habit.targetValue) CheckInStatus.COMPLETED else CheckInStatus.PARTIAL
                }
                safeValue >= habit.minCompletionValue -> CheckInStatus.COMPLETED
                safeValue > 0L -> CheckInStatus.PARTIAL
                else -> CheckInStatus.PENDING
            }

            val existing = existingCheckIns.firstOrNull { it.id == checkInId || (it.habitId == habit.id && it.dateKey == dateKey) }
            val previousValue = existing?.loggedValue ?: 0L
            val wasCompleted = existing?.status == CheckInStatus.COMPLETED.name
            val checkInRef = db.collection("users").document(uid).collection("checkins").document(checkInId)

            if (existing == null) {
                val payload = mapOf(
                    "userId" to uid,
                    "habitId" to habit.id,
                    "dateKey" to dateKey,
                    "loggedValue" to safeValue,
                    "targetValue" to habit.targetValue,
                    "status" to status.name,
                    "sourceRoutineId" to sourceRoutineId.ifBlank { null },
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
                    "sourceRoutineId" to sourceRoutineId.ifBlank { existing.sourceRoutineId.ifBlank { null } },
                    "editCount" to (existing.editCount + 1L),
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
}
