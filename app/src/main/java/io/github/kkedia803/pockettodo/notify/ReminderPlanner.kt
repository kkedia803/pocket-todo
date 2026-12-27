package io.github.kkedia803.pockettodo.notify

import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class EventKind { REMINDER, DUE, SNOOZE, MORNING, EVENING }

data class ReminderEvent(val atMillis: Long, val kind: EventKind, val taskId: Long? = null)

/** User-tunable notification settings (persisted by [NotifySettings]). */
data class NotifyPrefs(
    val remindersEnabled: Boolean = true,
    val morningEnabled: Boolean = true,
    val morningMinutes: Int = 8 * 60,
    val eveningEnabled: Boolean = true,
    val eveningMinutes: Int = 20 * 60,
    val defaultReminderMinutes: Int? = 30,
)

/**
 * Pure planning: which notifications belong to which moment. No Android types, unit-tested.
 *
 *  - REMINDER: [Task.reminderMinutes] before the due time ("Due soon")
 *  - DUE:      at the due time; if still open, it reads as "still not done"
 *  - SNOOZE:   when a snooze from a notification ends
 *  - MORNING:  daily plan, if there is anything today
 *  - EVENING:  check-in, if anything is still open
 */
object ReminderPlanner {

    /** Notifications older than this when finally delivered (e.g. after a reboot) are dropped. */
    const val STALE_MILLIS = 6 * 60 * 60_000L

    fun taskEvents(task: Task, prefs: NotifyPrefs, zone: ZoneId): List<ReminderEvent> {
        if (!prefs.remindersEnabled || task.status != TaskStatus.ACTIVE) return emptyList()
        val out = mutableListOf<ReminderEvent>()
        task.dueAtMillis(zone)?.let { due ->
            out += ReminderEvent(due, EventKind.DUE, task.id)
            val before = task.reminderMinutes
            if (before != null && before > 0) out += ReminderEvent(due - before * 60_000L, EventKind.REMINDER, task.id)
        }
        task.snoozeUntil?.let { out += ReminderEvent(it, EventKind.SNOOZE, task.id) }
        return out
    }

    private fun dailyEvents(prefs: NotifyPrefs, fromDay: LocalDate, toDay: LocalDate, zone: ZoneId): List<ReminderEvent> {
        val out = mutableListOf<ReminderEvent>()
        var d = fromDay
        while (!d.isAfter(toDay)) {
            if (prefs.morningEnabled) out += ReminderEvent(at(d, prefs.morningMinutes, zone), EventKind.MORNING)
            if (prefs.eveningEnabled) out += ReminderEvent(at(d, prefs.eveningMinutes, zone), EventKind.EVENING)
            d = d.plusDays(1)
        }
        return out
    }

    private fun at(day: LocalDate, minutes: Int, zone: ZoneId): Long =
        day.atStartOfDay(zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()

    private fun day(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** The earliest event strictly after [afterMillis], or null if nothing is planned. */
    fun next(tasks: List<Task>, prefs: NotifyPrefs, afterMillis: Long, zone: ZoneId = ZoneId.systemDefault()): ReminderEvent? {
        val today = day(afterMillis, zone)
        return (tasks.flatMap { taskEvents(it, prefs, zone) } + dailyEvents(prefs, today, today.plusDays(1), zone))
            .filter { it.atMillis > afterMillis }
            .minByOrNull { it.atMillis }
    }

    /**
     * Events to show now: those in (fromMillis, toMillis], minus stale ones. When a task has both a
     * REMINDER and a DUE (or SNOOZE) in the window, only the latest one is kept, so a late alarm never
     * shows "due in 30 min" for something that is already due. Same for duplicate daily events.
     */
    fun dueBetween(
        tasks: List<Task>,
        prefs: NotifyPrefs,
        fromMillis: Long,
        toMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ReminderEvent> {
        val minAt = maxOf(fromMillis, toMillis - STALE_MILLIS)
        val all = tasks.flatMap { taskEvents(it, prefs, zone) } +
            dailyEvents(prefs, day(minAt, zone), day(toMillis, zone), zone)
        return all.filter { it.atMillis > minAt && it.atMillis <= toMillis }
            .groupBy { it.taskId ?: -(it.kind.ordinal + 1L) }
            .map { (_, evs) -> evs.maxBy { it.atMillis } }
            .sortedBy { it.atMillis }
    }

    /**
     * What a pending alarm should have shown but didn't, found when a data change is about to re-plan.
     * [armedAt] is when that alarm was meant to fire. Nothing is missed while it is still ahead.
     * Events for a time before the task existed, and tasks snoozed to later, are left out.
     */
    fun missed(
        tasks: List<Task>,
        prefs: NotifyPrefs,
        lastCheck: Long?,
        armedAt: Long?,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ReminderEvent> {
        if (lastCheck == null || armedAt == null || armedAt > now) return emptyList()
        val byId = tasks.associateBy { it.id }
        return dueBetween(tasks, prefs, catchUpStart(lastCheck, now), now, zone).filter { event ->
            val task = byId[event.taskId] ?: return@filter event.taskId == null
            event.atMillis >= task.createdAt && (task.snoozeUntil ?: 0) <= now
        }
    }

    internal const val EARLY_ALARM_TOLERANCE_MILLIS = 30_000L

    /** After a clock rollback, start from the new time. Normal early deliveries may overlap. */
    internal fun catchUpStart(lastCheck: Long?, now: Long): Long =
        lastCheck?.takeIf { it <= now + EARLY_ALARM_TOLERANCE_MILLIS } ?: now
}
