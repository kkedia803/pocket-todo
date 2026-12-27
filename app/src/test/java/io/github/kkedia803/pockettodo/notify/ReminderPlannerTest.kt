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

    @Test fun rollingBackTheClockKeepsTheNextReminderInTheCatchUpWindow() {
        val now = at(11) - 10_000
        val from = ReminderPlanner.catchUpStart(at(13), now)
        val through = now + ReminderPlanner.EARLY_ALARM_TOLERANCE_MILLIS
        assertEquals(listOf(ReminderEvent(at(11), EventKind.DUE, 7)), ReminderPlanner.dueBetween(listOf(report), noDaily, from, through, zone))
        assertEquals(through, ReminderPlanner.catchUpStart(through, now))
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

    private val existing = report.copy(createdAt = 0)

    @Test fun anOverdueAlarmStillOwesItsReminder() {
        val owed = ReminderPlanner.missed(listOf(existing), noDaily, at(9), armedAt = at(10, 30), now = at(11, 5), zone = zone)
        assertEquals(listOf(ReminderEvent(at(11), EventKind.DUE, 7)), owed)
    }

    @Test fun nothingIsOwedWhileTheAlarmIsStillAhead() {
        assertEquals(emptyList<ReminderEvent>(), ReminderPlanner.missed(listOf(existing), noDaily, at(9), at(10, 30), at(10), zone))
        assertEquals(emptyList<ReminderEvent>(), ReminderPlanner.missed(listOf(existing), noDaily, at(9), null, at(12), zone))
    }

    @Test fun newSnoozedAndFinishedTasksAreNotAnnounced() {
        fun owed(task: Task) = ReminderPlanner.missed(listOf(task), noDaily, at(9), at(10, 30), at(11, 5), zone)
        assertEquals(emptyList<ReminderEvent>(), owed(report.copy(createdAt = at(11, 4))))
        assertEquals(emptyList<ReminderEvent>(), owed(existing.copy(snoozeUntil = at(12))))
        assertEquals(emptyList<ReminderEvent>(), owed(existing.copy(status = TaskStatus.DONE)))
    }
}
