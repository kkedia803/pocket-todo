package io.github.kkedia803.pockettodo.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class TaskStatus { ACTIVE, DONE, INACTIVE }

enum class RepeatUnit(val plural: String) { DAY("days"), WEEK("weeks"), MONTH("months") }

/**
 * How a task repeats: every N days, weeks or months, or on chosen days of the week.
 * Stored as the short text [code], so the five original choices read as they always did.
 */
class Recurrence private constructor(
    val code: String,
    /** Set for "every N …" repeats. */
    val unit: RepeatUnit? = null,
    val every: Int = 1,
    /** Set for repeats on chosen days of the week. */
    val days: Set<DayOfWeek> = emptySet(),
) : java.io.Serializable {

    val isMonthly get() = unit == RepeatUnit.MONTH

    val label: String
        get() = when {
            this == NONE -> "No repeat"
            this == WEEKDAYS -> "Weekdays"
            unit == null -> "Every " + days.sorted().joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
            every > 1 -> "Every $every ${unit.plural}"
            else -> when (unit) { RepeatUnit.DAY -> "Daily"; RepeatUnit.WEEK -> "Weekly"; RepeatUnit.MONTH -> "Monthly" }
        }

    /**
     * The next occurrence strictly after [from].
     * [anchorDay] is the day of month a monthly task is meant to fall on, so a task set for the 31st goes
     * 31 Jan, 28 Feb, 31 Mar, 30 Apr (instead of drifting to the 28th for good). Null means "use [from]'s day".
     */
    fun next(from: LocalDate, anchorDay: Int? = null): LocalDate = when (unit) {
        null -> if (days.isEmpty()) from else generateSequence(from.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek in days }
        RepeatUnit.DAY -> from.plusDays(every.toLong())
        RepeatUnit.WEEK -> from.plusWeeks(every.toLong())
        RepeatUnit.MONTH -> {
            val day = anchorDay ?: from.dayOfMonth
            fun inMonth(m: YearMonth) = m.atDay(minOf(day, m.lengthOfMonth()))
            val thisMonth = inMonth(YearMonth.from(from))
            if (every == 1 && thisMonth.isAfter(from)) thisMonth else inMonth(YearMonth.from(from).plusMonths(every.toLong()))
        }
    }

    override fun equals(other: Any?) = other is Recurrence && other.code == code
    override fun hashCode() = code.hashCode()
    override fun toString() = code

    companion object {
        const val MAX_EVERY = 99
        private val workWeek = DayOfWeek.entries.take(5).toSet()

        val NONE = Recurrence("NONE")
        val DAILY = Recurrence("DAILY", RepeatUnit.DAY)
        val WEEKDAYS = Recurrence("WEEKDAYS", days = workWeek)
        val WEEKLY = Recurrence("WEEKLY", RepeatUnit.WEEK)
        val MONTHLY = Recurrence("MONTHLY", RepeatUnit.MONTH)

        /** The one-tap choices; anything else is made with [every] or [on]. */
        val presets get() = listOf(NONE, DAILY, WEEKDAYS, WEEKLY, MONTHLY)

        fun every(count: Int, unit: RepeatUnit): Recurrence {
            val n = count.coerceIn(1, MAX_EVERY)
            if (n > 1) return Recurrence("${unit.name}:$n", unit, n)
            return when (unit) { RepeatUnit.DAY -> DAILY; RepeatUnit.WEEK -> WEEKLY; RepeatUnit.MONTH -> MONTHLY }
        }

        fun on(days: Collection<DayOfWeek>): Recurrence {
            val set = java.util.TreeSet(days)
            return when {
                set.isEmpty() -> NONE
                set.size == 7 -> DAILY
                set == workWeek -> WEEKDAYS
                else -> Recurrence("ON:" + set.joinToString(",") { it.value.toString() }, days = set)
            }
        }

        /** Reads a [code]. Anything unrecognised means no repeat. */
        fun parse(code: String): Recurrence {
            presets.firstOrNull { it.code == code }?.let { return it }
            val value = code.substringAfter(':', "")
            return when (val kind = code.substringBefore(':')) {
                "ON" -> on(value.split(',').mapNotNull { it.toIntOrNull()?.takeIf { d -> d in 1..7 } }.map(DayOfWeek::of))
                else -> {
                    val unit = RepeatUnit.entries.firstOrNull { it.name == kind }
                    val n = value.toIntOrNull()
                    if (unit != null && n != null && n > 0) every(n, unit) else NONE
                }
            }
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
    /** For monthly repeats: the day of month the task belongs on (e.g. 31). */
    val anchorDay: Int? = null,
) {
    val isDone get() = status == TaskStatus.DONE
    val localDate: LocalDate? get() = date?.let(LocalDate::ofEpochDay)
    // Older rows may have no anchor yet. Undo the automatic carry-over to find their scheduled day.
    val monthlyAnchor: Int?
        get() = if (recurrence.isMonthly) {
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
