package com.todowidget.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.todowidget.R
import com.todowidget.data.Priority
import com.todowidget.data.Task
import com.todowidget.data.TaskFilter
import com.todowidget.data.TaskLists
import com.todowidget.data.TaskRepository
import com.todowidget.data.TaskStatus
import com.todowidget.ui.MainActivity
import com.todowidget.ui.TaskEditorActivity
import java.time.LocalDate

/** Per-widget selected list (ordinal of [TaskFilter]). */
val FilterKey = intPreferencesKey("filter")

class TodoWidget : GlanceAppWidget() {

    // Exact: we get the real size in LocalSize and pick compact/detailed rows from it.
    override val sizeMode: SizeMode = SizeMode.Exact

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = TaskRepository.get(context)
        // Lazy rollover: even if OxygenOS killed the midnight alarm, every render is correct.
        repo.rollover()
        val initial = repo.getAll()
        val flow = repo.observeAll()

        provideContent {
            val tasks by flow.collectAsState(initial = initial)
            val filter = TaskFilter.entries.getOrElse(currentState<Preferences>()[FilterKey] ?: 0) { TaskFilter.TODAY }
            GlanceTheme {
                WidgetContent(tasks = tasks, filter = filter, today = LocalDate.now())
            }
        }
    }
}

// ----------------------------------------------------------------------------- UI

@Composable
private fun WidgetContent(tasks: List<Task>, filter: TaskFilter, today: LocalDate) {
    val size = LocalSize.current
    val detailed = size.width >= 220.dp
    val items = TaskLists.forFilter(filter, tasks, today)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Header(filter = filter, tasks = tasks, today = today, count = items.size, detailed = detailed)
        Spacer(GlanceModifier.height(6.dp))
        if (items.isEmpty()) {
            EmptyState(filter)
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(items, itemId = { it.id }) { task ->
                    TaskRow(task = task, today = today, detailed = detailed, filter = filter)
                }
            }
        }
    }
}

@Composable
private fun Header(filter: TaskFilter, tasks: List<Task>, today: LocalDate, count: Int, detailed: Boolean) {
    val context = LocalContext.current
    val subtitle = when (filter) {
        TaskFilter.TODAY -> {
            val (done, total) = TaskLists.progress(tasks, today)
            if (detailed) "${TaskLists.headerDate(today)} · $done/$total done" else "$done/$total"
        }
        else -> "$count task" + if (count == 1) "" else "s"
    }

    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Tapping the title cycles Today → Upcoming → Someday.
        Column(modifier = GlanceModifier.defaultWeight().clickable(actionRunCallback<CycleFilterAction>())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = filter.title,
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                )
                Image(
                    provider = ImageProvider(R.drawable.ic_swap),
                    contentDescription = "Switch list",
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                    modifier = GlanceModifier.size(16.dp).padding(start = 2.dp),
                )
            }
            Text(
                text = subtitle,
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
            )
        }
        if (detailed) {
            Image(
                provider = ImageProvider(R.drawable.ic_open),
                contentDescription = "Open app",
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier
                    .size(36.dp)
                    .padding(8.dp)
                    .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
            )
            Spacer(GlanceModifier.width(4.dp))
        }
        Box(
            modifier = GlanceModifier
                .size(36.dp)
                .cornerRadius(18.dp)
                .background(GlanceTheme.colors.primary)
                .clickable(actionStartActivity(addIntent(context, filter))),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_add),
                contentDescription = "Add task",
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                modifier = GlanceModifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun TaskRow(task: Task, today: LocalDate, detailed: Boolean, filter: TaskFilter) {
    val context = LocalContext.current
    val done = task.isDone
    val meta = if (detailed) TaskLists.meta(task, today) else ""

    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Priority colour bar.
        Box(
            modifier = GlanceModifier
                .width(3.dp)
                .height(28.dp)
                .cornerRadius(2.dp)
                .background(priorityColor(task.priority)),
        ) {}

        CheckBox(
            checked = done,
            onCheckedChange = actionRunCallback<ToggleTaskAction>(actionParametersOf(TaskIdKey to task.id)),
        )

        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .padding(vertical = 4.dp)
                .clickable(actionStartActivity(editIntent(context, task.id))),
        ) {
            Text(
                text = task.title,
                maxLines = if (detailed) 2 else 1,
                style = TextStyle(
                    color = if (done) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = if (task.priority == Priority.HIGH && !done) FontWeight.Bold else FontWeight.Normal,
                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                ),
            )
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    maxLines = 1,
                    style = TextStyle(
                        color = if (task.rolloverCount > 0 && !done) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp,
                    ),
                )
            }
        }

        // One-tap "do it tomorrow" for open tasks on Today (wide widgets only).
        if (detailed && filter == TaskFilter.TODAY && task.status == TaskStatus.ACTIVE) {
            Image(
                provider = ImageProvider(R.drawable.ic_defer),
                contentDescription = "Defer to tomorrow",
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier
                    .size(32.dp)
                    .padding(6.dp)
                    .clickable(actionRunCallback<DeferTomorrowAction>(actionParametersOf(TaskIdKey to task.id))),
            )
        }
    }
}

@Composable
private fun EmptyState(filter: TaskFilter) {
    val (title, hint) = when (filter) {
        TaskFilter.TODAY -> "All clear 🎉" to "Tap + to add a task"
        TaskFilter.UPCOMING -> "Nothing planned" to "Deferred tasks show up here"
        TaskFilter.SOMEDAY -> "No someday ideas" to "Inactive tasks wait here"
    }
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
        )
        Text(
            text = hint,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center),
        )
    }
}

// ----------------------------------------------------------------------------- helpers

private val highColor = ColorProvider(Color(0xFFE53935))
private val mediumColor = ColorProvider(Color(0xFFFB8C00))
private val lowColor = ColorProvider(Color(0xFF1E88E5))
private val noneColor = ColorProvider(Color.Transparent)

private fun priorityColor(priority: Int): ColorProvider = when (priority) {
    Priority.HIGH -> highColor
    Priority.MEDIUM -> mediumColor
    Priority.LOW -> lowColor
    else -> noneColor
}

private fun editIntent(context: Context, taskId: Long): Intent =
    Intent(context, TaskEditorActivity::class.java)
        // Unique data so every row gets its own PendingIntent.
        .setData(Uri.parse("todowidget://task/$taskId"))
        .putExtra(TaskEditorActivity.EXTRA_TASK_ID, taskId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

private fun addIntent(context: Context, filter: TaskFilter): Intent =
    Intent(context, TaskEditorActivity::class.java)
        .setData(Uri.parse("todowidget://add/${filter.name}"))
        .putExtra(TaskEditorActivity.EXTRA_DEFAULT_SOMEDAY, filter == TaskFilter.SOMEDAY)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
