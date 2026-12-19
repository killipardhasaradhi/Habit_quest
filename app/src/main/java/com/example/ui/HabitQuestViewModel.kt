package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AccessibilityPrefs
import com.example.core.AiUiState
import com.example.core.CompletionChime
import com.example.core.ConnectivityMonitor
import com.example.core.DataExportFormatter
import com.example.core.FocusTimerController
import com.example.core.FocusTrack
import com.example.core.ImageUtils
import com.example.core.OperationType
import com.example.core.PreferencesManager
import com.example.core.ReminderEngine
import com.example.core.ReminderKind
import com.example.core.ReminderRuntimeConfig
import com.example.core.ReminderSchedule
import com.example.core.ThemeMode
import com.example.core.UiState
import com.example.core.handleFirestoreError
import com.example.core.reauthenticateWithGoogle
import com.example.widget.WidgetSnapshotStore
import com.example.domain.model.AuditLog
import com.example.domain.model.CampusVerificationRequest
import com.example.domain.model.Challenge
import com.example.domain.model.ChallengeMembership
import com.example.domain.model.CheckInStatus
import com.example.domain.model.CollegeCommunity
import com.example.domain.model.CollegeMembershipRequest
import com.example.domain.model.Competition
import com.example.domain.model.CompetitionScope
import com.example.domain.model.EvidenceSubmission
import com.example.domain.model.Friendship
import com.example.domain.model.GroupChallenge
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitDifficulty
import com.example.domain.model.HabitItem
import com.example.domain.model.HabitType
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import com.example.widget.HabitQuestWidgetProvider
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class FocusTimerUiState(
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val isCompleted: Boolean = false,
    val isAlarmRinging: Boolean = false,
    val focusTrack: FocusTrack = FocusTrack.SOFT_PIANO,
    val focusVolume: Float = 0.7f,
    val isPreviewingMusic: Boolean = false,
    val completionChime: CompletionChime = CompletionChime.CRYSTAL_CHIME,
    val customLabel: String = "",
    val linkedItemTitle: String? = null,
    val completedSessionsToday: Int = 0
)

data class AdminConsoleData(
    val organiserRequests: List<OrganiserRequest> = emptyList(),
    val campusRequests: List<CampusVerificationRequest> = emptyList(),
    val collegeMembershipRequests: List<CollegeMembershipRequest> = emptyList(),
    val verifiedColleges: List<CollegeCommunity> = emptyList(),
    val reports: List<ModerationReport> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val allChallenges: List<Challenge> = emptyList(),
    val allUsers: List<UserProfile> = emptyList()
)

data class CelebrationEvent(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val subtitle: String,
    val xpDelta: Long = 0L,
    val coinsDelta: Long = 0L
)

enum class OnboardingTimeWindow(
    val label: String,
    val detail: String,
    val startMinute: Long,
    val endMinute: Long,
    val anytime: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int
) {
    MORNING("Morning", "7:00 – 8:00 AM", 7 * 60L, 8 * 60L, false, 7, 0),
    AFTERNOON("Afternoon", "2:00 – 3:00 PM", 14 * 60L, 15 * 60L, false, 14, 0),
    EVENING("Evening", "7:00 – 8:00 PM", 19 * 60L, 20 * 60L, false, 19, 0),
    ANYTIME("Anytime", "Flexible today", -1L, -1L, true, 9, 0)
}

data class OnboardingHabitTemplate(
    val id: String,
    val title: String,
    val category: String,
    val unit: String,
    val targetValue: Long,
    val colorHex: String
) {
    companion object {
        fun starters(): List<OnboardingHabitTemplate> = listOf(
            OnboardingHabitTemplate("study", "Focused Study", "Study", "check-in", 1L, "#22C55E"),
            OnboardingHabitTemplate("move", "Workout or Walk", "Health", "check-in", 1L, "#38BDF8"),
            OnboardingHabitTemplate("read", "Read 20 Pages", "Reading", "pages", 20L, "#F59E0B"),
            OnboardingHabitTemplate("water", "Drink Water", "Wellness", "check-in", 1L, "#10B981"),
            OnboardingHabitTemplate("plan", "Evening Plan", "Routine", "check-in", 1L, "#A855F7")
        )
    }
}

sealed class UndoTarget {
    data class Task(val task: TaskItem) : UndoTarget()
    data class Habit(
        val habit: HabitItem,
        val dateKey: String,
        val previousCheckIn: HabitCheckIn?
    ) : UndoTarget()
}

data class UndoBannerEvent(
    val id: Long = System.currentTimeMillis(),
    val message: String,
    val target: UndoTarget
)

data class HabitQuestDashboardData(
    val userId: String,
    val isAdmin: Boolean,
    val profile: UserProfile?,
    val privateSettings: PrivateAccountSettings?,
    val accessibilityPrefs: AccessibilityPrefs,
    val reminderSchedules: List<ReminderSchedule>,
    val tasks: List<TaskItem>,
    val habits: List<HabitItem>,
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
    val myCampusRequests: List<CampusVerificationRequest>,
    val myReports: List<ModerationReport>,
    val todayDateKey: String = Engine2TrackingRepository.todayDateKey()
) {

    val todayCheckInMap: Map<String, HabitCheckIn> = checkIns
        .filter { it.dateKey == todayDateKey }
        .associateBy { it.habitId }

    val reminderByItemId: Map<String, ReminderSchedule> = reminderSchedules
        .associateBy { it.itemId }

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

    val todayEarnedXp: Long = run {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        xpLedger
            .filter { entry ->
                val ts = entry.createdAt?.toDate() ?: return@filter false
                dateFmt.format(ts) == todayDateKey
            }
            .sumOf { it.xpDelta }
    }

    val bestStreakAcrossHabits: Long = habits.maxOfOrNull { it.bestStreak } ?: 0L
    val completedTaskCount: Int = tasks.count { it.completed }
    val completedChallengeCount: Int = challengeMemberships.count { it.status == "COMPLETED" }
    val unreadNotificationCount: Int = notifications.count { !it.read }
}

private data class IdentityGroup(
    val profile: UserProfile?,
    val settings: PrivateAccountSettings?,
    val prefs: AccessibilityPrefs,
    val reminders: List<ReminderSchedule>,
    val myRequests: List<OrganiserRequest>,
    val myReports: List<ModerationReport>
)

private data class TrackingGroup(
    val tasks: List<TaskItem>,
    val habits: List<HabitItem>,
    val checkIns: List<HabitCheckIn>
)

private data class CommunityGroup(
    val challenges: List<Challenge>,
    val memberships: List<ChallengeMembership>,
    val friendships: List<Friendship>,
    val groups: List<StudyGroup>,
    val colleges: List<CollegeCommunity>,
    val competitions: List<Competition>,
    val myCampusRequests: List<CampusVerificationRequest>
)

private data class GamificationGroup(
    val ledger: List<XpLedgerEntry>,
    val redemptions: List<RewardRedemption>,
    val notifications: List<NotificationItem>,
    val leaderboard: List<UserProfile>
)

class HabitQuestViewModel(
    private val appContext: Context,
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

    private val _undoBannerEvent = MutableStateFlow<UndoBannerEvent?>(null)
    val undoBannerEvent: StateFlow<UndoBannerEvent?> = _undoBannerEvent.asStateFlow()

    val onboardingCompleted: StateFlow<Boolean> = prefsManager.onboardingCompleted
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = true
        )

    private val _celebrationEvent = MutableStateFlow<CelebrationEvent?>(null)
    val celebrationEvent: StateFlow<CelebrationEvent?> = _celebrationEvent.asStateFlow()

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

    private val _isUploadingPhoto = MutableStateFlow(false)
    val isUploadingPhoto: StateFlow<Boolean> = _isUploadingPhoto.asStateFlow()

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId.asStateFlow()

    val focusTimerState: StateFlow<FocusTimerUiState> = FocusTimerController.state

    val isOnline: StateFlow<Boolean> = ConnectivityMonitor.observeIsOnline(appContext)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ConnectivityMonitor.isCurrentlyOnline(appContext)
        )

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _todayDateKey = MutableStateFlow(Engine2TrackingRepository.todayDateKey())
    private val _isTrustedAdmin = MutableStateFlow(false)

    private val _pendingEvidenceReviews = MutableStateFlow<List<EvidenceSubmission>>(emptyList())
    val pendingEvidenceReviews: StateFlow<List<EvidenceSubmission>> = _pendingEvidenceReviews.asStateFlow()

    val myCollegeMembershipRequests: StateFlow<List<CollegeMembershipRequest>> =
        engine3.observeMyCollegeMembershipRequests(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    private var aiCoachJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedGroupChallenges: StateFlow<List<GroupChallenge>> = _selectedGroupId
        .flatMapLatest { groupId ->
            if (groupId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                engine3.observeGroupChallenges(groupId, currentUserId)
                    .catch { emit(emptyList()) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val identityFlow: Flow<IdentityGroup> = combine(
        engine1.observeProfile(currentUserId),
        engine1.observePrivateSettings(currentUserId).onEach { settings ->
            if (settings != null) {
                prefsManager.saveReminderConfigSnapshot(
                    ReminderRuntimeConfig(
                        habitRemindersEnabled = settings.habitRemindersEnabled,
                        taskRemindersEnabled = settings.taskRemindersEnabled,
                        quietHoursStart = settings.quietHoursStart,
                        quietHoursEnd = settings.quietHoursEnd
                    )
                )
            }
        },
        combine(prefsManager.accessibilityPrefs, prefsManager.reminderSchedules) { a, r -> a to r },
        engine1.observeMyOrganiserRequests(currentUserId),
        engine3.observeMyReports(currentUserId)
    ) { profile, settings, prefsPair, requests, reports ->
        IdentityGroup(
            profile = profile,
            settings = settings,
            prefs = prefsPair.first,
            reminders = prefsPair.second,
            myRequests = requests,
            myReports = reports
        )
    }

    private val trackingFlow: Flow<TrackingGroup> = combine(
        engine2.observeTasks(currentUserId),
        engine2.observeHabits(currentUserId),
        engine2.observeCheckIns(currentUserId)
    ) { tasks, habits, checkIns ->
        TrackingGroup(tasks, habits, checkIns)
    }

    private val communityFlow: Flow<CommunityGroup> = combine(
        engine3.observePublicChallenges(),
        engine3.observeMyChallengeMemberships(currentUserId),
        engine3.observeFriendships(currentUserId),
        engine3.observeMyGroups(currentUserId),
        combine(
            engine3.observeVerifiedColleges(),
            engine3.observeCompetitions(),
            engine3.observeMyCampusRequests(currentUserId)
        ) { c, comp, reqs -> Triple(c, comp, reqs) }
    ) { challenges, memberships, friendships, groups, campusTriple ->
        CommunityGroup(
            challenges = challenges,
            memberships = memberships,
            friendships = friendships,
            groups = groups,
            colleges = campusTriple.first,
            competitions = campusTriple.second,
            myCampusRequests = campusTriple.third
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
        gamificationFlow,
        combine(_todayDateKey, _isTrustedAdmin) { dateKey, trustedAdmin -> dateKey to trustedAdmin }
    ) { idGroup, trkGroup, comGroup, gamGroup, metaPair ->
        val dateKey = metaPair.first
        val trustedAdmin = metaPair.second
        val isAdminUser = trustedAdmin || idGroup.profile?.role == UserRole.ADMIN.name

        HabitQuestDashboardData(
            userId = currentUserId,
            isAdmin = isAdminUser,
            profile = idGroup.profile,
            privateSettings = idGroup.settings,
            accessibilityPrefs = idGroup.prefs,
            reminderSchedules = idGroup.reminders,
            tasks = trkGroup.tasks.sortedWith(compareBy<TaskItem> { it.completed }.thenBy { it.dueDateMillis }),
            habits = trkGroup.habits.sortedWith(
                compareBy<HabitItem> { it.anytimeToday }
                    .thenBy { Engine2TrackingRepository.effectiveStartMinuteOfDay(it) }
            ),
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
            myCampusRequests = comGroup.myCampusRequests,
            myReports = idGroup.myReports,
            todayDateKey = dateKey
        )
    }
        .onEach { data ->
            WidgetSnapshotStore.saveFromDashboard(appContext, data)
            reconcilePendingWidgetCompletions(data, delayBeforeWriteMs = 600L)
        }
        .map<HabitQuestDashboardData, UiState<HabitQuestDashboardData>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            handleFirestoreError(fsError ?: error, OperationType.LIST, "dashboard_combined")
            emit(UiState.Error(fsError?.localizedMessage ?: error.localizedMessage ?: "Unable to sync your workspace."))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val inFlightWidgetSyncKeys = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            val user = auth.currentUser
            if (user != null && user.uid == currentUserId) {
                engine1.ensureAccountInitialized(user)
                _isTrustedAdmin.value = engine1.isTrustedAdmin(user)
            }
            withContext(Dispatchers.IO) {
                ReminderEngine.ensureChannels(appContext)
                // Reschedule active local reminders on workspace start
                prefsManager.getReminderSchedulesSnapshot()
                    .filter { it.enabled }
                    .forEach { ReminderEngine.scheduleReminder(appContext, it) }
            }
        }
        viewModelScope.launch {
            WidgetSnapshotStore.widgetSyncSignals.collect {
                delay(1200L)
                currentData()?.let { data ->
                    reconcilePendingWidgetCompletions(data, delayBeforeWriteMs = 0L)
                }
            }
        }
    }

    private fun reconcilePendingWidgetCompletions(
        data: HabitQuestDashboardData,
        delayBeforeWriteMs: Long = 0L
    ) {
        val todayKey = data.todayDateKey
        val pending = WidgetSnapshotStore.loadPendingCompletions(appContext, todayKey)
        if (pending.isEmpty()) return

        for (entry in pending) {
            val key = "${entry.kind}_${entry.id}_$todayKey"
            if (entry.kind == "TASK") {
                val task = data.tasks.firstOrNull { it.id == entry.id }
                if (task == null || task.completed || task.missed) {
                    WidgetSnapshotStore.clearPendingCompletion(appContext, entry.id, entry.kind, todayKey)
                    continue
                }
                if (!synchronized(inFlightWidgetSyncKeys) { inFlightWidgetSyncKeys.add(key) }) continue
                viewModelScope.launch {
                    try {
                        if (delayBeforeWriteMs > 0L) delay(delayBeforeWriteMs)
                        val stillPending = WidgetSnapshotStore.loadPendingCompletions(appContext, todayKey)
                            .any { it.id == entry.id && it.kind == entry.kind }
                        val latestData = currentData() ?: data
                        val latestTask = latestData.tasks.firstOrNull { it.id == entry.id }
                        if (stillPending && latestTask != null && !latestTask.completed) {
                            toggleTaskCompleted(latestTask, true, emitUndo = false)
                        }
                        WidgetSnapshotStore.clearPendingCompletion(appContext, entry.id, entry.kind, todayKey)
                    } finally {
                        synchronized(inFlightWidgetSyncKeys) { inFlightWidgetSyncKeys.remove(key) }
                    }
                }
            } else if (entry.kind == "HABIT") {
                val habit = data.habits.firstOrNull { it.id == entry.id }
                val todayCi = data.todayCheckInMap[entry.id]
                val alreadyDone = todayCi?.status == CheckInStatus.COMPLETED.name
                if (habit == null || alreadyDone) {
                    WidgetSnapshotStore.clearPendingCompletion(appContext, entry.id, entry.kind, todayKey)
                    continue
                }
                if (!synchronized(inFlightWidgetSyncKeys) { inFlightWidgetSyncKeys.add(key) }) continue
                viewModelScope.launch {
                    try {
                        if (delayBeforeWriteMs > 0L) delay(delayBeforeWriteMs)
                        val stillPending = WidgetSnapshotStore.loadPendingCompletions(appContext, todayKey)
                            .any { it.id == entry.id && it.kind == entry.kind }
                        val latestData = currentData() ?: data
                        val latestHabit = latestData.habits.firstOrNull { it.id == entry.id }
                        val latestDone = latestData.todayCheckInMap[entry.id]?.status == CheckInStatus.COMPLETED.name
                        if (stillPending && latestHabit != null && !latestDone) {
                            val curLogged = latestData.todayCheckInMap[entry.id]?.loggedValue ?: 0L
                            val targetVal = if (latestHabit.reduceGoal) curLogged else latestHabit.targetValue
                            logHabitCheckIn(
                                latestHabit,
                                loggedValue = targetVal,
                                confirmAtMostDone = true,
                                emitUndo = false
                            )
                        }
                        WidgetSnapshotStore.clearPendingCompletion(appContext, entry.id, entry.kind, todayKey)
                    } finally {
                        synchronized(inFlightWidgetSyncKeys) { inFlightWidgetSyncKeys.remove(key) }
                    }
                }
            }
        }
    }

    fun refreshTodayDateKey() {
        val current = Engine2TrackingRepository.todayDateKey()
        if (_todayDateKey.value != current) {
            _todayDateKey.value = current
        }
    }

    fun syncWidgetSnapshotNow() {
        refreshTodayDateKey()
        val data = currentData()
        if (data != null) {
            reconcilePendingWidgetCompletions(data, delayBeforeWriteMs = 400L)
            viewModelScope.launch(Dispatchers.Default) {
                WidgetSnapshotStore.saveFromDashboard(appContext, data)
            }
        } else {
            HabitQuestWidgetProvider.notifyWidgets(appContext)
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearUndoBanner() {
        _undoBannerEvent.value = null
    }

    fun clearCelebration() {
        _celebrationEvent.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun dismissExportedJson() {
        _exportedJson.value = null
    }

    private fun currentData(): HabitQuestDashboardData? =
        (uiState.value as? UiState.Success)?.data

    // --- REMINDERS & NOTIFICATIONS ---

    fun saveItemReminder(
        itemId: String,
        kind: ReminderKind,
        title: String,
        subtitle: String,
        hour: Int,
        minute: Int,
        enabled: Boolean,
        triggerAtMillis: Long = 0L,
        daysOfWeek: List<Int> = ReminderSchedule.ALL_DAYS
    ) {
        viewModelScope.launch {
            val normalizedDays = ReminderSchedule.normalizeDays(daysOfWeek)
            val resolvedTrigger = if (kind == ReminderKind.TASK && triggerAtMillis > 0L) {
                computeTaskReminderMillis(triggerAtMillis, hour, minute)
            } else {
                triggerAtMillis
            }
            val schedule = ReminderSchedule(
                itemId = itemId,
                kind = kind,
                title = title,
                subtitle = subtitle,
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                enabled = enabled,
                triggerAtMillis = resolvedTrigger,
                daysOfWeek = normalizedDays
            )
            prefsManager.upsertReminderSchedule(schedule)
            if (enabled) {
                ReminderEngine.scheduleReminder(appContext, schedule)
                _snackbarMessage.value = "Reminder set for ${schedule.formattedTime()}"
            } else {
                ReminderEngine.cancelReminder(appContext, itemId)
                _snackbarMessage.value = "Reminder turned off for \"$title\""
            }
        }
    }

    fun toggleReminderEnabled(schedule: ReminderSchedule, enabled: Boolean) {
        saveItemReminder(
            itemId = schedule.itemId,
            kind = schedule.kind,
            title = schedule.title,
            subtitle = schedule.subtitle,
            hour = schedule.hour,
            minute = schedule.minute,
            enabled = enabled,
            triggerAtMillis = schedule.triggerAtMillis,
            daysOfWeek = schedule.daysOfWeek
        )
    }

    fun shiftReminderMinutes(schedule: ReminderSchedule, deltaMinutes: Int) {
        val totalMinutes = (schedule.hour * 60 + schedule.minute + deltaMinutes).mod(1440)
        val newHour = totalMinutes / 60
        val newMin = totalMinutes % 60
        val newTrigger = if (schedule.kind == ReminderKind.TASK && schedule.triggerAtMillis > System.currentTimeMillis()) {
            schedule.triggerAtMillis + deltaMinutes * 60_000L
        } else 0L
        saveItemReminder(
            itemId = schedule.itemId,
            kind = schedule.kind,
            title = schedule.title,
            subtitle = schedule.subtitle,
            hour = newHour,
            minute = newMin,
            enabled = true,
            triggerAtMillis = newTrigger,
            daysOfWeek = schedule.daysOfWeek
        )
    }

    fun sendTestReminder() {
        val posted = ReminderEngine.postNotification(
            context = appContext,
            notificationId = 9001,
            channelId = ReminderEngine.CHANNEL_HABITS,
            title = "HabitQuest",
            body = "Notifications are working."
        )
        _snackbarMessage.value = if (posted) {
            "Test notification sent."
        } else {
            "Enable notifications in Settings."
        }
    }

    private fun computeTaskReminderMillis(dueDateMillis: Long, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = dueDateMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = System.currentTimeMillis()
        return if (cal.timeInMillis <= now + 30_000L) {
            now + 60 * 60 * 1000L // 1 hour from now if chosen time on due date already passed
        } else {
            cal.timeInMillis
        }
    }

    // --- UNIFIED ACTIVITY PIPELINE ---

    fun logHabitCheckIn(
        habit: HabitItem,
        loggedValue: Long,
        markRestDay: Boolean = false,
        editNote: String = "",
        confirmAtMostDone: Boolean = false,
        emitUndo: Boolean = true
    ) {
        val data = currentData() ?: return
        val profile = data.profile ?: return
        val previousCheckIn = data.todayCheckInMap[habit.id]
        viewModelScope.launch {
            val dateKey = data.todayDateKey
            val outcomeResult = engine2.recordCheckIn(
                habit = habit,
                dateKey = dateKey,
                newLoggedValue = loggedValue,
                existingCheckIns = data.checkIns,
                markRestDay = markRestDay,
                editNote = editNote,
                confirmAtMostDone = confirmAtMostDone
            )
            outcomeResult.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not save check-in."
                return@launch
            }
            val outcome = outcomeResult.getOrThrow()

            if (markRestDay) {
                _snackbarMessage.value = "Rest day saved — ${habit.title} streak stays at ${outcome.newStreak}d"
                return@launch
            }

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

            val xpAmount = if (outcome.status == CheckInStatus.COMPLETED) {
                PlatformCatalogs.XP_PER_HABIT_CHECKIN
            } else 0L

            var updatedProfile = profile
            var runningTodayXp = data.todayEarnedXp
            var totalXpAdded = 0L
            var totalCoinsAdded = 0L
            val notes = mutableListOf<String>()

            if (xpAmount > 0L) {
                val coinAmount = PlatformCatalogs.COINS_PER_HABIT
                engine4.awardXpOnce(
                    currentProfile = updatedProfile,
                    sourceType = XpSourceType.CHECKIN,
                    sourceId = outcome.checkInId,
                    description = "Habit: ${habit.title}",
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
                        totalXpAdded += res.xpAdded
                        totalCoinsAdded += res.coinsAdded
                        notes.add("+${res.xpAdded} XP")
                    }
                }
            }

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
                        totalXpAdded += res.xpAdded
                        totalCoinsAdded += res.coinsAdded
                        notes.add("${outcome.newStreak}d Streak Bonus +${res.xpAdded} XP!")
                    }
                }
            }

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
                        totalXpAdded += res.xpAdded
                        totalCoinsAdded += res.coinsAdded
                        notes.add("Challenge Complete +${res.xpAdded} XP!")
                    }
                }
            }

            if (outcome.status == CheckInStatus.COMPLETED && (totalXpAdded > 0L || outcome.newlyCompleted)) {
                _celebrationEvent.value = CelebrationEvent(
                    title = if (newlyCompletedChallenges.isNotEmpty()) {
                        "Challenge Complete!"
                    } else {
                        "${habit.title} Done"
                    },
                    subtitle = "${outcome.newStreak}-day streak going strong",
                    xpDelta = totalXpAdded,
                    coinsDelta = totalCoinsAdded
                )
                if (emitUndo) {
                    val xpSuffix = if (totalXpAdded > 0L) " (+${totalXpAdded} XP)" else ""
                    _undoBannerEvent.value = UndoBannerEvent(
                        message = "Done: ${habit.title}$xpSuffix",
                        target = UndoTarget.Habit(habit, dateKey, previousCheckIn)
                    )
                }
            } else if (outcome.status == CheckInStatus.MISSED && habit.reduceGoal) {
                _snackbarMessage.value = "Exceeded limit: $loggedValue / ${habit.targetValue} ${habit.unit}"
            } else if (outcome.status == CheckInStatus.PARTIAL) {
                if (emitUndo) {
                    val suffix = if (habit.reduceGoal) " max" else ""
                    _undoBannerEvent.value = UndoBannerEvent(
                        message = "Logged $loggedValue / ${habit.targetValue}$suffix ${habit.unit}",
                        target = UndoTarget.Habit(habit, dateKey, previousCheckIn)
                    )
                } else {
                    val suffix = if (habit.reduceGoal) " max" else ""
                    _snackbarMessage.value = "Logged $loggedValue / ${habit.targetValue}$suffix ${habit.unit}"
                }
            } else if (emitUndo && outcome.status == CheckInStatus.COMPLETED) {
                val msg = if (notes.isEmpty()) "Completed: ${habit.title}" else "Completed (${notes.joinToString(" · ")})"
                _undoBannerEvent.value = UndoBannerEvent(
                    message = msg,
                    target = UndoTarget.Habit(habit, dateKey, previousCheckIn)
                )
            } else {
                val statusLabel = if (outcome.status == CheckInStatus.COMPLETED) "Completed" else "Progress saved"
                _snackbarMessage.value = if (notes.isEmpty()) "$statusLabel: ${habit.title}" else "$statusLabel (${notes.joinToString(" · ")})"
            }
        }
    }

    fun performUndo(event: UndoBannerEvent) {
        _celebrationEvent.value = null
        _undoBannerEvent.value = null
        val data = currentData()
        viewModelScope.launch {
            when (val target = event.target) {
                is UndoTarget.Task -> {
                    engine2.toggleTaskCompleted(target.task, false)
                        .onSuccess {
                            _snackbarMessage.value = "Undone: \"${target.task.title}\""
                        }
                        .onFailure {
                            _snackbarMessage.value = it.localizedMessage ?: "Could not undo task."
                        }
                }
                is UndoTarget.Habit -> {
                    engine2.undoHabitCheckIn(
                        habit = target.habit,
                        dateKey = target.dateKey,
                        previousCheckIn = target.previousCheckIn,
                        allCheckIns = data?.checkIns.orEmpty()
                    ).onSuccess {
                        _snackbarMessage.value = "Undone: \"${target.habit.title}\""
                    }.onFailure {
                        _snackbarMessage.value = it.localizedMessage ?: "Could not undo check-in."
                    }
                }
            }
        }
    }

    fun markHabitMissed(habit: HabitItem) {
        val data = currentData() ?: return
        viewModelScope.launch {
            engine2.recordCheckIn(
                habit = habit,
                dateKey = data.todayDateKey,
                newLoggedValue = 0L,
                existingCheckIns = data.checkIns,
                markMissed = true,
                editNote = "Marked not completed"
            ).onSuccess {
                _snackbarMessage.value = "Marked \"${habit.title}\" as not completed."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not update habit status."
            }
        }
    }

    // --- TASKS ---

    fun createTask(
        title: String,
        notes: String,
        category: String,
        priority: PriorityLevel,
        dueDateMillis: Long,
        subtasks: List<String>,
        startMinuteOfDay: Long = 10 * 60L,
        endMinuteOfDay: Long = 11 * 60L,
        reminderEnabled: Boolean = true,
        reminderHour: Int = 9,
        reminderMinute: Int = 0
    ) {
        viewModelScope.launch {
            engine2.createTask(
                title = title,
                notes = notes,
                category = category,
                priority = priority,
                dueDateMillis = dueDateMillis,
                subtasks = subtasks,
                startMinuteOfDay = startMinuteOfDay,
                endMinuteOfDay = endMinuteOfDay
            )
                .onSuccess { taskId ->
                    if (reminderEnabled) {
                        val trigger = computeTaskReminderMillis(dueDateMillis, reminderHour, reminderMinute)
                        val schedule = ReminderSchedule(
                            itemId = taskId,
                            kind = ReminderKind.TASK,
                            title = title.trim(),
                            subtitle = "$category task · ${priority.name.lowercase()} priority",
                            hour = reminderHour.coerceIn(0, 23),
                            minute = reminderMinute.coerceIn(0, 59),
                            enabled = true,
                            triggerAtMillis = trigger
                        )
                        prefsManager.upsertReminderSchedule(schedule)
                        ReminderEngine.scheduleReminder(appContext, schedule)
                        _snackbarMessage.value = "Task \"$title\" added with ${schedule.formattedTime()} reminder"
                    } else {
                        _snackbarMessage.value = "Task \"$title\" added."
                    }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create task." }
        }
    }

    fun toggleTaskCompleted(task: TaskItem, completed: Boolean, emitUndo: Boolean = true) {
        val data = currentData() ?: return
        val profile = data.profile
        viewModelScope.launch {
            engine2.toggleTaskCompleted(task, completed)
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Failed to update task."
                    return@launch
                }
            if (completed) {
                ReminderEngine.cancelReminder(appContext, task.id)
                data.reminderByItemId[task.id]?.let { existing ->
                    prefsManager.upsertReminderSchedule(existing.copy(enabled = false))
                }
            }
            if (completed && profile != null) {
                var xpSuffix = ""
                engine4.awardXpOnce(
                    currentProfile = profile,
                    sourceType = XpSourceType.TASK,
                    sourceId = task.id,
                    description = "Task done: ${task.title}",
                    requestedXp = PlatformCatalogs.XP_PER_TASK,
                    requestedCoins = PlatformCatalogs.COINS_PER_TASK,
                    todayEarnedXp = data.todayEarnedXp
                ).onSuccess { res ->
                    if (res.awarded) {
                        xpSuffix = " (+${res.xpAdded} XP)"
                        _celebrationEvent.value = CelebrationEvent(
                            title = "Task Checked Off",
                            subtitle = task.title,
                            xpDelta = res.xpAdded,
                            coinsDelta = res.coinsAdded
                        )
                    } else if (!emitUndo) {
                        _snackbarMessage.value = "Task completed."
                    }
                }
                if (emitUndo) {
                    _undoBannerEvent.value = UndoBannerEvent(
                        message = "Done: ${task.title}$xpSuffix",
                        target = UndoTarget.Task(task)
                    )
                } else if (xpSuffix.isEmpty()) {
                    _snackbarMessage.value = "Task completed."
                }
            } else if (completed && emitUndo) {
                _undoBannerEvent.value = UndoBannerEvent(
                    message = "Done: ${task.title}",
                    target = UndoTarget.Task(task)
                )
            } else {
                _snackbarMessage.value = if (completed) "Task completed." else "Task reopened."
            }
        }
    }

    fun markTaskMissed(task: TaskItem) {
        viewModelScope.launch {
            engine2.markTaskMissed(task)
                .onSuccess {
                    _snackbarMessage.value = "Marked \"${task.title}\" as not completed."
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not update task status."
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
                .onSuccess {
                    val existing = prefsManager.getReminderSchedulesSnapshot().firstOrNull { it.itemId == taskId }
                    if (existing != null && existing.enabled) {
                        val updated = existing.copy(
                            triggerAtMillis = computeTaskReminderMillis(newDueDateMillis, existing.hour, existing.minute)
                        )
                        prefsManager.upsertReminderSchedule(updated)
                        ReminderEngine.scheduleReminder(appContext, updated)
                    }
                    _snackbarMessage.value = "Task moved to tomorrow."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not reschedule task." }
        }
    }

    fun updateTask(
        taskId: String,
        title: String,
        notes: String,
        category: String,
        priority: PriorityLevel,
        dueDateMillis: Long,
        subtasks: List<String>,
        startMinuteOfDay: Long,
        endMinuteOfDay: Long,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int
    ) {
        viewModelScope.launch {
            engine2.updateTask(
                taskId = taskId,
                title = title,
                notes = notes,
                category = category,
                priority = priority,
                dueDateMillis = dueDateMillis,
                subtasks = subtasks,
                startMinuteOfDay = startMinuteOfDay,
                endMinuteOfDay = endMinuteOfDay
            ).onSuccess {
                val trigger = computeTaskReminderMillis(dueDateMillis, reminderHour, reminderMinute)
                val schedule = ReminderSchedule(
                    itemId = taskId,
                    kind = ReminderKind.TASK,
                    title = title.trim(),
                    subtitle = "$category task · ${priority.name.lowercase()} priority",
                    hour = reminderHour.coerceIn(0, 23),
                    minute = reminderMinute.coerceIn(0, 59),
                    enabled = reminderEnabled,
                    triggerAtMillis = trigger
                )
                prefsManager.upsertReminderSchedule(schedule)
                if (reminderEnabled) {
                    ReminderEngine.scheduleReminder(appContext, schedule)
                } else {
                    ReminderEngine.cancelReminder(appContext, taskId)
                }
                _snackbarMessage.value = "Task \"$title\" updated."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update task."
            }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            engine2.deleteTask(taskId)
                .onSuccess {
                    ReminderEngine.cancelReminder(appContext, taskId)
                    prefsManager.removeReminderSchedule(taskId)
                    _snackbarMessage.value = "Task deleted."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete task." }
        }
    }

    // --- HABITS ---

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
        startMinuteOfDay: Long,
        endMinuteOfDay: Long,
        stackAfterHabitId: String = "",
        reminderEnabled: Boolean = true,
        reminderHour: Int = 8,
        reminderMinute: Int = 0,
        habitType: HabitType = HabitType.YES_NO,
        anytimeToday: Boolean = false,
        colorHex: String = "#22C55E",
        promptQuestion: String = "",
        reminderDays: List<Int> = ReminderSchedule.ALL_DAYS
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
                startMinuteOfDay = startMinuteOfDay,
                endMinuteOfDay = endMinuteOfDay,
                stackAfterHabitId = stackAfterHabitId,
                habitType = habitType,
                anytimeToday = anytimeToday,
                colorHex = colorHex,
                promptQuestion = promptQuestion
            ).onSuccess { habitId ->
                if (reminderEnabled) {
                    val schedule = ReminderSchedule(
                        itemId = habitId,
                        kind = ReminderKind.HABIT,
                        title = title.trim(),
                        subtitle = promptQuestion.ifBlank { category.ifBlank { "Scheduled habit" } },
                        hour = reminderHour.coerceIn(0, 23),
                        minute = reminderMinute.coerceIn(0, 59),
                        enabled = true,
                        daysOfWeek = ReminderSchedule.normalizeDays(reminderDays)
                    )
                    prefsManager.upsertReminderSchedule(schedule)
                    ReminderEngine.scheduleReminder(appContext, schedule)
                    _snackbarMessage.value = "Habit \"$title\" created · Reminder ${schedule.formattedTime()}"
                } else {
                    _snackbarMessage.value = "Habit \"$title\" created!"
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to create habit."
            }
        }
    }

    fun addHabitFromAiSuggestion(suggestion: AiHabitSuggestion) {
        val startMin = (suggestion.suggestedStartHour.coerceIn(5, 22) * 60).toLong()
        val endMin = (startMin + suggestion.durationMinutes.coerceIn(15, 120)).coerceAtMost(1440L)
        createHabit(
            title = suggestion.title,
            description = suggestion.rationale,
            category = suggestion.category,
            scheduleType = ScheduleType.DAILY,
            scheduledDays = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
            weeklyTargetCount = 7L,
            targetValue = 1L,
            minCompletionValue = 1L,
            unit = "check-in",
            reduceGoal = false,
            difficulty = HabitDifficulty.MEDIUM,
            priority = PriorityLevel.MEDIUM,
            visibility = VisibilityScope.PRIVATE,
            startMinuteOfDay = startMin,
            endMinuteOfDay = endMin,
            reminderEnabled = true,
            reminderHour = (startMin / 60).toInt(),
            reminderMinute = (startMin % 60).toInt(),
            habitType = HabitType.YES_NO,
            anytimeToday = false,
            colorHex = "#22C55E",
            promptQuestion = suggestion.rationale
        )
    }

    fun completeOnboarding(
        selectedTemplates: List<OnboardingHabitTemplate>,
        window: OnboardingTimeWindow,
        enableReminders: Boolean
    ) {
        val chosen = selectedTemplates.take(3)
        viewModelScope.launch {
            if (chosen.isEmpty()) {
                prefsManager.setOnboardingCompleted(true)
                return@launch
            }
            var createdCount = 0
            chosen.forEachIndexed { idx, template ->
                val isMeasurable = template.targetValue > 1L
                val habitType = if (isMeasurable) HabitType.MEASURABLE else HabitType.YES_NO
                val res = engine2.createHabit(
                    title = template.title,
                    description = "",
                    category = template.category,
                    scheduleType = ScheduleType.DAILY,
                    scheduledDays = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
                    weeklyTargetCount = 7L,
                    targetValue = template.targetValue,
                    minCompletionValue = if (isMeasurable) (template.targetValue / 2L).coerceAtLeast(1L) else 1L,
                    unit = template.unit,
                    reduceGoal = false,
                    difficulty = HabitDifficulty.MEDIUM,
                    priority = PriorityLevel.MEDIUM,
                    visibility = VisibilityScope.PRIVATE,
                    startMinuteOfDay = window.startMinute,
                    endMinuteOfDay = window.endMinute,
                    habitType = habitType,
                    anytimeToday = window.anytime,
                    colorHex = template.colorHex,
                    promptQuestion = ""
                )
                res.onSuccess { habitId ->
                    createdCount++
                    if (!window.anytime && enableReminders) {
                        val reminderMinute = (window.reminderMinute + idx * 5).coerceIn(0, 59)
                        val schedule = ReminderSchedule(
                            itemId = habitId,
                            kind = ReminderKind.HABIT,
                            title = template.title,
                            subtitle = template.category,
                            hour = window.reminderHour,
                            minute = reminderMinute,
                            enabled = true,
                            daysOfWeek = ReminderSchedule.ALL_DAYS
                        )
                        prefsManager.upsertReminderSchedule(schedule)
                        ReminderEngine.scheduleReminder(appContext, schedule)
                    }
                }
            }
            if (createdCount > 0) {
                prefsManager.setOnboardingCompleted(true)
                _snackbarMessage.value = "$createdCount starter habit${if (createdCount == 1) "" else "s"} added."
            } else {
                _snackbarMessage.value = "Could not add starter habits. Try again."
            }
        }
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            prefsManager.setOnboardingCompleted(true)
        }
    }

    fun toggleHabitPaused(habit: HabitItem) {
        viewModelScope.launch {
            val next = !habit.paused
            engine2.setHabitPausedOrArchived(habit.id, paused = next)
                .onSuccess {
                    val existing = prefsManager.getReminderSchedulesSnapshot().firstOrNull { it.itemId == habit.id }
                    if (existing != null) {
                        if (next) {
                            ReminderEngine.cancelReminder(appContext, habit.id)
                        } else if (existing.enabled) {
                            ReminderEngine.scheduleReminder(appContext, existing)
                        }
                    }
                    _snackbarMessage.value = if (next) "Habit paused." else "Habit resumed."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Update failed." }
        }
    }

    fun archiveHabit(habit: HabitItem) {
        viewModelScope.launch {
            engine2.setHabitPausedOrArchived(habit.id, archived = true)
                .onSuccess {
                    ReminderEngine.cancelReminder(appContext, habit.id)
                    prefsManager.removeReminderSchedule(habit.id)
                    _snackbarMessage.value = "Habit archived."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Archive failed." }
        }
    }

    fun updateHabit(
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
        promptQuestion: String,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        reminderDays: List<Int>
    ) {
        viewModelScope.launch {
            engine2.updateHabit(
                habitId = habitId,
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
                startMinuteOfDay = startMinuteOfDay,
                endMinuteOfDay = endMinuteOfDay,
                habitType = habitType,
                anytimeToday = anytimeToday,
                colorHex = colorHex,
                promptQuestion = promptQuestion
            ).onSuccess {
                val schedule = ReminderSchedule(
                    itemId = habitId,
                    kind = ReminderKind.HABIT,
                    title = title.trim(),
                    subtitle = promptQuestion.ifBlank { category.ifBlank { "Scheduled habit" } },
                    hour = reminderHour.coerceIn(0, 23),
                    minute = reminderMinute.coerceIn(0, 59),
                    enabled = reminderEnabled,
                    daysOfWeek = ReminderSchedule.normalizeDays(reminderDays)
                )
                prefsManager.upsertReminderSchedule(schedule)
                if (reminderEnabled) {
                    ReminderEngine.scheduleReminder(appContext, schedule)
                } else {
                    ReminderEngine.cancelReminder(appContext, habitId)
                }
                _snackbarMessage.value = "Habit \"$title\" updated."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update habit."
            }
        }
    }

    fun deleteHabit(habitId: String) {
        viewModelScope.launch {
            engine2.deleteHabit(habitId)
                .onSuccess {
                    ReminderEngine.cancelReminder(appContext, habitId)
                    prefsManager.removeReminderSchedule(habitId)
                    _snackbarMessage.value = "Habit deleted."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete habit." }
        }
    }

    // --- CHALLENGES, SOCIAL, GROUPS & CAMPUS ---

    fun joinChallenge(challenge: Challenge) {
        viewModelScope.launch {
            engine3.joinChallenge(challenge)
                .onSuccess { _snackbarMessage.value = "Joined \"${challenge.title}\"!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not join challenge." }
        }
    }

    fun leaveChallenge(challenge: Challenge) {
        viewModelScope.launch {
            engine3.leaveChallenge(challenge.id, challenge.creatorId)
                .onSuccess { _snackbarMessage.value = "Left \"${challenge.title}\"." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not leave challenge." }
        }
    }

    fun deleteChallenge(challenge: Challenge) {
        viewModelScope.launch {
            engine3.deleteChallenge(challenge.id, challenge.inviteCode)
                .onSuccess { _snackbarMessage.value = "Deleted \"${challenge.title}\"." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete challenge." }
        }
    }

    fun joinChallengeByInviteCode(code: String) {
        viewModelScope.launch {
            engine3.joinChallengeByInviteCode(code)
                .onSuccess { joined -> _snackbarMessage.value = "Joined \"${joined.title}\"!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not find challenge for that code." }
        }
    }

    fun refreshPendingEvidenceReviews() {
        val data = currentData() ?: return
        val friendIds = data.friendships
            .filter { it.status == "ACCEPTED" }
            .mapNotNull { fr ->
                val fid = if (fr.requesterId == data.userId) fr.recipientId else fr.requesterId
                fid.takeIf { it.isNotBlank() }
            }
            .distinct()
        viewModelScope.launch {
            _pendingEvidenceReviews.value = engine3.loadPendingEvidenceForReview(
                userId = data.userId,
                friendIds = friendIds,
                isAdmin = data.isAdmin
            )
        }
    }

    fun reviewEvidenceSubmission(submissionId: String, approve: Boolean, reviewNote: String = "") {
        viewModelScope.launch {
            engine3.reviewEvidenceSubmission(submissionId, approve, reviewNote)
                .onSuccess { status ->
                    _snackbarMessage.value = if (status == "APPROVED") {
                        "Submission approved!"
                    } else {
                        "Submission rejected."
                    }
                    refreshPendingEvidenceReviews()
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not review submission."
                }
        }
    }

    fun logChallengeProgress(
        challenge: Challenge,
        delta: Long,
        evidenceNote: String = ""
    ) {
        val data = currentData() ?: return
        val membership = data.challengeMemberships.firstOrNull { it.challengeId == challenge.id } ?: return
        val profile = data.profile ?: return
        viewModelScope.launch {
            engine3.logChallengeProgress(challenge, membership, delta, evidenceNote)
                .onSuccess { outcome ->
                    if (outcome.pendingReview) {
                        _snackbarMessage.value = "Submitted for review — awaiting authorised approval."
                        refreshPendingEvidenceReviews()
                    } else if (outcome.completedMembership != null) {
                        engine4.awardXpOnce(
                            currentProfile = profile,
                            sourceType = XpSourceType.CHALLENGE,
                            sourceId = challenge.id,
                            description = "Completed challenge: ${challenge.title}",
                            requestedXp = challenge.xpReward.coerceIn(10L, 400L),
                            requestedCoins = challenge.coinReward.coerceIn(0L, 200L),
                            todayEarnedXp = data.todayEarnedXp
                        ).onSuccess { res ->
                            if (res.awarded) {
                                _celebrationEvent.value = CelebrationEvent(
                                    title = "Challenge Completed!",
                                    subtitle = challenge.title,
                                    xpDelta = res.xpAdded,
                                    coinsDelta = res.coinsAdded
                                )
                            } else {
                                _snackbarMessage.value = "Challenge \"${challenge.title}\" completed!"
                            }
                        }
                    } else {
                        _snackbarMessage.value = "Logged ${outcome.currentProgress} / ${outcome.targetValue} ${challenge.unit}"
                    }
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not update challenge progress."
                }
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

    fun removeOrCancelFriendship(friendshipId: String, label: String = "Friend removed.") {
        viewModelScope.launch {
            engine3.removeOrCancelFriendship(friendshipId)
                .onSuccess { _snackbarMessage.value = label }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not update connection." }
        }
    }

    fun selectGroup(groupId: String?) {
        _selectedGroupId.value = groupId
        if (!groupId.isNullOrBlank()) {
            val group = currentData()?.studyGroups?.firstOrNull { it.id == groupId }
            if (group != null) {
                viewModelScope.launch { engine3.ensureGroupInviteIndexed(group) }
            }
        }
    }

    fun createStudyGroup(
        name: String,
        description: String,
        friends: List<Pair<String, String>> = emptyList()
    ) {
        val myName = currentData()?.profile?.displayName?.ifBlank { "Leader" } ?: "Leader"
        viewModelScope.launch {
            engine3.createStudyGroup(
                creatorName = myName,
                name = name,
                description = description,
                friends = friends
            ).onSuccess { newId ->
                _snackbarMessage.value = "Group \"$name\" created."
                _selectedGroupId.value = newId
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to create group."
            }
        }
    }

    fun joinGroupByInviteCode(code: String) {
        val myName = currentData()?.profile?.displayName?.ifBlank { "Member" } ?: "Member"
        viewModelScope.launch {
            engine3.joinGroupByInviteCode(code, myName)
                .onSuccess { groupName ->
                    _snackbarMessage.value = "Joined \"$groupName\"!"
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not join group."
                }
        }
    }

    fun leaveGroup(group: StudyGroup) {
        viewModelScope.launch {
            engine3.leaveGroup(group)
                .onSuccess {
                    if (_selectedGroupId.value == group.id) _selectedGroupId.value = null
                    _snackbarMessage.value = "Left ${group.name}."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not leave group." }
        }
    }

    fun deleteGroup(group: StudyGroup) {
        viewModelScope.launch {
            engine3.deleteGroup(group)
                .onSuccess {
                    if (_selectedGroupId.value == group.id) _selectedGroupId.value = null
                    _snackbarMessage.value = "Deleted ${group.name}."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete group." }
        }
    }

    fun addFriendsToGroup(group: StudyGroup, friends: List<Pair<String, String>>) {
        viewModelScope.launch {
            engine3.addFriendsToGroup(group, friends)
                .onSuccess {
                    _snackbarMessage.value = "Added ${friends.size} friend(s) to ${group.name}"
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not add friends."
                }
        }
    }

    fun createGroupChallenge(
        group: StudyGroup,
        title: String,
        description: String,
        targetValue: Long,
        unit: String
    ) {
        val myName = currentData()?.profile?.displayName?.ifBlank { "Member" } ?: "Member"
        viewModelScope.launch {
            engine3.createGroupChallenge(group, myName, title, description, targetValue, unit)
                .onSuccess { _snackbarMessage.value = "Challenge sent to ${group.name}!" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not send challenge." }
        }
    }

    fun logGroupChallengeProgress(
        groupId: String,
        challenge: GroupChallenge,
        delta: Long
    ) {
        val myName = currentData()?.profile?.displayName?.ifBlank { "Member" } ?: "Member"
        viewModelScope.launch {
            engine3.logGroupChallengeProgress(groupId, challenge, myName, delta)
                .onSuccess { justFinished ->
                    _snackbarMessage.value = if (justFinished) {
                        "Completed \"${challenge.title}\" in group!"
                    } else {
                        "Group challenge progress updated."
                    }
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not update progress."
                }
        }
    }

    fun deleteGroupChallenge(group: StudyGroup, challengeId: String) {
        val isCreator = group.leaderId == currentUserId || (currentData()?.isAdmin == true)
        if (!isCreator) {
            _snackbarMessage.value = "Only the group creator can delete challenges."
            return
        }
        viewModelScope.launch {
            engine3.deleteGroupChallenge(group.id, challengeId)
                .onSuccess { _snackbarMessage.value = "Challenge deleted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete challenge." }
        }
    }

    fun submitCampusVerificationRequest(
        collegeName: String,
        city: String,
        departmentsCsv: String,
        hostelsCsv: String,
        reason: String
    ) {
        val myName = currentData()?.profile?.displayName?.ifBlank { "Student" } ?: "Student"
        val depts = departmentsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val hostels = hostelsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        viewModelScope.launch {
            engine3.submitCampusVerificationRequest(myName, collegeName, city, depts, hostels, reason)
                .onSuccess { _snackbarMessage.value = "Campus verification request sent to Admin." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not submit campus request." }
        }
    }

    fun joinVerifiedCollege(college: CollegeCommunity, studentNote: String = "") {
        val profile = currentData()?.profile ?: return
        viewModelScope.launch {
            engine3.joinVerifiedCollege(profile, college, studentNote)
                .onSuccess { status ->
                    _snackbarMessage.value = if (status == "APPROVED") {
                        "Already a verified member of ${college.name}."
                    } else {
                        "Membership verification requested for ${college.name}."
                    }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not request campus membership." }
        }
    }

    fun leaveVerifiedCollege() {
        val profile = currentData()?.profile ?: return
        viewModelScope.launch {
            engine3.leaveVerifiedCollege(profile)
                .onSuccess { _snackbarMessage.value = "Left campus community." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not leave campus." }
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

    fun leaveCompetition(competitionId: String) {
        viewModelScope.launch {
            engine3.leaveCompetition(competitionId)
                .onSuccess { _snackbarMessage.value = "Withdrew from competition." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not withdraw." }
        }
    }

    fun updateCompetitionStatus(competitionId: String, nextStatus: String, winnerName: String? = null) {
        viewModelScope.launch {
            engine3.updateCompetitionStatus(competitionId, nextStatus, winnerName)
                .onSuccess {
                    _snackbarMessage.value = when (nextStatus) {
                        "ACTIVE" -> "Competition is now live!"
                        "COMPLETED" -> if (!winnerName.isNullOrBlank()) "Completed! Winner: $winnerName" else "Competition marked complete!"
                        else -> "Competition updated."
                    }
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not update competition." }
        }
    }

    fun deleteCompetition(competitionId: String) {
        viewModelScope.launch {
            engine3.deleteCompetition(competitionId)
                .onSuccess { _snackbarMessage.value = "Competition deleted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete competition." }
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
                .onSuccess {
                    _celebrationEvent.value = CelebrationEvent(
                        title = "Reward Unlocked",
                        subtitle = reward.title
                    )
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not redeem reward." }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch {
            engine4.markNotificationRead(notifId)
        }
    }

    fun generateAiCoachRecommendations(focusArea: String) {
        val data = currentData() ?: run {
            _aiCoachState.value = AiUiState.Error("Dashboard is still loading. Try again in a moment.")
            return
        }
        aiCoachJob?.cancel()
        aiCoachJob = viewModelScope.launch {
            _aiCoachState.value = AiUiState.Loading
            try {
                aiCoachRepo.generateHabitRecommendations(
                    profile = data.profile,
                    privateSettings = data.privateSettings,
                    habits = data.habits,
                    completionRatePercent = data.todayHabitCompletionPercent,
                    focusAreaOverride = focusArea
                ).onSuccess { result ->
                    _aiCoachState.value = AiUiState.Success(result)
                }.onFailure { err ->
                    _aiCoachState.value = AiUiState.Error(
                        err.localizedMessage ?: "Habit Coach is temporarily unavailable."
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Exception) {
                _aiCoachState.value = AiUiState.Error(
                    t.localizedMessage ?: "Habit Coach is temporarily unavailable."
                )
            }
        }
    }

    fun cancelAiCoachGeneration() {
        aiCoachJob?.cancel()
        aiCoachJob = null
        if (_aiCoachState.value is AiUiState.Loading) {
            _aiCoachState.value = AiUiState.Idle
        }
    }

    // --- PROFILE, PRIVACY & ADMIN ---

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

    fun uploadProfilePhoto(uri: Uri) {
        viewModelScope.launch {
            _isUploadingPhoto.value = true
            val encoded = ImageUtils.encodeAvatarUriToBase64(appContext, uri)
            encoded.onSuccess { base64 ->
                engine1.updateAvatarPhoto(base64)
                    .onSuccess { _snackbarMessage.value = "Profile photo updated!" }
                    .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not save photo." }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not process selected photo."
            }
            _isUploadingPhoto.value = false
        }
    }

    fun removeProfilePhoto() {
        viewModelScope.launch {
            engine1.updateAvatarPhoto("")
                .onSuccess { _snackbarMessage.value = "Profile photo removed." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not remove photo." }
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
        quietEnd: Long,
        aiConsentAccepted: Boolean? = null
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
                quietEnd = quietEnd,
                aiConsentAccepted = aiConsentAccepted
            ).onSuccess {
                prefsManager.saveReminderConfigSnapshot(
                    ReminderRuntimeConfig(
                        habitRemindersEnabled = habitReminders,
                        taskRemindersEnabled = taskReminders,
                        quietHoursStart = quietStart,
                        quietHoursEnd = quietEnd
                    )
                )
                _snackbarMessage.value = "Reminder & privacy settings saved."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save preferences."
            }
        }
    }

    fun acceptAiCoachConsent(shareHabits: Boolean, shareStats: Boolean) {
        val existing = currentData()?.privateSettings
        updatePrivateSettings(
            aiEnabled = true,
            aiShareHabits = shareHabits,
            aiShareStats = shareStats,
            habitReminders = existing?.habitRemindersEnabled ?: true,
            taskReminders = existing?.taskRemindersEnabled ?: true,
            socialNotifs = existing?.socialNotificationsEnabled ?: true,
            quietStart = existing?.quietHoursStart ?: 23L,
            quietEnd = existing?.quietHoursEnd ?: 7L,
            aiConsentAccepted = true
        )
    }

    fun setDeactivated(deactivated: Boolean) {
        viewModelScope.launch {
            engine1.setDeactivated(deactivated)
                .onSuccess {
                    _snackbarMessage.value = if (deactivated) "Account paused." else "Account reactivated!"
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
            ).onSuccess { _snackbarMessage.value = "Organiser application submitted for review." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Application failed." }
        }
    }

    fun clearLocalRemindersAndCache() {
        viewModelScope.launch {
            val schedules = prefsManager.getReminderSchedulesSnapshot()
            schedules.forEach { ReminderEngine.cancelReminder(appContext, it.itemId) }
            prefsManager.clearReminderSchedules()
            _snackbarMessage.value = if (schedules.isEmpty()) {
                "No scheduled local reminders to clear."
            } else {
                "Cleared ${schedules.size} scheduled reminder(s)."
            }
        }
    }

    fun deleteAccountPermanently(
        activityContext: Context,
        credentialManager: CredentialManager
    ) {
        if (_isDeletingAccount.value) return
        viewModelScope.launch {
            _isDeletingAccount.value = true
            val reauthResult = reauthenticateWithGoogle(activityContext, credentialManager)
            if (reauthResult.isFailure) {
                _snackbarMessage.value = reauthResult.exceptionOrNull()?.localizedMessage
                    ?: "Verification failed. Account was not deleted."
                _isDeletingAccount.value = false
                return@launch
            }

            withContext(NonCancellable) {
                stopFocusTimerAndAudio()
                val schedules = runCatching { prefsManager.getReminderSchedulesSnapshot() }.getOrDefault(emptyList())
                schedules.forEach { ReminderEngine.cancelReminder(appContext, it.itemId) }

                val purgeResult = engine1.purgeUserAccountData(currentUserId)
                if (purgeResult.isFailure) {
                    _snackbarMessage.value = purgeResult.exceptionOrNull()?.localizedMessage
                        ?: "Could not delete all cloud data. Please try again."
                    _isDeletingAccount.value = false
                    return@withContext
                }

                runCatching { FocusTimerController.stopAndClear(appContext) }
                runCatching { prefsManager.clearAllPreferences() }
                runCatching { WidgetSnapshotStore.clearOnSignOut(appContext) }
                runCatching { auth.currentUser?.delete()?.await() }
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                auth.signOut()
                _isDeletingAccount.value = false
            }
        }
    }

    // --- FOCUS TIMER, CONTINUOUS MUSIC & COMPLETION CHIMES ---

    fun selectFocusPresetSeconds(seconds: Int) {
        FocusTimerController.selectPreset(appContext, seconds) { _snackbarMessage.value = it }
    }

    fun addFocusMinutes(minutes: Int) {
        FocusTimerController.addMinutes(appContext, minutes)
    }

    fun applyCustomFocusDuration(hours: Int, minutes: Int, seconds: Int) {
        FocusTimerController.applyCustomDuration(appContext, hours, minutes, seconds) {
            _snackbarMessage.value = it
        }
    }

    fun setCustomFocusLabel(label: String) {
        FocusTimerController.setCustomLabel(label)
    }

    fun setLinkedFocusItem(title: String?) {
        FocusTimerController.setLinkedItem(title)
    }

    fun selectFocusTrack(track: FocusTrack) {
        FocusTimerController.selectTrack(appContext, track)
    }

    fun setFocusMusicVolume(volume: Float) {
        FocusTimerController.setVolume(volume)
    }

    fun togglePreviewFocusTrack() {
        FocusTimerController.togglePreviewTrack { _snackbarMessage.value = it }
    }

    fun selectCompletionChime(chime: CompletionChime) {
        FocusTimerController.selectCompletionChime(chime)
    }

    fun previewCompletionChime() {
        FocusTimerController.previewCompletionChime(appContext) { _snackbarMessage.value = it }
    }

    fun stopCompletionAlarm() {
        FocusTimerController.stopCompletionAlarm()
    }

    fun syncFocusTimerClockOnResume() {
        FocusTimerController.syncClockOnResume(appContext) { _snackbarMessage.value = it }
    }

    fun toggleFocusRunning() {
        FocusTimerController.toggleRunning(appContext) { _snackbarMessage.value = it }
    }

    fun resetFocusTimer() {
        FocusTimerController.reset(appContext)
    }

    fun stopFocusTimerAndAudio() {
        FocusTimerController.stopAndClear(appContext)
    }

    override fun onCleared() {
        aiCoachJob?.cancel()
        super.onCleared()
    }

    fun buildFullBackupJsonSnapshot(): String {
        val data = currentData()
        return DataExportFormatter.buildFullBackupJson(
            userId = data?.userId ?: currentUserId,
            profile = data?.profile,
            habits = data?.habits.orEmpty(),
            tasks = data?.tasks.orEmpty(),
            checkIns = data?.checkIns.orEmpty(),
            reminders = data?.reminderSchedules.orEmpty()
        )
    }

    fun buildCheckInsCsvExport(): String {
        val data = currentData()
        return DataExportFormatter.buildCheckInsCsv(
            habits = data?.habits.orEmpty(),
            checkIns = data?.checkIns.orEmpty()
        )
    }

    fun exportPersonalData() {
        val data = currentData() ?: return
        viewModelScope.launch {
            val payload = withContext(Dispatchers.Default) {
                DataExportFormatter.buildFullBackupJson(
                    userId = data.userId,
                    profile = data.profile,
                    habits = data.habits,
                    tasks = data.tasks,
                    checkIns = data.checkIns,
                    reminders = data.reminderSchedules
                )
            }
            _exportedJson.value = payload
        }
    }

    fun loadAdminConsole() {
        viewModelScope.launch {
            _adminConsoleState.value = UiState.Loading
            val queueRes = engine4.loadAdminQueue()
            val logsRes = engine4.loadAuditLogs()
            val challengesRes = engine3.loadAllChallengesForAdmin()
            val usersRes = engine1.loadAllUsersForAdmin()
            val campusReqsRes = engine3.loadCampusRequestsForAdmin()
            val memberReqsRes = engine3.loadCollegeMembershipRequestsForAdmin()
            val collegesRes = engine3.loadVerifiedCollegesForAdmin()
            if (queueRes.isSuccess) {
                val (reqs, reps) = queueRes.getOrThrow()
                _adminConsoleState.value = UiState.Success(
                    AdminConsoleData(
                        organiserRequests = reqs.sortedByDescending { it.status == "PENDING" },
                        campusRequests = campusReqsRes.getOrDefault(emptyList()).sortedByDescending { it.status == "PENDING" },
                        collegeMembershipRequests = memberReqsRes.getOrDefault(emptyList()).sortedByDescending { it.status == "PENDING" },
                        verifiedColleges = collegesRes.getOrDefault(emptyList()),
                        reports = reps.sortedByDescending { it.status == "OPEN" },
                        auditLogs = logsRes.getOrDefault(emptyList()),
                        allChallenges = challengesRes.getOrDefault(emptyList()),
                        allUsers = usersRes.getOrDefault(emptyList())
                    )
                )
            } else {
                _adminConsoleState.value = UiState.Error(
                    queueRes.exceptionOrNull()?.localizedMessage ?: "Admin access required."
                )
            }
        }
    }

    fun adminReviewCollegeMembershipRequest(req: CollegeMembershipRequest, approve: Boolean) {
        viewModelScope.launch {
            engine3.reviewCollegeMembershipRequest(req.id, approve)
                .onSuccess {
                    _snackbarMessage.value = if (approve) {
                        "Verified ${req.userName} for ${req.collegeName}."
                    } else {
                        "Declined membership request."
                    }
                    loadAdminConsole()
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not review membership request."
                }
        }
    }

    fun reviewOrganiserRequest(req: OrganiserRequest, approve: Boolean) {
        viewModelScope.launch {
            engine4.approveOrganiserRequest(req, approve)
                .onSuccess {
                    _snackbarMessage.value = if (approve) "Organiser approved." else "Request declined."
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Review failed." }
        }
    }

    fun adminReviewCampusRequest(req: CampusVerificationRequest, approve: Boolean) {
        viewModelScope.launch {
            engine3.adminReviewCampusRequest(req, approve)
                .onSuccess {
                    _snackbarMessage.value = if (approve) {
                        "Verified & published ${req.collegeName}!"
                    } else {
                        "Rejected campus request."
                    }
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Campus verification failed." }
        }
    }

    fun adminDeleteVerifiedCollege(college: CollegeCommunity) {
        viewModelScope.launch {
            engine3.adminDeleteVerifiedCollege(college.id, college.name)
                .onSuccess {
                    _snackbarMessage.value = "Removed ${college.name}."
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not remove campus." }
        }
    }

    fun resolveReport(report: ModerationReport, status: String, note: String) {
        viewModelScope.launch {
            engine4.resolveReport(report, status, note)
                .onSuccess {
                    _snackbarMessage.value = "Issue report marked $status."
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Resolution failed." }
        }
    }

    fun adminCreatePlatformChallenge(
        title: String,
        description: String,
        category: String,
        targetValue: Long,
        unit: String,
        durationDays: Long,
        xpReward: Long,
        coinReward: Long,
        rulesSummary: String,
        officialCollege: Boolean
    ) {
        viewModelScope.launch {
            engine3.adminCreatePlatformChallenge(
                title = title,
                description = description,
                category = category,
                targetValue = targetValue,
                unit = unit,
                durationDays = durationDays,
                xpReward = xpReward,
                coinReward = coinReward,
                rulesSummary = rulesSummary,
                officialCollege = officialCollege
            ).onSuccess {
                _snackbarMessage.value = "Challenge \"$title\" published."
                loadAdminConsole()
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to create challenge."
            }
        }
    }

    fun adminTogglePlatformChallenge(challenge: Challenge, makePlatform: Boolean) {
        viewModelScope.launch {
            engine3.adminSetChallengePlatformStatus(challenge, makePlatform)
                .onSuccess {
                    _snackbarMessage.value = if (makePlatform) {
                        "\"${challenge.title}\" marked Official."
                    } else {
                        "\"${challenge.title}\" moved to Community."
                    }
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Update failed." }
        }
    }

    fun adminSetChallengeModeration(challenge: Challenge, moderationStatus: String, visibility: String) {
        viewModelScope.launch {
            engine3.adminUpdateChallengeModeration(challenge, moderationStatus, visibility)
                .onSuccess {
                    _snackbarMessage.value = "Challenge updated to $moderationStatus."
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Moderation failed." }
        }
    }

    fun adminUpdateUserRole(targetUser: UserProfile, newRole: UserRole) {
        viewModelScope.launch {
            engine4.adminUpdateUserRole(targetUser, newRole.name)
                .onSuccess {
                    _snackbarMessage.value = "${targetUser.displayName} is now ${newRole.name.lowercase()}."
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Role update failed." }
        }
    }

    fun adminAddVerifiedCollege(name: String, city: String, departmentsCsv: String, hostelsCsv: String) {
        viewModelScope.launch {
            val depts = departmentsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val hostels = hostelsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            engine3.adminCreateVerifiedCollege(name, city, depts, hostels)
                .onSuccess {
                    _snackbarMessage.value = "Verified campus \"$name\" added!"
                    loadAdminConsole()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not add college." }
        }
    }
}
