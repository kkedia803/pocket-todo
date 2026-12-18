package io.github.kkedia803.pockettodo.notify

import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class ReminderPlannerTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 22)
    private fun at(h: Int, m: Int = 0, day: LocalDate = today) = day.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private val noDaily = NotifyPrefs(morningEnabled = false, eveningEnabled = false)

    private val report = Task(id = 7, title = "Report", date = today.toEpochDay(), dueMinutes = 11 * 60, reminderMinutes = 30)

    @Test fun nextIsReminderThenDue() {
        assertEquals(ReminderEvent(at(10, 30), EventKind.REMINDER, 7), ReminderPlanner.next(listOf(report), noDaily, at(9), zone))
        assertEquals(ReminderEvent(at(11), EventKind.DUE, 7), ReminderPlanner.next(listOf(report), noDaily, at(10, 30), zone))
        assertNull(ReminderPlanner.next(listOf(report), noDaily, at(11), zone))
    }

    @Test fun doneOrDisabledTasksDoNotNotify() {
        assertNull(ReminderPlanner.next(listOf(report.copy(status = TaskStatus.DONE)), noDaily, at(9), zone))
        assertNull(ReminderPlanner.next(listOf(report), noDaily.copy(remindersEnabled = false), at(9), zone))
    }

    @Test fun lateAlarmShowsOnlyTheLatestEventPerTask() {
        // Alarm delivered at 11:05: both the 10:30 reminder and the 11:00 due are in the window; only "due" is shown.
        val events = ReminderPlanner.dueBetween(listOf(report), noDaily, at(10), at(11, 5), zone)
        assertEquals(listOf(ReminderEvent(at(11), EventKind.DUE, 7)), events)
    }

    @Test fun staleEventsAreDropped() {
        val events = ReminderPlanner.dueBetween(listOf(report), noDaily, at(0), at(20), zone)
        assertEquals(emptyList<ReminderEvent>(), events)
    }

    @Test fun dailyDigests() {
        val prefs = NotifyPrefs(remindersEnabled = false)
        assertEquals(ReminderEvent(at(8), EventKind.MORNING), ReminderPlanner.next(emptyList(), prefs, at(7), zone))
        assertEquals(ReminderEvent(at(20), EventKind.EVENING), ReminderPlanner.next(emptyList(), prefs, at(9), zone))
        assertEquals(ReminderEvent(at(8, day = today.plusDays(1)), EventKind.MORNING), ReminderPlanner.next(emptyList(), prefs, at(21), zone))
    }

    @Test fun snoozeFires() {
        val t = report.copy(snoozeUntil = at(11, 15))
        assertEquals(ReminderEvent(at(11, 15), EventKind.SNOOZE, 7), ReminderPlanner.next(listOf(t), noDaily, at(11), zone))
    }

    /** The user (or the network) sets the clock back: an inverted window must be empty, not an error. */
    @Test fun clockSetBackGivesNoEventsAndNoCrash() {
        val prefs = NotifyPrefs()
        assertEquals(emptyList<ReminderEvent>(), ReminderPlanner.dueBetween(listOf(report), prefs, at(12), at(9), zone))
        // Once the window is sane again, the reminder fires normally and only once.
        val events = ReminderPlanner.dueBetween(listOf(report), noDaily, at(9), at(10, 45), zone)
        assertEquals(listOf(ReminderEvent(at(10, 30), EventKind.REMINDER, 7)), events)
    }

    /** A phone off for days: only recent reminders (under 6 hours old) are shown, not a pile of old ones. */
    @Test fun longGapOnlyShowsRecentEvents() {
        val old = report.copy(id = 8, date = today.minusDays(3).toEpochDay())
        val events = ReminderPlanner.dueBetween(listOf(old, report), noDaily, at(0, day = today.minusDays(4)), at(11, 5), zone)
        assertEquals(listOf(7L), events.map { it.taskId })
    }
}
