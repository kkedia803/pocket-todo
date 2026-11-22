package com.todowidget.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import com.todowidget.data.TaskFilter
import com.todowidget.data.TaskRepository

val TaskIdKey = ActionParameters.Key<Long>("taskId")

/** Checkbox tap: complete or un-complete. */
class ToggleTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskIdKey] ?: return
        TaskRepository.get(context).toggleDone(id)
    }
}

/** "⏭" button on a row: push the task to tomorrow. */
class DeferTomorrowAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskIdKey] ?: return
        TaskRepository.get(context).deferToTomorrow(id)
    }
}

/** Header tap: Today → Upcoming → Someday → Today, stored separately for each widget. */
class CycleFilterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { prefs ->
            val current = TaskFilter.entries.getOrElse(prefs[FilterKey] ?: 0) { TaskFilter.TODAY }
            prefs[FilterKey] = current.next().ordinal
        }
        TodoWidget().update(context, glanceId)
    }
}
