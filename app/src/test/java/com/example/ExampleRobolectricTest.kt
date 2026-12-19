package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccessibilityPrefs
import com.example.core.BatteryOptimizationHelper
import com.example.core.ReminderEngine
import com.example.core.ReminderKind
import com.example.core.ReminderSchedule
import com.example.domain.model.HabitItem
import com.example.domain.model.ScheduleType
import com.example.engines.Engine2TrackingRepository
import com.example.ui.HabitQuestDashboardData
import com.example.widget.WidgetSnapshotStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("HabitQuest", appName)
    }

    @Test
    fun `reminder engine registers all four notification channels`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ReminderEngine.ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channelIds = nm.notificationChannels.map { it.id }.toSet()
        assertTrue(channelIds.contains(ReminderEngine.CHANNEL_HABITS))
        assertTrue(channelIds.contains(ReminderEngine.CHANNEL_TASKS))
        assertTrue(channelIds.contains(ReminderEngine.CHANNEL_FOCUS))
        assertTrue(channelIds.contains(ReminderEngine.CHANNEL_FOCUS_ONGOING))

        val focusChannel = nm.getNotificationChannel(ReminderEngine.CHANNEL_FOCUS)
        assertNotNull(focusChannel)
        assertFalse("Focus alert channel should not vibrate", focusChannel.shouldVibrate())
    }

    @Test
    fun `reminder engine schedules and cancels habit alarm cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val schedule = ReminderSchedule(
            itemId = "robo_habit_1",
            kind = ReminderKind.HABIT,
            title = "Morning Run",
            subtitle = "30 min",
            hour = 7,
            minute = 30,
            enabled = true
        )
        ReminderEngine.scheduleReminder(context, schedule)
        // Canceling twice must remain safe and idempotent
        ReminderEngine.cancelReminder(context, schedule.itemId)
        ReminderEngine.cancelReminder(context, schedule.itemId)
    }

    @Test
    fun `widget snapshot store persists dashboard, tracks pending completion, and clears on sign-out`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val today = Engine2TrackingRepository.todayDateKey()
        WidgetSnapshotStore.clearOnSignOut(context)

        val dashboard = HabitQuestDashboardData(
            userId = "u_robo",
            isAdmin = false,
            profile = null,
            privateSettings = null,
            accessibilityPrefs = AccessibilityPrefs(),
            reminderSchedules = emptyList(),
            tasks = emptyList(),
            habits = listOf(
                HabitItem(
                    id = "h_robo_1",
                    title = "Read",
                    scheduleType = ScheduleType.DAILY.name,
                    anytimeToday = true
                )
            ),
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
            todayDateKey = today
        )

        WidgetSnapshotStore.saveFromDashboard(context, dashboard)
        val loaded = WidgetSnapshotStore.loadFreshSnapshot(context)
        assertTrue(loaded.signedIn)
        assertEquals(1, loaded.items.size)
        assertEquals("h_robo_1", loaded.items.first().id)

        WidgetSnapshotStore.recordPendingCompletion(context, "h_robo_1", "HABIT", today)
        assertEquals(1, WidgetSnapshotStore.loadPendingCompletions(context, today).size)

        WidgetSnapshotStore.saveFromDashboard(context, dashboard)
        val afterPending = WidgetSnapshotStore.loadFreshSnapshot(context)
        assertTrue("Pending habit should stay hidden until cloud sync confirms", afterPending.items.isEmpty())
        assertEquals(1, afterPending.habitsDone)

        WidgetSnapshotStore.clearOnSignOut(context)
        val afterSignOut = WidgetSnapshotStore.loadFreshSnapshot(context)
        assertFalse(afterSignOut.signedIn)
        assertTrue(afterSignOut.items.isEmpty())
        assertTrue(WidgetSnapshotStore.loadPendingCompletions(context, today).isEmpty())
    }

    @Test
    fun `battery optimization helper runs safely without extra permissions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Must not throw SecurityException on Android API 36
        BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
    }
}
