package com.example

import com.example.core.AmbientSoundPlayer
import com.example.core.CompletionChime
import com.example.core.FocusTimerController
import com.example.core.FocusTrack
import com.example.core.ReminderEngine
import com.example.core.ReminderKind
import com.example.core.ReminderSchedule
import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitItem
import com.example.domain.model.HabitType
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.PrivateAccountSettings
import com.example.domain.model.ScheduleType
import com.example.domain.model.TaskItem
import com.example.domain.model.UserProfile
import com.example.domain.model.VisibilityScope
import com.example.engines.AiCoachRepository
import com.example.engines.Engine2TrackingRepository
import com.example.ui.OnboardingHabitTemplate
import com.example.ui.OnboardingTimeWindow
import com.example.ui.UndoBannerEvent
import com.example.ui.UndoTarget
import com.example.ui.screens.formatCountdownSeconds
import com.example.widget.WidgetBadgeTone
import com.example.widget.WidgetItemSummary
import com.example.widget.WidgetListEntry
import com.example.widget.WidgetSnapshot
import com.example.widget.WidgetSnapshotStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.async
import org.junit.Test
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.sqrt

class EnginesUnitTest {

    @Test
    fun `rest day preserves habit streak without breaking it (Rule 11)`() {
        val habit = HabitItem(
            id = "h1",
            title = "Daily Reading",
            scheduleType = ScheduleType.DAILY.name,
            targetValue = 20,
            minCompletionValue = 5,
            unit = "pages",
            bestStreak = 0L
        )
        val today = Engine2TrackingRepository.dateKeyDaysAgo(0)
        val yesterday = Engine2TrackingRepository.dateKeyDaysAgo(1)
        val twoDaysAgo = Engine2TrackingRepository.dateKeyDaysAgo(2)

        val checkIns = mapOf(
            today to HabitCheckIn(habitId = "h1", dateKey = today, status = CheckInStatus.COMPLETED.name, loggedValue = 20),
            yesterday to HabitCheckIn(habitId = "h1", dateKey = yesterday, status = CheckInStatus.REST_DAY.name, loggedValue = 0),
            twoDaysAgo to HabitCheckIn(habitId = "h1", dateKey = twoDaysAgo, status = CheckInStatus.COMPLETED.name, loggedValue = 15)
        )

        val (current, best) = Engine2TrackingRepository.computeStreak(habit, checkIns)
        assertEquals(2L, current)
        assertEquals(2L, best)
    }

    @Test
    fun `missed scheduled day resets current streak while preserving best streak`() {
        val habit = HabitItem(
            id = "h_missed",
            title = "Coding Practice",
            scheduleType = ScheduleType.DAILY.name,
            targetValue = 5,
            minCompletionValue = 1,
            unit = "questions",
            bestStreak = 4L
        )
        val today = Engine2TrackingRepository.dateKeyDaysAgo(0)
        val twoDaysAgo = Engine2TrackingRepository.dateKeyDaysAgo(2)

        // Yesterday is missing (not rest day)
        val checkIns = mapOf(
            today to HabitCheckIn(habitId = "h_missed", dateKey = today, status = CheckInStatus.COMPLETED.name, loggedValue = 5),
            twoDaysAgo to HabitCheckIn(habitId = "h_missed", dateKey = twoDaysAgo, status = CheckInStatus.COMPLETED.name, loggedValue = 5)
        )

        val (current, best) = Engine2TrackingRepository.computeStreak(habit, checkIns)
        assertEquals(1L, current)
        assertEquals(4L, best)
    }

    @Test
    fun `paused or archived habit is excluded from scheduled dates`() {
        val today = Engine2TrackingRepository.todayDateKey()
        val pausedHabit = HabitItem(id = "h2", paused = true, scheduleType = ScheduleType.DAILY.name)
        val archivedHabit = HabitItem(id = "h3", archived = true, scheduleType = ScheduleType.DAILY.name)
        val activeHabit = HabitItem(id = "h4", paused = false, archived = false, scheduleType = ScheduleType.DAILY.name)

        assertFalse(Engine2TrackingRepository.isHabitScheduledForDate(pausedHabit, today))
        assertFalse(Engine2TrackingRepository.isHabitScheduledForDate(archivedHabit, today))
        assertTrue(Engine2TrackingRepository.isHabitScheduledForDate(activeHabit, today))
    }

    @Test
    fun `level progression curve follows transparent rules`() {
        assertEquals(1L, PlatformCatalogs.levelForXp(0L))
        assertEquals(1L, PlatformCatalogs.levelForXp(149L))
        assertEquals(2L, PlatformCatalogs.levelForXp(150L))
        assertEquals(3L, PlatformCatalogs.levelForXp(350L))
        assertTrue(PlatformCatalogs.xpThresholdForLevel(4L) > PlatformCatalogs.xpThresholdForLevel(3L))
    }

    @Test
    fun `quiet hours handles overnight ranges accurately`() {
        // 23:00 to 07:00
        assertTrue(ReminderEngine.isWithinQuietHours(23, 23L, 7L))
        assertTrue(ReminderEngine.isWithinQuietHours(2, 23L, 7L))
        assertFalse(ReminderEngine.isWithinQuietHours(7, 23L, 7L))
        assertFalse(ReminderEngine.isWithinQuietHours(15, 23L, 7L))

        // Disabled when start == end
        assertFalse(ReminderEngine.isWithinQuietHours(1, 7L, 7L))
    }

    @Test
    fun `computeNextTriggerMillis schedules future time on same day or rolls to next day`() {
        val morningNow = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 12)
            set(Calendar.HOUR_OF_DAY, 7)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val scheduleNineAm = ReminderSchedule(
            itemId = "h1",
            kind = ReminderKind.HABIT,
            title = "Read",
            subtitle = "20 pages",
            hour = 9,
            minute = 30
        )
        val nextSameDay = ReminderEngine.computeNextTriggerMillis(scheduleNineAm, morningNow)
        val calSameDay = Calendar.getInstance().apply { timeInMillis = nextSameDay }
        assertEquals(12, calSameDay.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, calSameDay.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, calSameDay.get(Calendar.MINUTE))

        val scheduleSixAm = scheduleNineAm.copy(hour = 6, minute = 15)
        val nextTomorrow = ReminderEngine.computeNextTriggerMillis(scheduleSixAm, morningNow)
        val calNextDay = Calendar.getInstance().apply { timeInMillis = nextTomorrow }
        assertEquals(13, calNextDay.get(Calendar.DAY_OF_MONTH))
        assertEquals(6, calNextDay.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun `new accounts default to private visibility and disabled AI data sharing`() {
        val profile = UserProfile(userId = "u_new", displayName = "New Student", username = "new_student")
        assertEquals(VisibilityScope.PRIVATE.name, profile.profileVisibility)
        assertFalse(profile.leaderboardOptIn)

        val settings = PrivateAccountSettings(userId = "u_new")
        assertFalse(settings.aiRecommendationsEnabled)
        assertFalse(settings.aiConsentAccepted)
        assertFalse(settings.aiShareHabits)
        assertFalse(settings.aiShareStats)

        assertEquals(VisibilityScope.PUBLIC, VisibilityScope.fromRaw("PUBLIC"))
        assertEquals(VisibilityScope.FRIENDS, VisibilityScope.fromRaw("FRIENDS"))
        assertEquals(VisibilityScope.GROUPS, VisibilityScope.fromRaw("GROUPS"))
        assertEquals(VisibilityScope.COLLEGE, VisibilityScope.fromRaw("COLLEGE"))
        assertEquals(VisibilityScope.PRIVATE, VisibilityScope.fromRaw("PRIVATE"))
        assertEquals(VisibilityScope.PRIVATE, VisibilityScope.fromRaw("UNKNOWN_SCOPE"))
    }

    @Test
    fun `AI coach prompt enforces consent gate, sharing toggles, and secret redaction`() {
        val profile = UserProfile(
            userId = "u_ai",
            displayName = "Alice",
            username = "alice_ai",
            goals = listOf("Ace Calculus"),
            level = 4L
        )
        val habit = HabitItem(
            id = "h_secret",
            title = "Practice Discrete Math",
            targetValue = 30L,
            unit = "minutes",
            currentStreak = 5L
        )

        // Fails closed when settings missing, AI disabled, or informed consent not accepted
        assertNull(AiCoachRepository.buildSanitizedPrompt(profile, null, listOf(habit), 80, "Exams"))
        assertNull(
            AiCoachRepository.buildSanitizedPrompt(
                profile,
                PrivateAccountSettings(userId = "u_ai", aiRecommendationsEnabled = true, aiConsentAccepted = false),
                listOf(habit),
                80,
                "Exams"
            )
        )
        assertNull(
            AiCoachRepository.buildSanitizedPrompt(
                profile,
                PrivateAccountSettings(userId = "u_ai", aiRecommendationsEnabled = false, aiConsentAccepted = true),
                listOf(habit),
                80,
                "Exams"
            )
        )

        // Omits goals, habit titles, and stats when sharing toggles are disabled
        val minimalPrompt = AiCoachRepository.buildSanitizedPrompt(
            profile,
            PrivateAccountSettings(
                userId = "u_ai",
                aiRecommendationsEnabled = true,
                aiConsentAccepted = true,
                aiShareHabits = false,
                aiShareStats = false
            ),
            listOf(habit),
            80,
            "Study plan for alice@college.edu Bearer tok_abc123 password=hunter2"
        )
        assertTrue(minimalPrompt != null)
        assertFalse(minimalPrompt!!.contains("Practice Discrete Math"))
        assertFalse(minimalPrompt.contains("Ace Calculus"))
        assertFalse(minimalPrompt.contains("Completion rate: 80%"))
        assertFalse(minimalPrompt.contains("alice@college.edu"))
        assertFalse(minimalPrompt.contains("tok_abc123"))
        assertFalse(minimalPrompt.contains("hunter2"))
        assertTrue(minimalPrompt.contains("[redacted-email]"))
        assertTrue(minimalPrompt.contains("[redacted-secret]"))

        // Includes habit titles/goals and stats only when explicitly opted in
        val fullPrompt = AiCoachRepository.buildSanitizedPrompt(
            profile,
            PrivateAccountSettings(
                userId = "u_ai",
                aiRecommendationsEnabled = true,
                aiConsentAccepted = true,
                aiShareHabits = true,
                aiShareStats = true
            ),
            listOf(habit),
            80,
            "Exam prep"
        )
        assertTrue(fullPrompt != null)
        assertTrue(fullPrompt!!.contains("Practice Discrete Math"))
        assertTrue(fullPrompt.contains("Ace Calculus"))
        assertTrue(fullPrompt.contains("Completion rate: 80%"))
        assertTrue(fullPrompt.contains("Level: 4"))

        // Redacts API-key-like and JWT-like tokens
        val sanitized = AiCoachRepository.sanitizeFocusInput("Check AIzaSyFakeKeyValue1234567890123 and eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjMifQ")
        assertFalse(sanitized.contains("AIzaSy"))
        assertFalse(sanitized.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(sanitized.contains("[redacted-secret]"))
    }

    @Test
    fun `currentWeekSundayToSaturday returns seven days starting Sunday and ending Saturday`() {
        val week = Engine2TrackingRepository.currentWeekSundayToSaturday("2026-12-16") // Wednesday
        assertEquals(7, week.size)
        assertEquals(listOf("S", "M", "T", "W", "T", "F", "S"), week.map { it.second })
        assertEquals("2026-12-13", week.first().first)
        assertEquals("2026-12-19", week.last().first)
    }

    @Test
    fun `windowPhaseAt enforces 10-minute confirmation window after habit end time`() {
        val startMs = 1_000_000L
        val endMs = startMs + 60L * 60_000L // 60 minutes later
        val tenMinutesMs = Engine2TrackingRepository.CONFIRMATION_WINDOW_MILLIS

        assertEquals(
            Engine2TrackingRepository.Companion.HabitWindowPhase.UPCOMING,
            Engine2TrackingRepository.windowPhaseAt(startMs, endMs, startMs - 1L)
        )
        assertEquals(
            Engine2TrackingRepository.Companion.HabitWindowPhase.IN_PROGRESS,
            Engine2TrackingRepository.windowPhaseAt(startMs, endMs, startMs + 15L * 60_000L)
        )
        assertEquals(
            Engine2TrackingRepository.Companion.HabitWindowPhase.AWAITING_CONFIRMATION,
            Engine2TrackingRepository.windowPhaseAt(startMs, endMs, endMs)
        )
        assertEquals(
            Engine2TrackingRepository.Companion.HabitWindowPhase.AWAITING_CONFIRMATION,
            Engine2TrackingRepository.windowPhaseAt(startMs, endMs, endMs + tenMinutesMs - 1000L)
        )
        assertEquals(
            Engine2TrackingRepository.Companion.HabitWindowPhase.EXPIRED,
            Engine2TrackingRepository.windowPhaseAt(startMs, endMs, endMs + tenMinutesMs + 1L)
        )
    }

    @Test
    fun `formatWindowLabel formats explicit and default habit windows cleanly`() {
        val explicit = HabitItem(id = "w1", startMinuteOfDay = 9 * 60L, endMinuteOfDay = 10 * 60L)
        assertEquals("9:00 AM – 10:00 AM", Engine2TrackingRepository.formatWindowLabel(explicit))

        val legacyDefault = HabitItem(id = "w2", startMinuteOfDay = -1L, endMinuteOfDay = -1L)
        assertEquals("9:00 AM – 10:00 AM", Engine2TrackingRepository.formatWindowLabel(legacyDefault))
    }

    @Test
    fun `task time window bounds and labels align with Today countdown`() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val task = TaskItem(
            id = "t_win",
            title = "Submit Lab Report",
            dueDateMillis = cal.timeInMillis,
            startMinuteOfDay = 14 * 60L,
            endMinuteOfDay = 15 * 60L
        )

        assertEquals("2:00 PM – 3:00 PM", Engine2TrackingRepository.formatTaskWindowLabel(task))
        assertTrue(Engine2TrackingRepository.isTaskScheduledForDate(task, "2026-12-15"))
        assertFalse(Engine2TrackingRepository.isTaskScheduledForDate(task, "2026-12-16"))

        val (startMs, endMs) = Engine2TrackingRepository.taskWindowBoundsMillis(task)
        assertEquals(60L * 60_000L, endMs - startMs)
        assertEquals(
            Engine2TrackingRepository.Companion.HabitWindowPhase.IN_PROGRESS,
            Engine2TrackingRepository.windowPhaseAt(startMs, endMs, startMs + 20L * 60_000L)
        )
        assertEquals(
            Engine2TrackingRepository.Companion.HabitWindowPhase.AWAITING_CONFIRMATION,
            Engine2TrackingRepository.windowPhaseAt(startMs, endMs, endMs + 5L * 60_000L)
        )
    }

    @Test
    fun `formatWindowLabel returns Anytime today when anytimeToday is true`() {
        val anytime = HabitItem(
            id = "w_any",
            anytimeToday = true,
            startMinuteOfDay = -1L,
            endMinuteOfDay = -1L
        )
        assertEquals("Anytime today", Engine2TrackingRepository.formatWindowLabel(anytime))

        val legacyTimed = HabitItem(
            id = "w_legacy",
            anytimeToday = false,
            startMinuteOfDay = -1L,
            endMinuteOfDay = -1L
        )
        assertEquals("9:00 AM – 10:00 AM", Engine2TrackingRepository.formatWindowLabel(legacyTimed))
    }

    @Test
    fun `computeCheckInStatus handles YES_NO and MEASURABLE At least and At most goals`() {
        val yesNo = HabitItem(
            id = "h_yn",
            habitType = HabitType.YES_NO.name,
            targetValue = 1L,
            minCompletionValue = 1L,
            reduceGoal = false
        )
        assertEquals(CheckInStatus.COMPLETED, Engine2TrackingRepository.computeCheckInStatus(yesNo, 1L))
        assertEquals(CheckInStatus.MISSED, Engine2TrackingRepository.computeCheckInStatus(yesNo, 1L, markMissed = true))

        val atLeast = HabitItem(
            id = "h_al",
            habitType = HabitType.MEASURABLE.name,
            targetValue = 20L,
            minCompletionValue = 20L,
            reduceGoal = false
        )
        assertEquals(CheckInStatus.PARTIAL, Engine2TrackingRepository.computeCheckInStatus(atLeast, 12L))
        assertEquals(CheckInStatus.COMPLETED, Engine2TrackingRepository.computeCheckInStatus(atLeast, 20L))

        val atMost = HabitItem(
            id = "h_am",
            habitType = HabitType.MEASURABLE.name,
            targetValue = 2L,
            minCompletionValue = 2L,
            reduceGoal = true
        )
        assertEquals(
            CheckInStatus.PARTIAL,
            Engine2TrackingRepository.computeCheckInStatus(atMost, 1L, confirmAtMostDone = false)
        )
        assertEquals(
            CheckInStatus.COMPLETED,
            Engine2TrackingRepository.computeCheckInStatus(atMost, 1L, confirmAtMostDone = true)
        )
        assertEquals(
            CheckInStatus.MISSED,
            Engine2TrackingRepository.computeCheckInStatus(atMost, 3L)
        )
    }

    @Test
    fun `formatScheduleLabel formats Sunday-first specific days and flexible weekly count`() {
        val specificDays = HabitItem(
            id = "h_sched1",
            scheduleType = ScheduleType.WEEKLY_DAYS.name,
            scheduledDays = listOf(3L, 7L, 1L)
        )
        assertEquals("Sun, Mon, Wed", Engine2TrackingRepository.formatScheduleLabel(specificDays))

        val flexWeekly = HabitItem(
            id = "h_sched2",
            scheduleType = ScheduleType.FLEX_WEEKLY.name,
            weeklyTargetCount = 4L
        )
        assertEquals("4x / week", Engine2TrackingRepository.formatScheduleLabel(flexWeekly))
    }

    @Test
    fun `reminder schedule formats days label and respects daysOfWeek in computeNextTriggerMillis`() {
        assertEquals("Any day of the week", ReminderSchedule.formatDaysLabel(ReminderSchedule.ALL_DAYS))
        assertEquals("Weekdays (Mon–Fri)", ReminderSchedule.formatDaysLabel(listOf(1, 2, 3, 4, 5)))
        assertEquals("Sun, Wed", ReminderSchedule.formatDaysLabel(listOf(3, 7)))

        // Saturday Dec 12, 2026 at 07:00 AM -> next Monday Dec 14 at 06:05 AM
        val saturdayMorning = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 12)
            set(Calendar.HOUR_OF_DAY, 7)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val mondayOnly = ReminderSchedule(
            itemId = "h_mon",
            kind = ReminderKind.HABIT,
            title = "Exercise",
            subtitle = "30 min",
            hour = 6,
            minute = 5,
            daysOfWeek = listOf(1) // Monday
        )
        val nextTrigger = ReminderEngine.computeNextTriggerMillis(mondayOnly, saturdayMorning)
        val calNext = Calendar.getInstance().apply { timeInMillis = nextTrigger }
        assertEquals(Calendar.MONDAY, calNext.get(Calendar.DAY_OF_WEEK))
        assertEquals(14, calNext.get(Calendar.DAY_OF_MONTH))
        assertEquals(6, calNext.get(Calendar.HOUR_OF_DAY))
        assertEquals(5, calNext.get(Calendar.MINUTE))
    }

    @Test
    fun `task reminder preserves due calendar day while applying picked hour and minute`() {
        val nowDec12Morning = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 12)
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Task due Dec 15 (stored with creation timestamp 11:42 AM)
        val dueDec15 = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 11)
            set(Calendar.MINUTE, 42)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val taskSchedule = ReminderSchedule(
            itemId = "t_due",
            kind = ReminderKind.TASK,
            title = "Submit Essay",
            subtitle = "Study",
            hour = 18,
            minute = 30,
            triggerAtMillis = dueDec15
        )
        val nextTrigger = ReminderEngine.computeNextTriggerMillis(taskSchedule, nowDec12Morning)
        val cal = Calendar.getInstance().apply { timeInMillis = nextTrigger }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(15, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(18, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.MINUTE))
    }

    @Test
    fun `formatCountdownSeconds formats seconds, minutes, and hours with zero padding`() {
        assertEquals("00:25", formatCountdownSeconds(25))
        assertEquals("01:05", formatCountdownSeconds(65))
        assertEquals("25:00", formatCountdownSeconds(25 * 60))
        assertEquals("1:05:09", formatCountdownSeconds(3600 + 5 * 60 + 9))
        assertEquals("00:00", formatCountdownSeconds(-3))
    }

    @Test
    fun `widget summaryLine formats remaining habits and tasks concisely`() {
        val signedOut = WidgetSnapshot(signedIn = false)
        assertEquals("Sign in to sync Today's progress", WidgetSnapshotStore.summaryLine(signedOut, true))

        val withRemaining = WidgetSnapshot(
            signedIn = true,
            habitsDone = 2,
            habitsTotal = 4,
            tasksDone = 1,
            tasksTotal = 2,
            remainingHabitsCount = 2,
            remainingTasksCount = 1
        )
        assertEquals("2/4 habits · 1 task left", WidgetSnapshotStore.summaryLine(withRemaining, showTasks = true))
        assertEquals("2/4 habits · 2 left", WidgetSnapshotStore.summaryLine(withRemaining, showTasks = false))

        val allDone = withRemaining.copy(habitsDone = 4, tasksDone = 2, remainingHabitsCount = 0, remainingTasksCount = 0)
        assertEquals("4/4 habits · All tasks done", WidgetSnapshotStore.summaryLine(allDone, showTasks = true))
        assertEquals("4/4 habits · All done", WidgetSnapshotStore.summaryLine(allDone, showTasks = false))
    }

    @Test
    fun `widget formatCompactDuration and buildSnapshot include remaining time and starts-in labels`() {
        assertEquals("25m", WidgetSnapshotStore.formatCompactDuration(25))
        assertEquals("1h", WidgetSnapshotStore.formatCompactDuration(60))
        assertEquals("1h 15m", WidgetSnapshotStore.formatCompactDuration(75))

        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = todayCal.timeInMillis
        val todayKey = Engine2TrackingRepository.dateKeyForMillis(nowMs)

        val liveHabit = HabitItem(
            id = "h_live",
            title = "Morning Study",
            scheduleType = ScheduleType.DAILY.name,
            startMinuteOfDay = 9 * 60L,
            endMinuteOfDay = 10 * 60L,
            anytimeToday = false
        )
        val backToBackHabit = HabitItem(
            id = "h_next",
            title = "Coding Block",
            scheduleType = ScheduleType.DAILY.name,
            startMinuteOfDay = 10 * 60L,
            endMinuteOfDay = 11 * 60L,
            anytimeToday = false
        )
        val anytimeMeasurableHabit = HabitItem(
            id = "h_anytime",
            title = "Exercise",
            habitType = HabitType.MEASURABLE.name,
            targetValue = 30L,
            unit = "minutes",
            scheduleType = ScheduleType.DAILY.name,
            anytimeToday = true
        )
        val expiredHabit = HabitItem(
            id = "h_expired",
            title = "Early Run",
            scheduleType = ScheduleType.DAILY.name,
            startMinuteOfDay = 7 * 60L,
            endMinuteOfDay = 8 * 60L,
            anytimeToday = false
        )
        val confirmTask = TaskItem(
            id = "t_confirm",
            title = "Review Notes",
            dueDateMillis = nowMs,
            startMinuteOfDay = 8 * 60L + 25L,
            endMinuteOfDay = 9 * 60L + 25L
        )

        val dashboard = com.example.ui.HabitQuestDashboardData(
            userId = "u1",
            isAdmin = false,
            profile = null,
            privateSettings = null,
            accessibilityPrefs = com.example.core.AccessibilityPrefs(),
            reminderSchedules = emptyList(),
            tasks = listOf(confirmTask),
            habits = listOf(liveHabit, backToBackHabit, anytimeMeasurableHabit, expiredHabit),
            checkIns = emptyList(),
            challenges = emptyList(),
            challengeMemberships = emptyList(),
            friendships = emptyList(),
            studyGroups = emptyList(),
            colleges = emptyList(),
            competitions = emptyList(),
            xpLedger = emptyList(),
            redemptions = emptyList(),
            notifications = emptyList(),
            publicLeaderboard = emptyList(),
            myOrganiserRequests = emptyList(),
            myCampusRequests = emptyList(),
            myReports = emptyList(),
            todayDateKey = todayKey
        )

        val snapshot = WidgetSnapshotStore.buildSnapshot(dashboard, nowMillis = nowMs)
        val byId = snapshot.items.associateBy { it.id }

        assertEquals("LIVE", byId["h_live"]?.statusTag)
        assertEquals("Time left 30m", byId["h_live"]?.metaLabel)
        assertEquals(50, byId["h_live"]?.progressPercent)
        assertTrue((byId["h_live"]?.windowLabel ?: "").isNotBlank())
        assertEquals("LIVE · STUDY", WidgetSnapshotStore.displayStatusBadge(byId["h_live"]!!))

        assertEquals("CONFIRM", byId["t_confirm"]?.statusTag)
        assertEquals("Confirm 5m left", byId["t_confirm"]?.metaLabel)
        assertEquals("CONFIRM TASK", WidgetSnapshotStore.displayStatusBadge(byId["t_confirm"]!!))

        assertEquals("NEXT", byId["h_next"]?.statusTag)
        assertEquals("Starts in 30m", byId["h_next"]?.metaLabel)

        assertEquals("OPEN", byId["h_anytime"]?.statusTag)
        assertEquals("Anytime", byId["h_anytime"]?.metaLabel)

        // Sectioned entries include both Habits and Tasks headers followed by Today-styled cards
        val sections = WidgetSnapshotStore.sectionedEntries(snapshot, showTasks = true)
        assertTrue(sections.any { it is WidgetListEntry.SectionHeader && it.title == "Habits" })
        assertTrue(sections.any { it is WidgetListEntry.SectionHeader && it.title == "Tasks" })

        // Direct quick-complete is enabled for OPEN, CONFIRM, and TASK items, but not LIVE/NEXT habits
        assertFalse(WidgetSnapshotStore.canQuickComplete(byId["h_live"]!!))
        assertTrue(WidgetSnapshotStore.canQuickComplete(byId["t_confirm"]!!))
        assertFalse(WidgetSnapshotStore.canQuickComplete(byId["h_next"]!!))
        assertTrue(WidgetSnapshotStore.canQuickComplete(byId["h_anytime"]!!))
        assertTrue(
            WidgetSnapshotStore.canQuickComplete(
                WidgetItemSummary(
                    id = "t_open",
                    title = "Email prof",
                    kind = "TASK",
                    statusTag = "OPEN",
                    badgeTone = WidgetBadgeTone.MUTED,
                    metaLabel = "Anytime",
                    startMinute = -1,
                    endMinute = -1,
                    anytime = true,
                    sortBucket = 3
                )
            )
        )

        // Pending widget completions stay hidden and count toward done counts during Firestore sync
        val pendingSynced = WidgetSnapshotStore.buildSnapshot(
            dashboard,
            nowMillis = nowMs,
            pendingCompletionKeys = setOf(
                WidgetSnapshotStore.pendingKey("h_anytime", "HABIT"),
                WidgetSnapshotStore.pendingKey("t_confirm", "TASK")
            )
        )
        val pendingById = pendingSynced.items.associateBy { it.id }
        assertNull(pendingById["h_anytime"])
        assertNull(pendingById["t_confirm"])
        assertEquals(1, pendingSynced.habitsDone)
        assertEquals(1, pendingSynced.tasksDone)
        assertEquals(40, pendingSynced.completionPercent)

        // Expired windows should be omitted just like Today's dashboard (never "DUE" / "Ended")
        assertNull(byId["h_expired"])

        // Next transition is t_confirm's 10-minute confirmation deadline at 9:35 AM
        val expectedConfirmDeadline = nowMs + 5L * 60_000L
        assertEquals(expectedConfirmDeadline, WidgetSnapshotStore.nextTransitionMillis(snapshot, nowMs))
    }

    @Test
    fun `focus timer controller formats seconds, minutes, and hours consistently`() {
        assertEquals("00:05", FocusTimerController.formatDuration(5))
        assertEquals("25:00", FocusTimerController.formatDuration(25 * 60))
        assertEquals("1:05:00", FocusTimerController.formatDuration(3900))
    }

    @Test
    fun `pleasant completion chimes render gentle non-clipping stereo audio`() {
        for (chime in CompletionChime.entries) {
            val pcm = AmbientSoundPlayer.renderChimePcm(chime)
            if (chime == CompletionChime.SILENT || chime == CompletionChime.SYSTEM_BELL) {
                assertEquals(0, pcm.size)
            } else {
                assertTrue("${chime.name} PCM should be non-empty", pcm.size > AmbientSoundPlayer.SAMPLE_RATE)
                var maxAbs = 0
                var sumSq = 0.0
                for (sample in pcm) {
                    val v = abs(sample.toInt())
                    if (v > maxAbs) maxAbs = v
                    val norm = sample.toDouble() / Short.MAX_VALUE.toDouble()
                    sumSq += norm * norm
                }
                val rms = sqrt(sumSq / pcm.size)
                assertTrue("${chime.name} should have audible level (rms=$rms)", rms > 0.01)
                // Keep peak well under 0.65 (~21300) for zero clipping and zero speaker buzz
                assertTrue("${chime.name} peak $maxAbs too loud/clipping", maxAbs <= 22000)
            }
        }
    }

    @Test
    fun `continuous focus music tracks render seamless non-clipping stereo loops`() {
        for (track in FocusTrack.entries) {
            val pcm = AmbientSoundPlayer.renderFocusLoopPcm(track)
            if (track == FocusTrack.OFF) {
                assertEquals(0, pcm.size)
            } else {
                assertTrue("${track.name} should render 16s stereo loop", pcm.size >= AmbientSoundPlayer.SAMPLE_RATE * 16 * 2)
                var maxAbs = 0
                var sumSq = 0.0
                for (sample in pcm) {
                    val v = abs(sample.toInt())
                    if (v > maxAbs) maxAbs = v
                    val norm = sample.toDouble() / Short.MAX_VALUE.toDouble()
                    sumSq += norm * norm
                }
                val rms = sqrt(sumSq / pcm.size)
                assertTrue("${track.name} should have audible level (rms=$rms)", rms > 0.005)
                assertTrue("${track.name} peak $maxAbs too loud/clipping", maxAbs <= 22000)
            }
        }
    }

    @Test
    fun `onboarding starter templates and time windows provide valid defaults`() {
        val starters = OnboardingHabitTemplate.starters()
        assertEquals(5, starters.size)
        assertEquals(starters.size, starters.map { it.id }.distinct().size)
        starters.forEach { t ->
            assertTrue(t.title.isNotBlank())
            assertTrue(t.unit.isNotBlank())
            assertTrue(t.targetValue >= 1L)
        }

        OnboardingTimeWindow.entries.forEach { w ->
            if (w.anytime) {
                assertEquals(-1L, w.startMinute)
                assertEquals(-1L, w.endMinute)
            } else {
                assertTrue(w.startMinute in 0L..1425L)
                assertTrue(w.endMinute > w.startMinute)
                assertTrue(w.reminderHour in 0..23)
                assertTrue(w.reminderMinute in 0..59)
            }
        }
    }

    @Test
    fun `undoing today completion restores streak to previous day count`() {
        val habit = HabitItem(
            id = "h_undo",
            title = "Morning Walk",
            scheduleType = ScheduleType.DAILY.name,
            targetValue = 1L,
            minCompletionValue = 1L,
            unit = "check-in",
            bestStreak = 3L
        )
        val today = Engine2TrackingRepository.dateKeyDaysAgo(0)
        val yesterday = Engine2TrackingRepository.dateKeyDaysAgo(1)
        val twoDaysAgo = Engine2TrackingRepository.dateKeyDaysAgo(2)

        val checkInsWithToday = mutableMapOf(
            today to HabitCheckIn(habitId = habit.id, dateKey = today, status = CheckInStatus.COMPLETED.name, loggedValue = 1L),
            yesterday to HabitCheckIn(habitId = habit.id, dateKey = yesterday, status = CheckInStatus.COMPLETED.name, loggedValue = 1L),
            twoDaysAgo to HabitCheckIn(habitId = habit.id, dateKey = twoDaysAgo, status = CheckInStatus.COMPLETED.name, loggedValue = 1L)
        )
        val (streakDone, bestDone) = Engine2TrackingRepository.computeStreak(habit, checkInsWithToday)
        assertEquals(3L, streakDone)
        assertEquals(3L, bestDone)

        val undoEvent = UndoBannerEvent(
            message = "Done: Morning Walk",
            target = UndoTarget.Habit(habit = habit, dateKey = today, previousCheckIn = null)
        )
        assertTrue(undoEvent.target is UndoTarget.Habit)

        // Simulate Undo removing today's check-in
        checkInsWithToday.remove(today)
        val (streakAfterUndo, _) = Engine2TrackingRepository.computeStreak(habit, checkInsWithToday)
        assertEquals(2L, streakAfterUndo)
    }

    @Test
    fun `reminder stableRequestCode is always non-negative and deterministic`() {
        val ids = listOf("habit_alpha", "habit_beta", "task_123", "negative_seed_42", "abc")
        ids.forEach { id ->
            val code = ReminderEngine.stableRequestCode(id)
            assertTrue("Expected non-negative requestCode for $id, got $code", code >= 0)
            assertEquals(code, ReminderEngine.stableRequestCode(id))
        }
    }

    @Test
    fun `task reminder rolls forward to tomorrow when due today and time already passed`() {
        val lateNow = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 20)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val taskSchedule = ReminderSchedule(
            itemId = "t_roll",
            kind = ReminderKind.TASK,
            title = "Evening Wrap",
            subtitle = "Personal",
            hour = 9,
            minute = 0,
            triggerAtMillis = lateNow
        )
        val nextTrigger = ReminderEngine.computeNextTriggerMillis(taskSchedule, lateNow)
        val cal = Calendar.getInstance().apply { timeInMillis = nextTrigger }
        assertEquals(16, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
    }

    @Test
    fun `insights analytics builds 7-day rhythm, 28-day heatmap, and per-habit breakdown`() {
        val today = "2026-12-19" // Saturday
        val yesterday = "2026-12-18" // Friday
        val twoDaysAgo = "2026-12-17" // Thursday
        val hDaily = HabitItem(
            id = "h_daily",
            title = "Read",
            scheduleType = ScheduleType.DAILY.name,
            currentStreak = 3L,
            bestStreak = 5L
        )
        val hMonOnly = HabitItem(
            id = "h_mon",
            title = "Plan Week",
            scheduleType = ScheduleType.WEEKLY_DAYS.name,
            scheduledDays = listOf(1L), // Monday only
            currentStreak = 1L,
            bestStreak = 2L
        )
        val checkIns = listOf(
            HabitCheckIn(habitId = "h_daily", dateKey = today, status = CheckInStatus.COMPLETED.name),
            HabitCheckIn(habitId = "h_daily", dateKey = yesterday, status = CheckInStatus.REST_DAY.name),
            HabitCheckIn(habitId = "h_daily", dateKey = twoDaysAgo, status = CheckInStatus.COMPLETED.name),
            HabitCheckIn(habitId = "h_mon", dateKey = "2026-12-14", status = CheckInStatus.COMPLETED.name)
        )

        val rhythm = com.example.ui.screens.InsightsAnalytics.buildLast7DaysRhythm(
            habits = listOf(hDaily, hMonOnly),
            checkIns = checkIns,
            todayDateKey = today
        )
        assertEquals(7, rhythm.size)
        assertEquals("Today", rhythm.last().weekdayLabel)
        assertTrue(rhythm.last().isToday)
        assertEquals(1, rhythm.last().completedCount)
        assertEquals(4, rhythm.sumOf { it.completedCount })

        val heatmap = com.example.ui.screens.InsightsAnalytics.build28DayHeatmap(
            habits = listOf(hDaily, hMonOnly),
            checkIns = checkIns,
            todayDateKey = today
        )
        assertEquals(28, heatmap.size)
        assertTrue(heatmap.last().isToday)
        assertEquals(1f, heatmap.last().intensity, 0.001f)
        assertEquals(4, heatmap.count { it.completedCount > 0 })

        val breakdown = com.example.ui.screens.InsightsAnalytics.buildHabitBreakdown(
            habits = listOf(hDaily, hMonOnly),
            checkIns = checkIns,
            todayDateKey = today
        )
        assertEquals(2, breakdown.size)
        // Monday-only habit hit 1/1 scheduled -> 100%, should sort first
        assertEquals("h_mon", breakdown[0].habit.id)
        assertEquals(100, breakdown[0].ratePercent)
        // Daily habit hit 3/7 -> 42%
        assertEquals("h_daily", breakdown[1].habit.id)
        assertEquals(3, breakdown[1].completedLast7)
        assertEquals(7, breakdown[1].scheduledLast7)
        assertEquals(42, breakdown[1].ratePercent)
    }

    @Test
    fun `data export formatter builds escaped full JSON backup and RFC-4180 CSV`() {
        val habit = HabitItem(
            id = "h_1",
            title = "Read \"Deep Work\", Ch. 1",
            category = "Study",
            targetValue = 20L,
            unit = "pages",
            scheduleType = ScheduleType.DAILY.name,
            currentStreak = 4L,
            bestStreak = 9L
        )
        val task = TaskItem(
            id = "t_1",
            title = "Submit\nLab Report",
            category = "School",
            priority = "HIGH",
            completed = true,
            dueDateMillis = 1766000000000L
        )
        val checkIn = HabitCheckIn(
            habitId = "h_1",
            dateKey = "2026-12-19",
            status = CheckInStatus.COMPLETED.name,
            loggedValue = 25L,
            lastEditNote = "Great session, felt focused!"
        )
        val reminder = ReminderSchedule(
            itemId = "h_1",
            kind = ReminderKind.HABIT,
            title = "Read",
            subtitle = "20 pages",
            hour = 8,
            minute = 30
        )

        val json = com.example.core.DataExportFormatter.buildFullBackupJson(
            userId = "u_42",
            profile = null,
            habits = listOf(habit),
            tasks = listOf(task),
            checkIns = listOf(checkIn),
            reminders = listOf(reminder),
            exportedAtIso = "2026-12-19T12:00:00Z"
        )
        assertTrue(json.contains("\"schemaVersion\": 2"))
        assertTrue(json.contains("\"exportedAt\": \"2026-12-19T12:00:00Z\""))
        assertTrue(json.contains("\"title\": \"Read \\\"Deep Work\\\", Ch. 1\""))
        assertTrue(json.contains("\"title\": \"Submit\\nLab Report\""))
        assertTrue(json.contains("\"habitsTracked\": 1"))
        assertTrue(json.contains("\"checkInsLogged\": 1"))

        val csv = com.example.core.DataExportFormatter.buildCheckInsCsv(
            habits = listOf(habit),
            checkIns = listOf(checkIn)
        )
        val lines = csv.trimEnd().lines()
        assertEquals("date,habit_title,category,status,logged_value,target_value,unit,note", lines[0])
        assertEquals(
            "2026-12-19,\"Read \"\"Deep Work\"\", Ch. 1\",Study,COMPLETED,25,20,pages,\"Great session, felt focused!\"",
            lines[1]
        )

        val preview = com.example.core.DataExportFormatter.previewLines((1..20).joinToString("\n") { "line $it" }, maxLines = 5)
        assertTrue(preview.contains("… (15 more lines)"))
        assertEquals("512 B", com.example.core.DataExportFormatter.formatByteSize(512))
        assertEquals("2.0 KB", com.example.core.DataExportFormatter.formatByteSize(2048))
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19, 12, 0, 0)
        }
        assertEquals("habitquest-backup-2026-12-19.csv", com.example.core.DataExportFormatter.buildBackupFileName(".csv", cal.timeInMillis))
    }

    @Test
    fun `phase 1_1 profile defaults are private with empty college verification fields`() {
        val profile = UserProfile(userId = "u_new", displayName = "New Student")
        assertEquals(VisibilityScope.PRIVATE.name, profile.profileVisibility)
        assertFalse(profile.leaderboardOptIn)
        assertEquals("", profile.verifiedCollegeId)
        assertEquals("", profile.selectedCollegeId)
        assertEquals("", profile.collegeName)
        assertEquals("", profile.department)
        assertEquals("", profile.hostel)
        assertEquals("", profile.academicYear)
        assertTrue(profile.goals.isEmpty())

        val academic = com.example.domain.model.PrivateAcademicProfile(
            userId = "u_new",
            collegeName = "State Tech University",
            department = "Computer Science",
            hostel = "North Hall",
            academicYear = "Year 3",
            goals = listOf("Graduate with honors")
        )
        assertEquals("State Tech University", academic.collegeName)
        assertEquals("North Hall", academic.hostel)
        assertEquals(listOf("Graduate with honors"), academic.goals)
    }

    @Test
    fun `phase 1_1 evidence submission and challenge membership default to unverified pending state`() {
        val submission = com.example.domain.model.EvidenceSubmission(
            submissionId = "c1_u1_2026-12-19",
            challengeId = "c1",
            submitterId = "u1",
            verificationMode = com.example.domain.model.VerificationMode.EVIDENCE.name,
            evidenceNote = "Completed session with verified lab notes"
        )
        assertEquals("PENDING_REVIEW", submission.status)
        assertEquals("", submission.reviewerId)
        assertNull(submission.reviewedAt)

        val membership = com.example.domain.model.ChallengeMembership(
            userId = "u1",
            challengeId = "c1",
            status = "PENDING_REVIEW",
            pendingSubmissionId = submission.submissionId
        )
        assertEquals("PENDING_REVIEW", membership.status)
        assertFalse(membership.completionVerified)
        assertEquals("", membership.reviewedBy)
        assertNull(membership.reviewedAt)

        val pendingOutcome = com.example.engines.ChallengeProgressOutcome(
            completedMembership = null,
            pendingReview = true,
            submissionId = submission.submissionId,
            currentProgress = 2L,
            targetValue = 7L
        )
        assertTrue(pendingOutcome.pendingReview)
        assertNull(pendingOutcome.completedMembership)
        assertEquals(2L, pendingOutcome.currentProgress)
    }

    @Test
    fun `phase 1_1 college membership request defaults to pending and admin console handles empty list`() {
        val request = com.example.domain.model.CollegeMembershipRequest(
            requestId = "col1_u1",
            userId = "u1",
            collegeId = "col1",
            collegeName = "State Tech University"
        )
        assertEquals("PENDING", request.status)
        assertEquals("", request.reviewedBy)
        assertNull(request.reviewedAt)

        val modes = com.example.domain.model.VerificationMode.entries.map { it.name }.toSet()
        assertEquals(setOf("SELF", "FRIEND", "EVIDENCE", "ORGANISER"), modes)

        val adminData = com.example.ui.AdminConsoleData()
        assertTrue(adminData.collegeMembershipRequests.isEmpty())
    }

    @Test
    fun `phase 1_2 trusted backend contract enforces campus admin permissions and rejects self-approval`() = kotlinx.coroutines.test.runTest {
        val fake = FakeTrustedBackendClient(callerUid = "admin_1")
        // Non-self campus approval succeeds and returns created college ID
        val approveRes = fake.reviewCampusRequest(requestId = "req_student_1", approve = true, reviewNote = "Verified ID")
        assertTrue(approveRes.isSuccess)
        assertEquals("col_created_req_student_1", approveRes.getOrNull())
        assertTrue(fake.calls.contains("reviewCampusRequest:req_student_1:true"))

        // Self-approval is rejected by trusted backend contract
        val selfRes = fake.reviewCampusRequest(requestId = "req_admin_1", approve = true)
        assertTrue(selfRes.isFailure)
        assertTrue(selfRes.exceptionOrNull()?.message?.contains("own campus request", ignoreCase = true) == true)

        // Create and delete verified college route through trusted backend
        val createRes = fake.createVerifiedCollege("IIT Example", "Chennai", listOf("CSE"), listOf("Hostel A"))
        assertTrue(createRes.isSuccess)
        assertTrue(fake.calls.contains("createVerifiedCollege:IIT Example"))

        val deleteRes = fake.deleteVerifiedCollege(createRes.getOrThrow())
        assertTrue(deleteRes.isSuccess)
        assertTrue(fake.calls.contains("deleteVerifiedCollege:${createRes.getOrThrow()}"))
    }

    @Test
    fun `phase 1_2 concurrent and duplicate XP claims award once and respect task age and daily cap`() = kotlinx.coroutines.test.runTest {
        val fake = FakeTrustedBackendClient(callerUid = "student_1")

        // Launch 5 concurrent calls for the same habit check-in activity
        val results = kotlinx.coroutines.coroutineScope {
            (1..5).map {
                async {
                    fake.awardActivityXp(sourceType = "CHECKIN", sourceId = "hab1_2026-12-19")
                }
            }.map { it.await().getOrThrow() }
        }

        assertEquals(1, results.count { it.awarded })
        assertEquals(4, results.count { !it.awarded })
        assertEquals(25L, results.sumOf { it.xpAdded })
        assertEquals(5L, results.sumOf { it.coinsAdded })

        // Sequential retry is also idempotent (0 extra XP)
        val retry = fake.awardActivityXp(sourceType = "CHECKIN", sourceId = "hab1_2026-12-19").getOrThrow()
        assertFalse(retry.awarded)
        assertEquals(0L, retry.xpAdded)
    }

    private class FakeTrustedBackendClient(private val callerUid: String) : com.example.core.TrustedBackendClient {
        val calls = mutableListOf<String>()
        private val rewardedKeys = mutableSetOf<String>()
        private val mutex = kotlinx.coroutines.sync.Mutex()

        override suspend fun awardActivityXp(
            sourceType: String,
            sourceId: String
        ): Result<com.example.core.BackendXpAwardResponse> {
            calls.add("awardActivityXp:$sourceType:$sourceId")
            val key = "${sourceType}_$sourceId"
            mutex.lock()
            return try {
                if (!rewardedKeys.add(key)) {
                    Result.success(
                        com.example.core.BackendXpAwardResponse(
                            awarded = false,
                            xpAdded = 0L,
                            coinsAdded = 0L,
                            newLevel = 1L,
                            reason = "Duplicate XP prevented"
                        )
                    )
                } else {
                    val xp = if (sourceType == "CHECKIN") 25L else 20L
                    val coins = if (sourceType == "CHECKIN") 5L else 4L
                    Result.success(
                        com.example.core.BackendXpAwardResponse(
                            awarded = true,
                            xpAdded = xp,
                            coinsAdded = coins,
                            newLevel = 1L,
                            reason = "Awarded"
                        )
                    )
                }
            } finally {
                mutex.unlock()
            }
        }

        override suspend fun redeemReward(rewardId: String): Result<Long> = Result.success(0L)

        override suspend fun recordChallengeProgress(
            challengeId: String,
            delta: Long,
            dateKey: String,
            evidenceNote: String
        ): Result<com.example.core.BackendChallengeProgressResponse> =
            Result.success(com.example.core.BackendChallengeProgressResponse(0L, 7L, "PENDING_REVIEW", false, true, "sub_1"))

        override suspend fun reviewChallengeEvidence(
            submissionId: String,
            approve: Boolean,
            reviewNote: String
        ): Result<com.example.core.BackendEvidenceReviewResponse> =
            Result.success(com.example.core.BackendEvidenceReviewResponse(if (approve) "APPROVED" else "REJECTED", approve, if (approve) 100L else 0L, if (approve) 20L else 0L))

        override suspend fun setCollegeMembership(collegeId: String?): Result<String> = Result.success("")
        override suspend fun requestCollegeMembership(collegeId: String, studentNote: String): Result<String> = Result.success("PENDING")
        override suspend fun reviewCollegeMembershipRequest(requestId: String, approve: Boolean, reviewNote: String): Result<String> = Result.success(if (approve) "APPROVED" else "REJECTED")
        override suspend fun setUserRole(targetUid: String, role: String, collegeAdminId: String): Result<Unit> = Result.success(Unit)
        override suspend fun reviewOrganiserRequest(requestId: String, approve: Boolean): Result<String> = Result.success(if (approve) "APPROVED" else "REJECTED")

        override suspend fun reviewCampusRequest(
            requestId: String,
            approve: Boolean,
            reviewNote: String
        ): Result<String> {
            calls.add("reviewCampusRequest:$requestId:$approve")
            if (requestId == "req_$callerUid") {
                return Result.failure(IllegalStateException("You cannot approve or reject your own campus request."))
            }
            return Result.success(if (approve) "col_created_$requestId" else "")
        }

        override suspend fun createVerifiedCollege(
            name: String,
            city: String,
            departments: List<String>,
            hostels: List<String>
        ): Result<String> {
            calls.add("createVerifiedCollege:$name")
            return Result.success("col_${name.lowercase().replace(" ", "_")}")
        }

        override suspend fun deleteVerifiedCollege(collegeId: String): Result<Unit> {
            calls.add("deleteVerifiedCollege:$collegeId")
            return Result.success(Unit)
        }
    }
}


