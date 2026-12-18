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
 * Widget provider: only the callbacks the launcher sends (placed, resized, removed, updated).
 * Taps are handled by [WidgetActionReceiver], which is not exported, so other apps can't send them.
 * (Class name kept from v1/v2 so widgets already on the home screen keep working.)
 */
class TodoWidgetReceiver : AppWidgetProvider() {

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

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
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
