package com.todowidget.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.LocalDate

enum class TaskStatus { ACTIVE, DONE, INACTIVE }

enum class Recurrence(val label: String) {
    NONE("No repeat"),
    DAILY("Daily"),
    WEEKDAYS("Weekdays"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly");

    /** The next occurrence strictly after [from]. */
    fun next(from: LocalDate): LocalDate = when (this) {
        NONE -> from
        DAILY -> from.plusDays(1)
        WEEKDAYS -> {
            var d = from.plusDays(1)
            while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.plusDays(1)
            d
        }
        WEEKLY -> from.plusWeeks(1)
        MONTHLY -> from.plusMonths(1)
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
) {
    val isDone get() = status == TaskStatus.DONE
    val localDate: LocalDate? get() = date?.let(LocalDate::ofEpochDay)
}
