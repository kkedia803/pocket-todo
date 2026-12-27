package io.github.kkedia803.pockettodo.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskFilter
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.scheduling.DayChangeScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Widget provider. Taps arrive here as direct broadcasts and are answered with an immediate
 * RemoteViews update, with no job queue and no trampoline activity.
 * (Class name kept from v1/v2 so widgets already on the home screen keep working.)
 */
class TodoWidgetReceiver : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action !in OWN_ACTIONS) {
            super.onReceive(context, intent)
            return
        }
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId !in WidgetUpdater.ids(context)) return
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        val arg = intent.getIntExtra(EXTRA_ARG, 0)
        async {
            when (action) {
                // UI-only changes: no database access, redraw from the in-memory snapshot.
                ACTION_SET_FILTER -> {
                    val filter = TaskFilter.entries.getOrNull(arg) ?: return@async
                    WidgetState.setFilter(context, widgetId, filter)
                    WidgetUpdater.update(context, widgetId)
                }
                ACTION_CYCLE -> {
                    WidgetState.setFilter(context, widgetId, WidgetState.filter(context, widgetId).next())
                    WidgetUpdater.update(context, widgetId)
                }
                ACTION_PAGE -> {
                    if (arg != -1 && arg != 1) return@async
                    WidgetState.setPage(context, widgetId, WidgetState.page(context, widgetId) + arg)
                    WidgetUpdater.update(context, widgetId)
                }
                ACTION_TOGGLE_COMPLETED -> {
                    WidgetState.toggleShowDone(context, widgetId)
                    WidgetUpdater.update(context, widgetId)
                }
                // Data changes: the repository writes, then redraws every widget.
                // arg says which state the tapped ring was asking for, so a stale widget can't flip it back.
                ACTION_TOGGLE -> TaskRepository.get(context).setDone(taskId, arg == 1)
                ACTION_DEFER -> TaskRepository.get(context).deferToTomorrow(taskId)
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        DayChangeScheduler.schedule(context)
        async { WidgetUpdater.updateAll(context, fresh = true) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        // Resized: pick the layout and page size for the new size.
        async { WidgetUpdater.update(context, appWidgetId) }
    }

    override fun onEnabled(context: Context) {
        DayChangeScheduler.schedule(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetState.remove(context, it) }
    }

    private fun async(block: suspend () -> Unit) {
        val pending = goAsync()
        scope.launch {
            try { block() } finally { pending.finish() }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "io.github.kkedia803.pockettodo.widget.TOGGLE"
        const val ACTION_DEFER = "io.github.kkedia803.pockettodo.widget.DEFER"
        const val ACTION_SET_FILTER = "io.github.kkedia803.pockettodo.widget.SET_FILTER"
        const val ACTION_CYCLE = "io.github.kkedia803.pockettodo.widget.CYCLE"
        const val ACTION_PAGE = "io.github.kkedia803.pockettodo.widget.PAGE"
        const val ACTION_TOGGLE_COMPLETED = "io.github.kkedia803.pockettodo.widget.TOGGLE_COMPLETED"
        private val OWN_ACTIONS = setOf(ACTION_TOGGLE, ACTION_DEFER, ACTION_SET_FILTER, ACTION_CYCLE, ACTION_PAGE, ACTION_TOGGLE_COMPLETED)

        const val EXTRA_WIDGET_ID = "widget_id"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_ARG = "arg"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}

/** Renders widgets. Keeps the last task list in memory so tab/page switches never touch the database. */
object WidgetUpdater {
    @Volatile private var snapshot: List<Task>? = null
    @Volatile private var snapshotDay: Long = -1

    /** Redraw every placed widget. [fresh] re-reads the database (after any data change). */
    suspend fun updateAll(context: Context, fresh: Boolean = true) {
        val ids = ids(context)
        if (ids.isEmpty()) return
        val tasks = tasks(context, fresh)
        ids.forEach { push(context, it, tasks) }
    }

    /** Redraw one widget from the snapshot (UI-only change such as a tab switch). */
    suspend fun update(context: Context, widgetId: Int) {
        push(context, widgetId, tasks(context, fresh = false))
    }

    private suspend fun tasks(context: Context, fresh: Boolean): List<Task> {
        val today = LocalDate.now().toEpochDay()
        val cached = snapshot
        if (!fresh && cached != null && snapshotDay == today) return cached
        val repo = TaskRepository.get(context)
        repo.rolloverIfNeeded()
        return repo.getAll().also { snapshot = it; snapshotDay = today }
    }

    private fun push(context: Context, widgetId: Int, tasks: List<Task>) {
        val mgr = AppWidgetManager.getInstance(context)
        val opts = mgr.getAppWidgetOptions(widgetId)
        // Portrait size: min width × max height.
        val size = WidgetRenderer.Size(
            widthDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
            heightDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0),
        )
        mgr.updateAppWidget(widgetId, WidgetRenderer.render(context, widgetId, tasks, size))
    }

    fun ids(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TodoWidgetReceiver::class.java))
}
