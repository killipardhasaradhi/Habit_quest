package com.example

import com.example.domain.model.CheckInStatus
import com.example.domain.model.HabitCheckIn
import com.example.domain.model.HabitItem
import com.example.domain.model.PlatformCatalogs
import com.example.domain.model.ScheduleType
import com.example.engines.Engine2TrackingRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
