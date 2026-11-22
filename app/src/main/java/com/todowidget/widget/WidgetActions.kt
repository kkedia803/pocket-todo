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

/** "»" button on a row: push the task to tomorrow. */
class DeferTomorrowAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskIdKey] ?: return
        TaskRepository.get(context).deferToTomorrow(id)
    }
}

/** Compact widget title tap: Today → Upcoming → Someday → Today, stored per widget. */
class CycleFilterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { prefs ->
            val current = TaskFilter.entries.getOrElse(prefs[FilterKey] ?: 0) { TaskFilter.TODAY }
            prefs[FilterKey] = current.next().ordinal
        }
        TodoWidget().update(context, glanceId)
    }
}

val FilterParamKey = ActionParameters.Key<Int>("filter")

/** Tab tap: show a specific list. */
class SetFilterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val f = parameters[FilterParamKey] ?: return
        updateAppWidgetState(context, glanceId) { it[FilterKey] = f }
        TodoWidget().update(context, glanceId)
    }
}

/** "Completed · n" row: expand / collapse today's finished tasks. */
class ToggleShowDoneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { it[ShowDoneKey] = !(it[ShowDoneKey] ?: false) }
        TodoWidget().update(context, glanceId)
    }
}
