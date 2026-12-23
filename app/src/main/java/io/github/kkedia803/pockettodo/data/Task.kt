package io.github.kkedia803.pockettodo.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

enum class TaskStatus { ACTIVE, DONE, INACTIVE }

enum class Recurrence(val label: String) {
    NONE("No repeat"),
    DAILY("Daily"),
    WEEKDAYS("Weekdays"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly");

    /**
     * The next occurrence strictly after [from].
     * [anchorDay] is the day of month a MONTHLY task is meant to fall on, so a task set for the 31st goes
     * 31 Jan, 28 Feb, 31 Mar, 30 Apr (instead of drifting to the 28th for good). Null means "use [from]'s day".
     */
    fun next(from: LocalDate, anchorDay: Int? = null): LocalDate = when (this) {
        NONE -> from
        DAILY -> from.plusDays(1)
        WEEKDAYS -> {
            var d = from.plusDays(1)
            while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.plusDays(1)
            d
        }
        WEEKLY -> from.plusWeeks(1)
        MONTHLY -> {
            val day = anchorDay ?: from.dayOfMonth
            fun inMonth(m: YearMonth) = m.atDay(minOf(day, m.lengthOfMonth()))
            val thisMonth = inMonth(YearMonth.from(from))
            if (thisMonth.isAfter(from)) thisMonth else inMonth(YearMonth.from(from).plusMonths(1))
        }
    }
}

object Priority {
    const val NONE = 0
    const val LOW = 1
    const val MEDIUM = 2
    const val HIGH = 3
    val labels = listOf("None", "Low", "Medium", "High")
}

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    /** 0 = none … 3 = high, see [Priority]. */
    val priority: Int = Priority.NONE,
    val status: TaskStatus = TaskStatus.ACTIVE,
    /** Scheduled day as [LocalDate.toEpochDay]; null for INACTIVE (Someday) tasks. */
    val date: Long? = null,
    val recurrence: Recurrence = Recurrence.NONE,
    /** How many days this task has been carried over automatically since it was last scheduled. */
    val rolloverCount: Int = 0,
    /** How many times the user explicitly deferred this task. */
    val deferCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    /** Day the task was completed, as epoch day. */
    val completedOn: Long? = null,
    /** For a completed recurring task: id of the next occurrence it spawned (removed on un-complete). */
    val spawnedId: Long? = null,
    /** Optional due time as minutes after midnight (e.g. 18:30 = 1110). Only meaningful with [date]. */
    val dueMinutes: Int? = null,
    /** Remind this many minutes before [dueMinutes]; null = no early reminder (still nudged when due). */
    val reminderMinutes: Int? = null,
    /** Epoch millis of a snoozed reminder, if any. */
    val snoozeUntil: Long? = null,
    /** For MONTHLY repeats: the day of month the task belongs on (e.g. 31). */
    val anchorDay: Int? = null,
) {
    val isDone get() = status == TaskStatus.DONE
    val localDate: LocalDate? get() = date?.let(LocalDate::ofEpochDay)
    // Older rows may have no anchor yet. Undo the automatic carry-over to find their scheduled day.
    val monthlyAnchor: Int?
        get() = if (recurrence == Recurrence.MONTHLY) {
            anchorDay ?: localDate?.minusDays(rolloverCount.toLong())?.dayOfMonth
        } else null
    val dueTime: LocalTime? get() = dueMinutes?.let { LocalTime.of(it / 60, it % 60) }

    /** Due moment as epoch millis, or null without a date and time. */
    fun dueAtMillis(zone: ZoneId = ZoneId.systemDefault()): Long? {
        val d = localDate ?: return null
        val t = dueTime ?: return null
        return d.atTime(t).atZone(zone).toInstant().toEpochMilli()
    }
}

object Reminders {
    /** Choices offered in the UI: null = none, 0 = at due time. */
    val options: List<Int?> = listOf(null, 0, 10, 30, 60, 120)

    fun label(minutes: Int?): String = when (minutes) {
        null -> "No reminder"
        0 -> "At due time"
        in 1..59 -> "$minutes min before"
        60 -> "1 hour before"
        else -> if (minutes % 60 == 0) "${minutes / 60} hours before" else "$minutes min before"
    }
}
