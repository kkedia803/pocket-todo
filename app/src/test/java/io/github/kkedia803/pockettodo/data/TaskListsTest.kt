package io.github.kkedia803.pockettodo.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TaskListsTest {
    private val today = LocalDate.of(2026, 11, 22) // Sunday
    private val d = today.toEpochDay()

    @Test fun weekdaysSkipWeekend() {
        val friday = LocalDate.of(2026, 11, 20)
        assertEquals(LocalDate.of(2026, 11, 23), Recurrence.WEEKDAYS.next(friday))
        assertEquals(LocalDate.of(2026, 11, 23), Recurrence.WEEKDAYS.next(today))
    }

    @Test fun monthlyClampsToMonthEnd() {
        assertEquals(LocalDate.of(2027, 2, 28), Recurrence.MONTHLY.next(LocalDate.of(2027, 1, 31)))
    }

    @Test fun todayShowsOpenByPriorityThenDoneToday() {
        val tasks = listOf(
            Task(id = 1, title = "low", priority = Priority.LOW, date = d, createdAt = 1),
            Task(id = 2, title = "high", priority = Priority.HIGH, date = d, createdAt = 2),
            Task(id = 3, title = "done today", status = TaskStatus.DONE, date = d, completedOn = d, completedAt = 5),
            Task(id = 4, title = "done yesterday", status = TaskStatus.DONE, date = d - 1, completedOn = d - 1),
            Task(id = 5, title = "tomorrow", date = d + 1),
            Task(id = 6, title = "someday", status = TaskStatus.INACTIVE),
            Task(id = 7, title = "carried", date = d, rolloverCount = 3, createdAt = 3),
        )
        assertEquals(listOf(2L, 1L, 7L, 3L), TaskLists.today(tasks, today).map { it.id })
        assertEquals(listOf(5L), TaskLists.upcoming(tasks, today).map { it.id })
        assertEquals(listOf(6L), TaskLists.someday(tasks).map { it.id })
        assertEquals(1 to 4, TaskLists.progress(tasks, today))
    }

    @Test fun metaDescribesTask() {
        val t = Task(title = "x", date = d + 1, rolloverCount = 0, deferCount = 2, recurrence = Recurrence.DAILY)
        assertEquals("Tomorrow · Deferred 2× · Daily", TaskLists.meta(t, today))
        val late = Task(title = "y", date = d, rolloverCount = 2, dueMinutes = 18 * 60)
        assertEquals("${TaskLists.timeLabel(18 * 60)} · Carried over 2 days", TaskLists.meta(late, today))
        assertEquals("Carried over 2 days", TaskLists.meta(late, today, skipTime = true))
    }

    @Test fun dueTimeSortsWithinSamePriority() {
        val tasks = listOf(
            Task(id = 1, title = "untimed", date = d, createdAt = 1),
            Task(id = 2, title = "evening", date = d, dueMinutes = 18 * 60, createdAt = 2),
            Task(id = 3, title = "morning", date = d, dueMinutes = 9 * 60, createdAt = 3),
        )
        assertEquals(listOf(3L, 2L, 1L), TaskLists.today(tasks, today).map { it.id })
    }

    @Test fun filterCycles() {
        assertEquals(TaskFilter.UPCOMING, TaskFilter.TODAY.next())
        assertEquals(TaskFilter.TODAY, TaskFilter.SOMEDAY.next())
    }
}
