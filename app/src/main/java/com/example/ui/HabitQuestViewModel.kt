package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AccessibilityPrefs
import com.example.core.AiUiState
import com.example.core.OperationType
import com.example.core.PreferencesManager
import com.example.core.ThemeMode
import com.example.core.UiState
import com.example.core.handleFirestoreError
import com.example.domain.model.AuditLog
import com.example.domain.model.Challenge
import com.example.domain.model.ChallengeMembership
import com.example.domain.model.CheckInStatus
import com.example.domain.model.CollegeCommunity
import com.example.domain.model.Competition
import com.example.domain.model.CompetitionScope
import com.example.domain.model.Friendship
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitDifficulty
import com.example.domain.model.HabitItem
import com.example.domain.model.HabitRoutine
import com.example.domain.model.HabitTemplate
import com.example.domain.model.ModerationReport
import com.example.domain.model.NotificationItem
import com.example.domain.model.OrganiserRequest
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.PriorityLevel
import com.example.domain.model.PrivateAccountSettings
import com.example.domain.model.RewardRedemption
import com.example.domain.model.ScheduleType
import com.example.domain.model.StudyGroup
import com.example.domain.model.TaskItem
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.model.VerificationMode
import com.example.domain.model.VirtualRewardItem
import com.example.domain.model.VisibilityScope
import com.example.domain.model.XpLedgerEntry
import com.example.domain.model.XpSourceType
import com.example.engines.AiCoachRecommendationResult
import com.example.engines.AiCoachRepository
import com.example.engines.AiHabitSuggestion
import com.example.engines.Engine1IdentityRepository
import com.example.engines.Engine2TrackingRepository
import com.example.engines.Engine3CommunityRepository
import com.example.engines.Engine4GamificationRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AdminConsoleData(
    val organiserRequests: List<OrganiserRequest> = emptyList(),
    val reports: List<ModerationReport> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList()
)

data class HabitQuestDashboardData(
    val userId: String,
    val isAdmin: Boolean,
    val profile: UserProfile?,
    val privateSettings: PrivateAccountSettings?,
    val accessibilityPrefs: AccessibilityPrefs,
    val tasks: List<TaskItem>,
    val habits: List<HabitItem>,
    val routines: List<HabitRoutine>,
    val checkIns: List<HabitCheckIn>,
    val challenges: List<Challenge>,
    val challengeMemberships: List<ChallengeMembership>,
    val friendships: List<Friendship>,
    val studyGroups: List<StudyGroup>,
    val colleges: List<CollegeCommunity>,
    val competitions: List<Competition>,
    val xpLedger: List<XpLedgerEntry>,
    val redemptions: List<RewardRedemption>,
    val notifications: List<NotificationItem>,
    val publicLeaderboard: List<UserProfile>,
    val myOrganiserRequests: List<OrganiserRequest>,
    val myReports: List<ModerationReport>
) {
    val todayDateKey: String = Engine2TrackingRepository.todayDateKey()

    val todayCheckInMap: Map<String, HabitCheckIn> = checkIns
        .filter { it.dateKey == todayDateKey }
        .associateBy { it.habitId }

    val activeHabits: List<HabitItem> = habits.filter { !it.archived }

    val todayScheduledHabits: List<HabitItem> = activeHabits.filter {
        Engine2TrackingRepository.isHabitScheduledForDate(it, todayDateKey)
    }

    val todayCompletedHabitCount: Int = todayScheduledHabits.count { habit ->
        val status = CheckInStatus.fromRaw(todayCheckInMap[habit.id]?.status)
        status == CheckInStatus.COMPLETED || status == CheckInStatus.REST_DAY
    }

    val todayHabitCompletionPercent: Int = if (todayScheduledHabits.isEmpty()) 0 else {
        (todayCompletedHabitCount * 100) / todayScheduledHabits.size
    }

    val todayEarnedXp: Long = xpLedger
        .filter { entry ->
            val ts = entry.createdAt?.toDate() ?: return@filter false
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(ts) == todayDateKey
        }
        .sumOf { it.xpDelta }

    val bestStreakAcrossHabits: Long = habits.maxOfOrNull { it.bestStreak } ?: 0L
    val completedTaskCount: Int = tasks.count { it.completed }
    val completedChallengeCount: Int = challengeMemberships.count { it.status == "COMPLETED" }
    val unreadNotificationCount: Int = notifications.count { !it.read }
}

private data class IdentityGroup(
    val profile: UserProfile?,
    val settings: PrivateAccountSettings?,
    val prefs: AccessibilityPrefs,
    val myRequests: List<OrganiserRequest>,
    val myReports: List<ModerationReport>
)

private data class TrackingGroup(
    val tasks: List<TaskItem>,
    val habits: List<HabitItem>,
    val routines: List<HabitRoutine>,
    val checkIns: List<HabitCheckIn>
)

private data class CommunityGroup(
    val challenges: List<Challenge>,
    val memberships: List<ChallengeMembership>,
    val friendships: List<Friendship>,
    val groups: List<StudyGroup>,
    val colleges: List<CollegeCommunity>,
    val competitions: List<Competition>
)

private data class GamificationGroup(
    val ledger: List<XpLedgerEntry>,
    val redemptions: List<RewardRedemption>,
    val notifications: List<NotificationItem>,
    val leaderboard: List<UserProfile>
)

class HabitQuestViewModel(
    private val currentUserId: String,
    private val engine1: Engine1IdentityRepository,
    private val engine2: Engine2TrackingRepository,
    private val engine3: Engine3CommunityRepository,
    private val engine4: Engine4GamificationRepository,
    private val aiCoachRepo: AiCoachRepository,
    private val prefsManager: PreferencesManager,
    private val auth: FirebaseAuth = Firebase.auth
) : ViewModel() {

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _studentSearchResults = MutableStateFlow<List<UserProfile>>(emptyList())
    val studentSearchResults: StateFlow<List<UserProfile>> = _studentSearchResults.asStateFlow()

    private val _isSearchingStudents = MutableStateFlow(false)
    val isSearchingStudents: StateFlow<Boolean> = _isSearchingStudents.asStateFlow()

    private val _aiCoachState = MutableStateFlow<AiUiState<AiCoachRecommendationResult>>(AiUiState.Idle)
    val aiCoachState: StateFlow<AiUiState<AiCoachRecommendationResult>> = _aiCoachState.asStateFlow()

    private val _adminConsoleState = MutableStateFlow<UiState<AdminConsoleData>>(UiState.Loading)
    val adminConsoleState: StateFlow<UiState<AdminConsoleData>> = _adminConsoleState.asStateFlow()

    private val _exportedJson = MutableStateFlow<String?>(null)
    val exportedJson: StateFlow<String?> = _exportedJson.asStateFlow()

    private val identityFlow: Flow<IdentityGroup> = combine(
        engine1.observeProfile(currentUserId),
        engine1.observePrivateSettings(currentUserId),
        prefsManager.accessibilityPrefs,
        engine1.observeMyOrganiserRequests(currentUserId),
        engine3.observeMyReports(currentUserId)
    ) { profile, settings, prefs, requests, reports ->
        IdentityGroup(profile, settings, prefs, requests, reports)
    }

    private val trackingFlow: Flow<TrackingGroup> = combine(
        engine2.observeTasks(currentUserId),
        engine2.observeHabits(currentUserId),
        engine2.observeRoutines(currentUserId),
        engine2.observeCheckIns(currentUserId)
    ) { tasks, habits, routines, checkIns ->
        TrackingGroup(tasks, habits, routines, checkIns)
    }

    private val communityFlow: Flow<CommunityGroup> = combine(
        engine3.observePublicChallenges(),
        engine3.observeMyChallengeMemberships(currentUserId),
        engine3.observeFriendships(currentUserId),
        engine3.observeMyGroups(currentUserId),
        combine(engine3.observeVerifiedColleges(), engine3.observeCompetitions()) { c, comp -> c to comp }
    ) { challenges, memberships, friendships, groups, collegeCompPair ->
        CommunityGroup(
            challenges = challenges,
            memberships = memberships,
            friendships = friendships,
            groups = groups,
            colleges = collegeCompPair.first,
            competitions = collegeCompPair.second
        )
    }

    private val gamificationFlow: Flow<GamificationGroup> = combine(
        engine4.observeXpLedger(currentUserId),
        engine4.observeRedemptions(currentUserId),
        engine4.observeNotifications(currentUserId),
        engine4.observePublicLeaderboard()
    ) { ledger, redemptions, notifications, leaderboard ->
        GamificationGroup(ledger, redemptions, notifications, leaderboard)
    }

    val uiState: StateFlow<UiState<HabitQuestDashboardData>> = combine(
        identityFlow,
        trackingFlow,
        communityFlow,
        gamificationFlow
    ) { idGroup, trkGroup, comGroup, gamGroup ->
        val currentEmail = auth.currentUser?.email.orEmpty()
        val isAdminUser = idGroup.profile?.role == UserRole.ADMIN.name ||
            currentEmail.equals("pardhasaradhikilli273@gmail.com", ignoreCase = true)

        HabitQuestDashboardData(
            userId = currentUserId,
            isAdmin = isAdminUser,
            profile = idGroup.profile,
            privateSettings = idGroup.settings,
            accessibilityPrefs = idGroup.prefs,
            tasks = trkGroup.tasks.sortedWith(compareBy<TaskItem> { it.completed }.thenBy { it.dueDateMillis }),
            habits = trkGroup.habits.sortedByDescending { it.currentStreak },
            routines = trkGroup.routines,
            checkIns = trkGroup.checkIns,
            challenges = comGroup.challenges,
            challengeMemberships = comGroup.memberships,
            friendships = comGroup.friendships,
            studyGroups = comGroup.groups,
            colleges = comGroup.colleges,
            competitions = comGroup.competitions,
            xpLedger = gamGroup.ledger.sortedByDescending { it.createdAt?.seconds ?: 0L },
            redemptions = gamGroup.redemptions,
            notifications = gamGroup.notifications.sortedByDescending { it.createdAt?.seconds ?: 0L },
            publicLeaderboard = gamGroup.leaderboard,
            myOrganiserRequests = idGroup.myRequests,
            myReports = idGroup.myReports
        )
    }
        .map<HabitQuestDashboardData, UiState<HabitQuestDashboardData>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            handleFirestoreError(fsError ?: error, OperationType.LIST, "dashboard_combined")
            emit(UiState.Error(fsError?.localizedMessage ?: error.localizedMessage ?: "Unable to sync your HabitQuest workspace."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            val user = auth.currentUser
            if (user != null && user.uid == currentUserId) {
                engine1.ensureAccountInitialized(user)
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun dismissExportedJson() {
        _exportedJson.value = null
    }

    private fun currentData(): HabitQuestDashboardData? =
        (uiState.value as? UiState.Success)?.data

    // --- ENGINE 2 + 3 + 4 UNIFIED ACTIVITY PIPELINE (Section 13.1) ---

    fun logHabitCheckIn(
        habit: HabitItem,
        loggedValue: Long,
        markRestDay: Boolean = false,
        sourceRoutineId: String = "",
        editNote: String = ""
    ) {
        val data = currentData() ?: return
        val profile = data.profile ?: return
        viewModelScope.launch {
            val dateKey = data.todayDateKey
            val outcomeResult = engine2.recordCheckIn(
                habit = habit,
                dateKey = dateKey,
                newLoggedValue = loggedValue,
                existingCheckIns = data.checkIns,
                markRestDay = markRestDay,
                sourceRoutineId = sourceRoutineId,
                editNote = editNote
            )
            outcomeResult.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not log check-in."
                return@launch
            }
            val outcome = outcomeResult.getOrThrow()

            if (markRestDay) {
                _snackbarMessage.value = "Rest day saved for ${habit.title} — streak preserved at ${outcome.newStreak}!"
                return@launch
            }

            // 1) Engine 3: contribute verified activity to matching active challenges (without duplicate XP)
            var newlyCompletedChallenges: List<ChallengeMembership> = emptyList()
            if (outcome.loggedDelta > 0L || outcome.newlyCompleted) {
                val contributionDelta = if (outcome.loggedDelta > 0L) outcome.loggedDelta else loggedValue.coerceAtLeast(1L)
                engine3.applyEligibleActivityToChallenges(
                    unit = habit.unit,
                    deltaAmount = contributionDelta,
                    dateKey = dateKey,
                    activeMemberships = data.challengeMemberships
                ).onSuccess { completedList ->
                    newlyCompletedChallenges = completedList
                }
            }

            // 2) Engine 4: award XP ONCE for this checkInId (GAM-18 / Rule 4 / Rule 13)
            val xpAmount = if (outcome.status == CheckInStatus.COMPLETED) {
                PlatformCatalogs.XP_PER_HABIT_CHECKIN
            } else if (outcome.status == CheckInStatus.PARTIAL) {
                PlatformCatalogs.XP_PER_PARTIAL_CHECKIN
            } else 0L

            var updatedProfile = profile
            var runningTodayXp = data.todayEarnedXp
            val notes = mutableListOf<String>()

            if (xpAmount > 0L) {
                val coinAmount = if (outcome.status == CheckInStatus.COMPLETED) PlatformCatalogs.COINS_PER_HABIT else 2L
                engine4.awardXpOnce(
                    currentProfile = updatedProfile,
                    sourceType = XpSourceType.CHECKIN,
                    sourceId = outcome.checkInId,
                    description = "Habit: ${habit.title} ($loggedValue ${habit.unit})",
                    requestedXp = xpAmount,
                    requestedCoins = coinAmount,
                    todayEarnedXp = runningTodayXp
                ).onSuccess { res ->
                    if (res.awarded) {
                        updatedProfile = updatedProfile.copy(
                            xp = updatedProfile.xp + res.xpAdded,
                            coins = updatedProfile.coins + res.coinsAdded,
                            level = res.newLevel
                        )
                        runningTodayXp += res.xpAdded
                        notes.add("+${res.xpAdded} XP")
                    } else if (sourceRoutineId.isNotBlank()) {
                        notes.add("Routine step synced (already credited once)")
                    }
                }
            }

            // 3) Streak milestone bonus (3, 7, 14, 30 days) — awarded once per milestone
            if (outcome.newlyCompleted && outcome.newStreak in listOf(3L, 7L, 14L, 30L)) {
                engine4.awardXpOnce(
                    currentProfile = updatedProfile,
                    sourceType = XpSourceType.STREAK,
                    sourceId = "${habit.id}_streak_${outcome.newStreak}",
                    description = "${outcome.newStreak}-day streak on ${habit.title}",
                    requestedXp = PlatformCatalogs.XP_STREAK_BONUS,
                    requestedCoins = 10L,
                    todayEarnedXp = runningTodayXp
                ).onSuccess { res ->
                    if (res.awarded) {
                        updatedProfile = updatedProfile.copy(
                            xp = updatedProfile.xp + res.xpAdded,
                            coins = updatedProfile.coins + res.coinsAdded,
                            level = res.newLevel
                        )
                        runningTodayXp += res.xpAdded
                        notes.add("${outcome.newStreak}d Streak Bonus +${res.xpAdded} XP!")
                    }
                }
            }

            // 4) Challenge completion reward (once per challenge)
            for (completed in newlyCompletedChallenges) {
                engine4.awardXpOnce(
                    currentProfile = updatedProfile,
                    sourceType = XpSourceType.CHALLENGE,
                    sourceId = completed.challengeId,
                    description = "Completed challenge: ${completed.challengeTitle}",
                    requestedXp = completed.xpReward.coerceIn(10L, 400L),
                    requestedCoins = 20L,
                    todayEarnedXp = runningTodayXp
                ).onSuccess { res ->
                    if (res.awarded) {
                        updatedProfile = updatedProfile.copy(
                            xp = updatedProfile.xp + res.xpAdded,
                            coins = updatedProfile.coins + res.coinsAdded,
                            level = res.newLevel
                        )
                        runningTodayXp += res.xpAdded
                        notes.add("Challenge Complete +${res.xpAdded} XP!")
                    }
                }
            }

            val statusLabel = if (outcome.status == CheckInStatus.COMPLETED) "Completed" else "Progress saved"
            val summary = if (notes.isEmpty()) "$statusLabel: ${habit.title}" else "$statusLabel (${notes.joinToString(" · ")})"
            _snackbarMessage.value = summary
        }
    }

    /**
     * Rule 3: Completing a routine step records the underlying habit check-in idempotently.
     */
    fun completeRoutineStep(routine: HabitRoutine, habit: HabitItem) {
        logHabitCheckIn(
            habit = habit,
            loggedValue = habit.targetValue,
            markRestDay = false,
            sourceRoutineId = routine.id,
            editNote = "Completed via routine: ${routine.title}"
        )
    }

    // --- TASKS (Separate Logic from Habits - Rule 1) ---

    fun createTask(
        title: String,
        notes: String,
        category: String,
        priority: PriorityLevel,
        dueDateMillis: Long,
        subtasks: List<String>
    ) {
        viewModelScope.launch {
            engine2.createTask(title, notes, category, priority, dueDateMillis, subtasks)
                .onSuccess { _snackbarMessage.value = "Task \"$title\" added." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create task." }
        }
    }

    fun toggleTaskCompleted(task: TaskItem, completed: Boolean) {
        val data = currentData() ?: return
        val profile = data.profile
        viewModelScope.launch {
            engine2.toggleTaskCompleted(task, completed)
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Failed to update task."
                    return@launch
                }
            if (completed && profile != null) {
                engine4.awardXpOnce(
                    currentProfile = profile,
                    sourceType = XpSourceType.TASK,
                    sourceId = task.id,
                    description = "Task done: ${task.title}",
                    requestedXp = PlatformCatalogs.XP_PER_TASK,
                    requestedCoins = PlatformCatalogs.COINS_PER_TASK,
                    todayEarnedXp = data.todayEarnedXp
                ).onSuccess { res ->
                    _snackbarMessage.value = if (res.awarded) {
                        "Task completed! +${res.xpAdded} XP · +${res.coinsAdded} Coins"
                    } else {
                        "Task marked completed."
                    }
                }
            } else {
                _snackbarMessage.value = if (completed) "Task completed." else "Task reopened."
            }
        }
    }

    fun toggleSubtask(task: TaskItem, subtask: String) {
        viewModelScope.launch {
            engine2.toggleSubtask(task, subtask)
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not update subtask." }
        }
    }

    fun rescheduleTask(taskId: String, newDueDateMillis: Long) {
        viewModelScope.launch {
            engine2.rescheduleTask(taskId, newDueDateMillis)
                .onSuccess { _snackbarMessage.value = "Task rescheduled." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not reschedule task." }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            engine2.deleteTask(taskId)
                .onSuccess { _snackbarMessage.value = "Task deleted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete task." }
        }
    }

    // --- HABITS & ROUTINES ---

    fun createHabit(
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
    ) {
        viewModelScope.launch {
            engine2.createHabit(
                title = title,
                description = description,
                category = category,
                scheduleType = scheduleType,
                scheduledDays = scheduledDays,
                weeklyTargetCount = weeklyTargetCount,
                targetValue = targetValue,
                minCompletionValue = minCompletionValue,
                unit = unit,
                reduceGoal = reduceGoal,
                difficulty = difficulty,
                priority = priority,
                visibility = visibility,
                stackAfterHabitId = stackAfterHabitId
            ).onSuccess { _snackbarMessage.value = "Habit \"$title\" created!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create habit." }
        }
    }

    fun addHabitFromTemplate(template: HabitTemplate) {
        createHabit(
            title = template.title,
            description = template.description,
            category = template.category,
            scheduleType = ScheduleType.DAILY,
            scheduledDays = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
            weeklyTargetCount = 7L,
            targetValue = template.targetValue,
            minCompletionValue = template.minCompletionValue,
            unit = template.unit,
            reduceGoal = template.reduceGoal,
            difficulty = template.difficulty,
            priority = PriorityLevel.MEDIUM,
            visibility = VisibilityScope.PRIVATE
        )
    }

    fun addHabitFromAiSuggestion(suggestion: AiHabitSuggestion) {
        createHabit(
            title = suggestion.title,
            description = suggestion.rationale,
            category = suggestion.category,
            scheduleType = ScheduleType.DAILY,
            scheduledDays = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
            weeklyTargetCount = 7L,
            targetValue = suggestion.targetValue,
            minCompletionValue = (suggestion.targetValue / 2L).coerceAtLeast(1L),
            unit = suggestion.unit,
            reduceGoal = false,
            difficulty = HabitDifficulty.MEDIUM,
            priority = PriorityLevel.MEDIUM,
            visibility = VisibilityScope.PRIVATE
        )
    }

    fun toggleHabitPaused(habit: HabitItem) {
        viewModelScope.launch {
            val next = !habit.paused
            engine2.setHabitPausedOrArchived(habit.id, paused = next)
                .onSuccess { _snackbarMessage.value = if (next) "Habit paused." else "Habit resumed." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Update failed." }
        }
    }

    fun archiveHabit(habit: HabitItem) {
        viewModelScope.launch {
            engine2.setHabitPausedOrArchived(habit.id, archived = true)
                .onSuccess { _snackbarMessage.value = "Habit archived (history preserved)." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Archive failed." }
        }
    }

    fun createRoutine(title: String, description: String, orderedHabitIds: List<String>, reminderTime: String) {
        viewModelScope.launch {
            engine2.createRoutine(title, description, orderedHabitIds, reminderTime)
                .onSuccess { _snackbarMessage.value = "Routine \"$title\" created." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not create routine." }
        }
    }

    fun deleteRoutine(routineId: String) {
        viewModelScope.launch {
            engine2.deleteRoutine(routineId)
                .onSuccess { _snackbarMessage.value = "Routine removed." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not remove routine." }
        }
    }

    // --- CHALLENGES, SOCIAL, GROUPS & CAMPUS (Engine 3) ---

    fun joinChallenge(challenge: Challenge) {
        viewModelScope.launch {
            engine3.joinChallenge(challenge)
                .onSuccess { _snackbarMessage.value = "Joined \"${challenge.title}\"!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not join challenge." }
        }
    }

    fun leaveChallenge(challengeId: String) {
        viewModelScope.launch {
            engine3.leaveChallenge(challengeId)
                .onSuccess { _snackbarMessage.value = "Left challenge." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not leave challenge." }
        }
    }

    fun createChallenge(
        title: String,
        description: String,
        category: String,
        targetValue: Long,
        unit: String,
        durationDays: Long,
        visibility: String,
        verificationMode: VerificationMode,
        rulesSummary: String,
        officialCollegeRequested: Boolean
    ) {
        val profile = currentData()?.profile ?: return
        viewModelScope.launch {
            engine3.createChallenge(
                profile = profile,
                title = title,
                description = description,
                category = category,
                targetValue = targetValue,
                unit = unit,
                durationDays = durationDays,
                visibility = visibility,
                verificationMode = verificationMode,
                rulesSummary = rulesSummary,
                officialCollegeRequested = officialCollegeRequested
            ).onSuccess {
                _snackbarMessage.value = "Challenge published!"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not publish challenge."
            }
        }
    }

    fun searchStudents(query: String) {
        viewModelScope.launch {
            _isSearchingStudents.value = true
            engine1.searchPublicStudents(query)
                .onSuccess { _studentSearchResults.value = it }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Search failed." }
            _isSearchingStudents.value = false
        }
    }

    fun sendFriendRequest(target: UserProfile) {
        val profile = currentData()?.profile ?: return
        viewModelScope.launch {
            engine3.sendFriendRequest(profile, target)
                .onSuccess { _snackbarMessage.value = "Friend request sent to ${target.displayName}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not send request." }
        }
    }

    fun respondFriendRequest(friendshipId: String, accept: Boolean) {
        viewModelScope.launch {
            engine3.respondFriendRequest(friendshipId, accept)
                .onSuccess { _snackbarMessage.value = if (accept) "Friend request accepted!" else "Request declined." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    fun createStudyGroup(name: String, description: String, goalTitle: String, goalTarget: Long, goalUnit: String) {
        viewModelScope.launch {
            engine3.createStudyGroup(name, description, goalTitle, goalTarget, goalUnit)
                .onSuccess { _snackbarMessage.value = "Private group \"$name\" created." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create group." }
        }
    }

    fun contributeGroupGoal(groupId: String, amount: Long) {
        viewModelScope.launch {
            engine3.contributeGroupGoal(groupId, amount)
                .onSuccess { _snackbarMessage.value = "Added +$amount to shared group goal!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to contribute." }
        }
    }

    fun createCompetition(
        title: String,
        description: String,
        scope: CompetitionScope,
        rulesSummary: String,
        targetUnit: String
    ) {
        val profile = currentData()?.profile ?: return
        viewModelScope.launch {
            engine3.createCompetition(profile, title, description, scope, rulesSummary, targetUnit)
                .onSuccess { _snackbarMessage.value = "Competition \"$title\" created!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create competition." }
        }
    }

    fun joinCompetition(competitionId: String) {
        viewModelScope.launch {
            engine3.joinCompetition(competitionId)
                .onSuccess { _snackbarMessage.value = "Registered for competition!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Registration failed." }
        }
    }

    fun submitReportOrAppeal(targetType: String, targetId: String, reason: String, details: String) {
        viewModelScope.launch {
            engine3.submitReportOrAppeal(targetType, targetId, reason, details)
                .onSuccess { _snackbarMessage.value = "Submitted for moderation review." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Submission failed." }
        }
    }

    // --- GAMIFICATION, REWARDS & AI COACH ---

    fun redeemVirtualReward(reward: VirtualRewardItem) {
        val profile = currentData()?.profile ?: return
        viewModelScope.launch {
            engine4.redeemVirtualReward(profile, reward)
                .onSuccess { _snackbarMessage.value = "Unlocked ${reward.title}!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not redeem reward." }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch {
            engine4.markNotificationRead(notifId)
        }
    }

    fun generateAiCoachRecommendations(focusArea: String) {
        val data = currentData() ?: return
        viewModelScope.launch {
            _aiCoachState.value = AiUiState.Loading
            aiCoachRepo.generateHabitRecommendations(
                profile = data.profile,
                privateSettings = data.privateSettings,
                habits = data.habits,
                completionRatePercent = data.todayHabitCompletionPercent,
                focusAreaOverride = focusArea
            ).onSuccess { result ->
                _aiCoachState.value = AiUiState.Success(result)
            }.onFailure { err ->
                _aiCoachState.value = AiUiState.Error(err.localizedMessage ?: "AI Coach is temporarily unavailable.")
            }
        }
    }

    // --- ENGINE 1 PROFILE, PRIVACY, ORGANISER APPLICATION & ADMIN ---

    fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        collegeName: String,
        department: String,
        hostel: String,
        academicYear: String,
        goals: List<String>,
        visibility: VisibilityScope,
        leaderboardOptIn: Boolean,
        avatarColorHex: String
    ) {
        viewModelScope.launch {
            engine1.updateProfile(
                displayName = displayName,
                username = username,
                bio = bio,
                collegeName = collegeName,
                department = department,
                hostel = hostel,
                academicYear = academicYear,
                goals = goals,
                visibility = visibility,
                leaderboardOptIn = leaderboardOptIn,
                avatarColorHex = avatarColorHex
            ).onSuccess { _snackbarMessage.value = "Profile updated." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not update profile." }
        }
    }

    fun updatePrivateSettings(
        aiEnabled: Boolean,
        aiShareHabits: Boolean,
        aiShareStats: Boolean,
        habitReminders: Boolean,
        taskReminders: Boolean,
        socialNotifs: Boolean,
        quietStart: Long,
        quietEnd: Long
    ) {
        viewModelScope.launch {
            engine1.updatePrivateSettings(
                aiEnabled = aiEnabled,
                aiShareHabits = aiShareHabits,
                aiShareStats = aiShareStats,
                habitReminders = habitReminders,
                taskReminders = taskReminders,
                socialNotifs = socialNotifs,
                quietStart = quietStart,
                quietEnd = quietEnd
            ).onSuccess { _snackbarMessage.value = "Privacy & notification preferences saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save preferences." }
        }
    }

    fun setDeactivated(deactivated: Boolean) {
        viewModelScope.launch {
            engine1.setDeactivated(deactivated)
                .onSuccess {
                    _snackbarMessage.value = if (deactivated) "Account paused/deactivated." else "Account reactivated!"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Operation failed." }
        }
    }

    fun setTextScale(scale: Float) {
        viewModelScope.launch { prefsManager.setTextScale(scale) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsManager.setThemeMode(mode) }
    }

    fun submitOrganiserRequest(college: CollegeCommunity, reason: String) {
        val profile = currentData()?.profile ?: return
        viewModelScope.launch {
            engine1.submitOrganiserRequest(
                userName = profile.displayName.ifBlank { profile.username },
                collegeId = college.id,
                collegeName = college.name,
                reason = reason
            ).onSuccess { _snackbarMessage.value = "Organiser application sent for admin verification." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Application failed." }
        }
    }

    fun exportPersonalData() {
        val data = currentData() ?: return
        viewModelScope.launch {
            engine1.exportPersonalDataJson(
                profile = data.profile,
                taskCount = data.tasks.size,
                habitCount = data.habits.size,
                checkInCount = data.checkIns.size
            ).onSuccess { _exportedJson.value = it }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Export failed." }
        }
    }

    fun loadAdminConsole() {
        viewModelScope.launch {
            _adminConsoleState.value = UiState.Loading
            val queueRes = engine4.loadAdminQueue()
            val logsRes = engine4.loadAuditLogs()
            if (queueRes.isSuccess) {
                val (reqs, reps) = queueRes.getOrThrow()
                _adminConsoleState.value = UiState.Success(
                    AdminConsoleData(
                        organiserRequests = reqs,
                        reports = reps,
                        auditLogs = logsRes.getOrDefault(emptyList())
                    )
                )
            } else {
                _adminConsoleState.value = UiState.Error(
                    queueRes.exceptionOrNull()?.localizedMessage ?: "Admin access required."
                )
            }
        }
    }

    fun reviewOrganiserRequest(req: OrganiserRequest, approve: Boolean) {
        viewModelScope.launch {
            engine4.approveOrganiserRequest(req, approve)
                .onSuccess {
                    _snackbarMessage.value = if (approve) "Organiser approved & logged!" else "Request rejected & logged."
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Review failed." }
        }
    }

    fun resolveReport(report: ModerationReport, status: String, note: String) {
        viewModelScope.launch {
            engine4.resolveReport(report, status, note)
                .onSuccess {
                    _snackbarMessage.value = "Report marked $status & audit logged."
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Resolution failed." }
        }
    }
}
