package com.todowidget.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Which list a widget (or app tab) shows. Stored per widget as its ordinal. */
enum class TaskFilter(val title: String) {
    TODAY("Today"),
    UPCOMING("Upcoming"),
    SOMEDAY("Someday");

    fun next(): TaskFilter = entries[(ordinal + 1) % entries.size]
}

/** Pure filtering, sorting and labelling shared by the widget and the app. */
object TaskLists {

    private val activeOrder = compareByDescending<Task> { it.priority }
        .thenByDescending { it.rolloverCount }
        .thenBy { it.createdAt }

    /** Unfinished tasks due today (or earlier, before rollover ran), then tasks completed today. */
    fun today(all: List<Task>, today: LocalDate): List<Task> {
        val day = today.toEpochDay()
        val open = all.filter { it.status == TaskStatus.ACTIVE && (it.date ?: Long.MAX_VALUE) <= day }
            .sortedWith(activeOrder)
        val doneToday = all.filter { it.status == TaskStatus.DONE && it.completedOn == day }
            .sortedBy { it.completedAt }
        return open + doneToday
    }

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
        val list = today(all, today)
        return list.count { it.isDone } to list.size
    }

    // ---- labels ----

    private val shortDate = DateTimeFormatter.ofPattern("EEE, d MMM")
    private val weekday = DateTimeFormatter.ofPattern("EEEE")

    fun dateLabel(date: LocalDate, today: LocalDate): String =
        when (val diff = ChronoUnit.DAYS.between(today, date)) {
            0L -> "Today"
            1L -> "Tomorrow"
            -1L -> "Yesterday"
            else -> if (diff in 2..6) date.format(weekday) else date.format(shortDate)
        }

    fun headerDate(today: LocalDate): String = today.format(shortDate)

    /**
     * Secondary line for a task row, e.g. "Tomorrow · ↻ 2d late · deferred 3× · Daily".
     * Returns an empty string when there is nothing worth showing.
     */
    fun meta(task: Task, today: LocalDate): String {
        val parts = mutableListOf<String>()
        val date = task.localDate
        if (task.status == TaskStatus.ACTIVE && date != null && date != today) parts += dateLabel(date, today)
        if (task.status != TaskStatus.DONE && task.rolloverCount > 0) parts += "↻ ${task.rolloverCount}d late"
        if (task.deferCount > 0) parts += "deferred ${task.deferCount}×"
        if (task.recurrence != Recurrence.NONE) parts += "⟳ ${task.recurrence.label}"
        return parts.joinToString(" · ")
    }
}
