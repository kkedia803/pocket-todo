package io.github.kkedia803.pockettodo.data

import android.content.Context
import androidx.room.withTransaction
import io.github.kkedia803.pockettodo.media.MediaRepository
import io.github.kkedia803.pockettodo.notify.ReminderScheduler
import io.github.kkedia803.pockettodo.widget.WidgetUpdater
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Single place for every business rule. Each write refreshes all placed widgets, takes down
 * outdated reminder notifications and re-plans the next reminder alarm.
 */
class TaskRepository private constructor(private val context: Context) {

    private val db = TodoDatabase.get(context)
    private val dao = db.taskDao()
    private val media get() = MediaRepository.get(context)

    fun observeAll(): Flow<List<Task>> = dao.observeAll()

    suspend fun getAll(): List<Task> = dao.getAll()

    suspend fun get(id: Long): Task? = dao.getById(id)

    // ---------------------------------------------------------------- day change

    /** Moves unfinished past tasks to today. Safe to call as often as you like. */
    suspend fun rollover(today: LocalDate = LocalDate.now()): Int {
        val day = today.toEpochDay()
        val moved = dao.rollover(day)
        // Completed tasks are kept for History unless the user chose a limit (Settings).
        AppSettings.keepCompletedDays(context)?.let { keep ->
            val cutoff = day - keep
            dao.completedIdsBefore(cutoff).forEach { media.deleteFor(OwnerType.TASK, it) }
            dao.purgeCompletedBefore(cutoff)
        }
        return moved
    }

    @Volatile private var lastRolloverDay = -1L

    /** Cheap: runs the rollover query at most once per day per process. */
    suspend fun rolloverIfNeeded() {
        val day = LocalDate.now().toEpochDay()
        if (day != lastRolloverDay) {
            rollover()
            lastRolloverDay = day
        }
    }

    /** Rollover + redraw + re-plan alarms; used by the midnight alarm, boot and time changes. */
    suspend fun rolloverAndRefresh() {
        rollover()
        onChanged()
    }

    // ---------------------------------------------------------------- mutations

    /**
     * Every read-then-write runs as one transaction, so two taps arriving together (widget and
     * notification, say) can't both see the old row.
     */
    private suspend fun <T> atomically(block: suspend () -> T): T = db.withTransaction { block() }

    /** Changes one task and redraws. Does nothing if it no longer exists or [change] returns false. */
    private suspend fun mutate(id: Long, change: suspend (Task) -> Boolean) {
        val changed = atomically { dao.getById(id)?.let { change(it) } ?: false }
        if (changed) onChanged()
    }

    suspend fun add(
        title: String,
        date: LocalDate?,
        priority: Int = Priority.NONE,
        recurrence: Recurrence = Recurrence.NONE,
        notes: String = "",
        dueMinutes: Int? = null,
        reminderMinutes: Int? = null,
    ): Long {
        val id = dao.insert(
            Task(
                title = title.trim(),
                notes = notes.trim(),
                priority = priority,
                status = if (date == null) TaskStatus.INACTIVE else TaskStatus.ACTIVE,
                date = date?.toEpochDay(),
                recurrence = if (date == null) Recurrence.NONE else recurrence,
                anchorDay = date?.dayOfMonth?.takeIf { recurrence.isMonthly },
                dueMinutes = if (date == null) null else dueMinutes,
                reminderMinutes = if (date == null || dueMinutes == null) null else reminderMinutes,
            )
        )
        onChanged()
        return id
    }

    /** Edits everything except date and status, which change through the dedicated actions. */
    suspend fun updateDetails(
        id: Long,
        title: String,
        notes: String,
        priority: Int,
        recurrence: Recurrence,
        dueMinutes: Int?,
        reminderMinutes: Int?,
    ) = mutate(id) { t ->
        val timeChanged = dueMinutes != t.dueMinutes || reminderMinutes != t.reminderMinutes
        dao.update(
            t.copy(
                title = title.trim(),
                notes = notes.trim(),
                priority = priority,
                recurrence = recurrence,
                anchorDay = when {
                    !recurrence.isMonthly -> null
                    t.recurrence.isMonthly -> t.monthlyAnchor
                    else -> t.localDate?.dayOfMonth
                },
                dueMinutes = dueMinutes,
                reminderMinutes = if (dueMinutes == null) null else reminderMinutes,
                snoozeUntil = if (timeChanged) null else t.snoozeUntil,
            )
        )
        true
    }

    suspend fun toggleDone(id: Long) = mutate(id) { t ->
        if (t.isDone) reopen(t) else complete(t)
        true
    }

    /** Sets the state the user asked for; repeating it changes nothing. */
    suspend fun setDone(id: Long, done: Boolean) = mutate(id) { t ->
        if (t.isDone == done) return@mutate false
        if (done) complete(t) else reopen(t)
        true
    }

    /** Completes (never un-completes); used by the notification "Mark done" action. */
    suspend fun markDone(id: Long) = setDone(id, true)

    /** For a task that was finished yesterday but not ticked off then. */
    suspend fun markDoneYesterday(id: Long) = mutate(id) { t ->
        if (t.isDone) return@mutate false
        complete(t, LocalDate.now().minusDays(1))
        true
    }

    private suspend fun complete(t: Task, on: LocalDate = LocalDate.now()) {
        val today = LocalDate.now()
        var spawned: Long? = null
        if (t.recurrence != Recurrence.NONE) {
            // The next one counts from the day it was done. Today's own occurrence (not one carried over)
            // ticked as "yesterday" was done early, so it counts from today, like finishing it now.
            val early = t.localDate == today && t.rolloverCount == 0
            val base = if (on == today || early) maxOf(t.localDate ?: today, today) else on
            val anchor = t.monthlyAnchor
            spawned = dao.insert(
                t.copy(
                    id = 0,
                    status = TaskStatus.ACTIVE,
                    date = t.recurrence.next(base, anchor).toEpochDay(),
                    anchorDay = anchor,
                    rolloverCount = 0,
                    deferCount = 0,
                    createdAt = System.currentTimeMillis(),
                    completedAt = null,
                    completedOn = null,
                    spawnedId = null,
                    snoozeUntil = null,
                )
            )
            // Attachments belong to the task, not to one occurrence: they move to the next one.
            media.reassign(OwnerType.TASK, t.id, spawned)
        }
        dao.update(
            t.copy(
                status = TaskStatus.DONE,
                completedAt = System.currentTimeMillis() - ChronoUnit.DAYS.between(on, today) * 86_400_000L,
                completedOn = on.toEpochDay(),
                anchorDay = t.monthlyAnchor,
                spawnedId = spawned,
                snoozeUntil = null,
            )
        )
    }

    private suspend fun reopen(t: Task) {
        // Undo the next occurrence a recurring task created, if it is still untouched.
        t.spawnedId?.let { sid ->
            val next = dao.getById(sid)
            if (next != null && next.status == TaskStatus.ACTIVE) {
                media.reassign(OwnerType.TASK, sid, t.id) // bring the attachments back first
                dao.deleteById(sid)
            }
        }
        val today = LocalDate.now().toEpochDay()
        dao.update(
            t.copy(
                status = TaskStatus.ACTIVE,
                date = maxOf(t.date ?: today, today),
                anchorDay = t.monthlyAnchor,
                completedAt = null,
                completedOn = null,
                spawnedId = null,
            )
        )
    }

    suspend fun deferTo(id: Long, date: LocalDate) = mutate(id) { t ->
        dao.update(
            t.copy(
                status = TaskStatus.ACTIVE,
                date = date.toEpochDay(),
                anchorDay = t.monthlyAnchor,
                deferCount = t.deferCount + 1,
                rolloverCount = 0,
                snoozeUntil = null,
            )
        )
        true
    }

    suspend fun deferToTomorrow(id: Long) = deferTo(id, LocalDate.now().plusDays(1))

    /** Evening check-in action: push every open task of today to tomorrow. */
    suspend fun moveAllOpenToTomorrow(): Int {
        val moved = atomically {
            val today = LocalDate.now()
            val tomorrow = today.plusDays(1).toEpochDay()
            val open = TaskLists.openToday(dao.getAll(), today)
            open.forEach { t ->
                dao.update(t.copy(date = tomorrow, anchorDay = t.monthlyAnchor, deferCount = t.deferCount + 1, rolloverCount = 0, snoozeUntil = null))
            }
            open.size
        }
        onChanged()
        return moved
    }

    /** Re-notify about this task [minutes] from now. */
    suspend fun snooze(id: Long, minutes: Int) = mutate(id) { t ->
        dao.update(t.copy(snoozeUntil = System.currentTimeMillis() + minutes * 60_000L))
        true
    }

    suspend fun makeInactive(id: Long) = mutate(id) { t ->
        dao.update(t.copy(status = TaskStatus.INACTIVE, date = null, rolloverCount = 0, snoozeUntil = null))
        true
    }

    suspend fun activate(id: Long, date: LocalDate = LocalDate.now()) = mutate(id) { t ->
        val anchor = date.dayOfMonth.takeIf { t.recurrence.isMonthly }
        dao.update(t.copy(status = TaskStatus.ACTIVE, date = date.toEpochDay(), rolloverCount = 0, anchorDay = anchor))
        true
    }

    suspend fun delete(id: Long) {
        media.deleteFor(OwnerType.TASK, id)
        dao.deleteById(id)
        onChanged()
    }

    suspend fun clearCompleted() {
        dao.completedIds().forEach { media.deleteFor(OwnerType.TASK, it) }
        dao.deleteAllCompleted()
        onChanged()
    }

    /** Redraw widgets, remove outdated reminders and re-plan the next alarm. */
    suspend fun onChanged() {
        WidgetUpdater.updateAll(context, fresh = true)
        ReminderScheduler.reschedule(context, dao.getAll())
    }

    companion object {
        @Volatile private var instance: TaskRepository? = null

        fun get(context: Context): TaskRepository = instance ?: synchronized(this) {
            instance ?: TaskRepository(context.applicationContext).also { instance = it }
        }
    }
}
