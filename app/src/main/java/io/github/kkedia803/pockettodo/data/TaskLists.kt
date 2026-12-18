package io.github.kkedia803.pockettodo.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Which list a widget (or app tab) shows. Stored per widget as its ordinal. */
enum class TaskFilter(val title: String) {
    TODAY("Today"),
    UPCOMING("Upcoming"),
    SOMEDAY("Someday");

    fun next(): TaskFilter = entries[(ordinal + 1) % entries.size]
}

/** Pure filtering, sorting and labelling shared by the widget, the app and notifications. */
object TaskLists {

    /** Priority first, then earliest due time, then most carried-over, then oldest. */
    val activeOrder: Comparator<Task> = compareByDescending<Task> { it.priority }
        .thenBy(nullsLast()) { it.dueMinutes }
        .thenByDescending { it.rolloverCount }
        .thenBy { it.createdAt }

    fun openToday(all: List<Task>, today: LocalDate): List<Task> {
        val day = today.toEpochDay()
        return all.filter { it.status == TaskStatus.ACTIVE && (it.date ?: Long.MAX_VALUE) <= day }
            .sortedWith(activeOrder)
    }

    fun doneToday(all: List<Task>, today: LocalDate): List<Task> {
        val day = today.toEpochDay()
        return all.filter { it.status == TaskStatus.DONE && it.completedOn == day }.sortedBy { it.completedAt }
    }

    /** Unfinished tasks due today (or earlier, before rollover ran), then tasks completed today. */
    fun today(all: List<Task>, today: LocalDate): List<Task> = openToday(all, today) + doneToday(all, today)

    fun upcoming(all: List<Task>, today: LocalDate): List<Task> {
        val day = today.toEpochDay()
        return all.filter { it.status == TaskStatus.ACTIVE && it.date != null && it.date > day }
            .sortedWith(compareBy<Task> { it.date }.then(activeOrder))
    }

    fun someday(all: List<Task>): List<Task> =
        all.filter { it.status == TaskStatus.INACTIVE }.sortedWith(activeOrder)

    fun done(all: List<Task>): List<Task> =
        all.filter { it.status == TaskStatus.DONE }.sortedByDescending { it.completedAt }

    fun forFilter(filter: TaskFilter, all: List<Task>, today: LocalDate): List<Task> = when (filter) {
        TaskFilter.TODAY -> today(all, today)
        TaskFilter.UPCOMING -> upcoming(all, today)
        TaskFilter.SOMEDAY -> someday(all)
    }

    /** (done today, total for today). */
    fun progress(all: List<Task>, today: LocalDate): Pair<Int, Int> {
        val done = doneToday(all, today).size
        return done to done + openToday(all, today).size
    }

    // ---- time helpers ----

    /** Minutes until the task is due, if it is due within the next [windowMinutes] (and not overdue). */
    fun minutesUntilDue(task: Task, nowMillis: Long, windowMinutes: Int = 60): Int? {
        if (task.status != TaskStatus.ACTIVE) return null
        val due = task.dueAtMillis() ?: return null
        val mins = ((due - nowMillis) / 60_000L).toInt()
        return mins.takeIf { due >= nowMillis && it <= windowMinutes }
    }

    fun isOverdue(task: Task, nowMillis: Long): Boolean {
        if (task.status != TaskStatus.ACTIVE) return false
        val due = task.dueAtMillis() ?: return false
        return due < nowMillis
    }

    // ---- labels ----

    private val shortDate = DateTimeFormatter.ofPattern("EEE, d MMM")
    private val weekday = DateTimeFormatter.ofPattern("EEEE")
    private val time12 = DateTimeFormatter.ofPattern("h:mm a")
    private val time24 = DateTimeFormatter.ofPattern("HH:mm")

    fun timeLabel(minutes: Int, use24h: Boolean = false): String =
        LocalTime.of(minutes / 60, minutes % 60).format(if (use24h) time24 else time12)

    fun dateLabel(date: LocalDate, today: LocalDate): String =
        when (val diff = ChronoUnit.DAYS.between(today, date)) {
            0L -> "Today"
            1L -> "Tomorrow"
            -1L -> "Yesterday"
            else -> if (diff in 2..6) date.format(weekday) else date.format(shortDate)
        }

    /** Upper-case section header for the Upcoming list, e.g. "TOMORROW · MON". */
    fun sectionLabel(date: LocalDate, today: LocalDate): String {
        val diff = ChronoUnit.DAYS.between(today, date)
        val day = date.format(DateTimeFormatter.ofPattern("EEE"))
        return when {
            diff == 1L -> "Tomorrow · $day"
            diff in 2..6 -> date.format(weekday) + " · " + date.format(DateTimeFormatter.ofPattern("d MMM"))
            else -> date.format(shortDate)
        }.uppercase()
    }

    fun headerDate(today: LocalDate): String = today.format(shortDate)
    fun weekdayName(today: LocalDate): String = today.format(weekday)

    fun inLabel(minutes: Int): String = when {
        minutes <= 0 -> "now"
        minutes < 60 -> "in $minutes min"
        else -> "in ${minutes / 60} h"
    }

    /** "Due soon" chip text, e.g. "11:00 AM · in 35 min", or null if not due within the hour. */
    fun dueSoonLabel(task: Task, nowMillis: Long, use24h: Boolean = false): String? {
        val mins = minutesUntilDue(task, nowMillis) ?: return null
        return timeLabel(task.dueMinutes!!, use24h) + " · " + inLabel(mins)
    }

    /**
     * Highlighted line for an open task with a due time: "11:00 AM · in 35 min" (due within the hour)
     * or "Overdue · 9:00 AM". Second = true when overdue. Null when nothing is worth highlighting.
     */
    fun dueLine(task: Task, nowMillis: Long, use24h: Boolean = false): Pair<String, Boolean>? {
        val minutes = task.dueMinutes ?: return null
        if (task.status != TaskStatus.ACTIVE) return null
        if (isOverdue(task, nowMillis)) return "Overdue · " + timeLabel(minutes, use24h) to true
        return dueSoonLabel(task, nowMillis, use24h)?.let { it to false }
    }

    /**
     * Secondary line for a task row, e.g. "6:00 PM · Tomorrow · Carried over 2 days · Weekly".
     * The due-soon chip is shown separately, so [skipTime] drops the time from this line.
     */
    fun meta(task: Task, today: LocalDate, skipTime: Boolean = false, use24h: Boolean = false): String {
        val parts = mutableListOf<String>()
        val date = task.localDate
        if (!skipTime && task.dueMinutes != null && task.status != TaskStatus.INACTIVE) parts += timeLabel(task.dueMinutes, use24h)
        if (task.status == TaskStatus.ACTIVE && date != null && date != today) parts += dateLabel(date, today)
        if (task.status != TaskStatus.DONE && task.rolloverCount > 0) {
            parts += "Carried over ${task.rolloverCount} day" + if (task.rolloverCount == 1) "" else "s"
        }
        if (task.deferCount > 0) parts += "Deferred ${task.deferCount}×"
        if (task.recurrence != Recurrence.NONE) parts += task.recurrence.label
        return parts.joinToString(" · ")
    }
}
