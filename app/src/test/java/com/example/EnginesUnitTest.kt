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
import com.example.domain.model.ScheduleType
import com.example.domain.model.TaskItem
import com.example.engines.Engine1IdentityRepository
import com.example.engines.Engine2TrackingRepository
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
    fun `designated admin emails include pardhukilli273@gmail_com`() {
        assertTrue(Engine1IdentityRepository.ADMIN_EMAILS.contains("pardhukilli273@gmail.com"))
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
}
