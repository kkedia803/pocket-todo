package io.github.kkedia803.pockettodo.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.kkedia803.pockettodo.data.TaskFilter
import io.github.kkedia803.pockettodo.data.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** A widget tap that passed [WidgetActionRules.validate]. */
internal data class WidgetCall(val action: String, val widgetId: Int, val taskId: Long, val arg: Int)

/** Pure checks on what a widget tap may ask for, so a malformed intent can never do anything surprising. */
internal object WidgetActionRules {
    val ACTIONS = setOf(
        WidgetActionReceiver.ACTION_TOGGLE, WidgetActionReceiver.ACTION_DEFER, WidgetActionReceiver.ACTION_SET_FILTER,
        WidgetActionReceiver.ACTION_CYCLE, WidgetActionReceiver.ACTION_PAGE, WidgetActionReceiver.ACTION_TOGGLE_COMPLETED,
    )

    /** Returns the cleaned-up call, or null if it should be ignored. [liveWidgets] are the widget ids that exist now. */
    fun validate(action: String?, widgetId: Int, taskId: Long, arg: Int, liveWidgets: Set<Int>): WidgetCall? {
        if (action == null || action !in ACTIONS) return null
        if (widgetId !in liveWidgets) return null
        return when (action) {
            WidgetActionReceiver.ACTION_TOGGLE, WidgetActionReceiver.ACTION_DEFER ->
                if (taskId > 0) WidgetCall(action, widgetId, taskId, 0) else null
            WidgetActionReceiver.ACTION_SET_FILTER ->
                if (arg in TaskFilter.entries.indices) WidgetCall(action, widgetId, -1, arg) else null
            WidgetActionReceiver.ACTION_PAGE -> WidgetCall(action, widgetId, -1, arg.coerceIn(-1, 1))
            else -> WidgetCall(action, widgetId, -1, 0)
        }
    }
}

/**
 * Handles taps on the widget. Not exported: only our own widget PendingIntents can reach it, so another app
 * can't complete or defer your tasks. Taps arrive as direct broadcasts and are answered with an immediate
 * RemoteViews update, with no job queue and no trampoline activity.
 */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val live = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, TodoWidgetReceiver::class.java)).toSet()
        val call = WidgetActionRules.validate(
            action = intent.action,
            widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID),
            taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L),
            arg = intent.getIntExtra(EXTRA_ARG, 0),
            liveWidgets = live,
        ) ?: return
        val pending = goAsync()
        scope.launch {
            try { run(context, call) } finally { pending.finish() }
        }
    }

    private suspend fun run(context: Context, call: WidgetCall) {
        val id = call.widgetId
        when (call.action) {
            // UI-only changes: no database access, redraw from the in-memory snapshot.
            ACTION_SET_FILTER -> {
                WidgetState.setFilter(context, id, TaskFilter.entries[call.arg])
                WidgetUpdater.update(context, id)
            }
            ACTION_CYCLE -> {
                WidgetState.setFilter(context, id, WidgetState.filter(context, id).next())
                WidgetUpdater.update(context, id)
            }
            ACTION_PAGE -> {
                WidgetState.setPage(context, id, WidgetState.page(context, id) + call.arg)
                WidgetUpdater.update(context, id)
            }
            ACTION_TOGGLE_COMPLETED -> {
                WidgetState.toggleShowDone(context, id)
                WidgetUpdater.update(context, id)
            }
            // Data changes: the repository writes, then redraws every widget.
            ACTION_TOGGLE -> TaskRepository.get(context).toggleDone(call.taskId)
            ACTION_DEFER -> TaskRepository.get(context).deferToTomorrow(call.taskId)
        }
    }

    companion object {
        const val ACTION_TOGGLE = "io.github.kkedia803.pockettodo.widget.TOGGLE"
        const val ACTION_DEFER = "io.github.kkedia803.pockettodo.widget.DEFER"
        const val ACTION_SET_FILTER = "io.github.kkedia803.pockettodo.widget.SET_FILTER"
        const val ACTION_CYCLE = "io.github.kkedia803.pockettodo.widget.CYCLE"
        const val ACTION_PAGE = "io.github.kkedia803.pockettodo.widget.PAGE"
        const val ACTION_TOGGLE_COMPLETED = "io.github.kkedia803.pockettodo.widget.TOGGLE_COMPLETED"

        const val EXTRA_WIDGET_ID = "widget_id"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_ARG = "arg"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
