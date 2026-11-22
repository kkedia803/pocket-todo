package com.todowidget.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.todowidget.widget.TodoWidget
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Single place for every business rule. Each write refreshes all placed widgets.
 */
class TaskRepository private constructor(private val context: Context) {

    private val dao = TodoDatabase.get(context).taskDao()

    fun observeAll(): Flow<List<Task>> = dao.observeAll()

    suspend fun getAll(): List<Task> = dao.getAll()

    suspend fun get(id: Long): Task? = dao.getById(id)

    // ---------------------------------------------------------------- day change

    /** Moves unfinished past tasks to today. Safe to call as often as you like. */
    suspend fun rollover(today: LocalDate = LocalDate.now()): Int {
        val day = today.toEpochDay()
        val moved = dao.rollover(day)
        dao.purgeCompletedBefore(day - COMPLETED_RETENTION_DAYS)
        return moved
    }

    /** Rollover + redraw; used by the midnight alarm and system time-change events. */
    suspend fun rolloverAndRefresh() {
        rollover()
        refreshWidgets()
    }

    // ---------------------------------------------------------------- mutations

    suspend fun add(
        title: String,
        date: LocalDate?,
        priority: Int = Priority.NONE,
        recurrence: Recurrence = Recurrence.NONE,
        notes: String = "",
    ): Long {
        val id = dao.insert(
            Task(
                title = title.trim(),
                notes = notes.trim(),
                priority = priority,
                status = if (date == null) TaskStatus.INACTIVE else TaskStatus.ACTIVE,
                date = date?.toEpochDay(),
                recurrence = recurrence,
            )
        )
        refreshWidgets()
        return id
    }

    /** Edits title/notes/priority/recurrence. Date and status change through the dedicated actions. */
    suspend fun updateDetails(id: Long, title: String, notes: String, priority: Int, recurrence: Recurrence) {
        val t = dao.getById(id) ?: return
        dao.update(t.copy(title = title.trim(), notes = notes.trim(), priority = priority, recurrence = recurrence))
        refreshWidgets()
    }

    suspend fun toggleDone(id: Long) {
        val t = dao.getById(id) ?: return
        if (t.isDone) reopen(t) else complete(t)
        refreshWidgets()
    }

    private suspend fun complete(t: Task) {
        val today = LocalDate.now()
        var spawned: Long? = null
        if (t.recurrence != Recurrence.NONE) {
            val base = maxOf(t.localDate ?: today, today)
            spawned = dao.insert(
                t.copy(
                    id = 0,
                    status = TaskStatus.ACTIVE,
                    date = t.recurrence.next(base).toEpochDay(),
                    rolloverCount = 0,
                    deferCount = 0,
                    createdAt = System.currentTimeMillis(),
                    completedAt = null,
                    completedOn = null,
                    spawnedId = null,
                )
            )
        }
        dao.update(
            t.copy(
                status = TaskStatus.DONE,
                completedAt = System.currentTimeMillis(),
                completedOn = today.toEpochDay(),
                spawnedId = spawned,
            )
        )
    }

    private suspend fun reopen(t: Task) {
        // Undo the next occurrence a recurring task created, if it is still untouched.
        t.spawnedId?.let { sid ->
            val next = dao.getById(sid)
            if (next != null && next.status == TaskStatus.ACTIVE) dao.deleteById(sid)
        }
        val today = LocalDate.now().toEpochDay()
        dao.update(
            t.copy(
                status = TaskStatus.ACTIVE,
                date = maxOf(t.date ?: today, today),
                completedAt = null,
                completedOn = null,
                spawnedId = null,
            )
        )
    }

    suspend fun deferTo(id: Long, date: LocalDate) {
        val t = dao.getById(id) ?: return
        dao.update(
            t.copy(
                status = TaskStatus.ACTIVE,
                date = date.toEpochDay(),
                deferCount = t.deferCount + 1,
                rolloverCount = 0,
            )
        )
        refreshWidgets()
    }

    suspend fun deferToTomorrow(id: Long) = deferTo(id, LocalDate.now().plusDays(1))

    suspend fun makeInactive(id: Long) {
        val t = dao.getById(id) ?: return
        dao.update(t.copy(status = TaskStatus.INACTIVE, date = null, rolloverCount = 0))
        refreshWidgets()
    }

    suspend fun activate(id: Long, date: LocalDate = LocalDate.now()) {
        val t = dao.getById(id) ?: return
        dao.update(t.copy(status = TaskStatus.ACTIVE, date = date.toEpochDay(), rolloverCount = 0))
        refreshWidgets()
    }

    suspend fun delete(id: Long) {
        dao.deleteById(id)
        refreshWidgets()
    }

    suspend fun clearCompleted() {
        dao.deleteAllCompleted()
        refreshWidgets()
    }

    suspend fun refreshWidgets() {
        TodoWidget().updateAll(context)
    }

    companion object {
        private const val COMPLETED_RETENTION_DAYS = 30

        @Volatile private var instance: TaskRepository? = null

        fun get(context: Context): TaskRepository = instance ?: synchronized(this) {
            instance ?: TaskRepository(context.applicationContext).also { instance = it }
        }
    }
}
