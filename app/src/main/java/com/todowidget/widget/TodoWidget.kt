package com.todowidget.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNightColor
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
/** Per-widget: is the "Completed · n" section expanded? */
val ShowDoneKey = booleanPreferencesKey("show_done")

class TodoWidget : GlanceAppWidget() {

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
            val state = currentState<Preferences>()
            val filter = TaskFilter.entries.getOrElse(state[FilterKey] ?: 0) { TaskFilter.TODAY }
            val showDone = state[ShowDoneKey] ?: false
            GlanceTheme {
                val size = LocalSize.current
                val ctx = WidgetCtx(
                    tasks = tasks,
                    today = LocalDate.now(),
                    now = System.currentTimeMillis(),
                    use24h = DateFormat.is24HourFormat(LocalContext.current),
                )
                when {
                    size.height < 110.dp -> NextUpLayout(ctx)
                    size.width < 250.dp -> CompactLayout(ctx, filter)
                    else -> FullLayout(ctx, filter, showDone)
                }
            }
        }
    }
}

private class WidgetCtx(val tasks: List<Task>, val today: LocalDate, val now: Long, val use24h: Boolean)

// ============================================================================= palette

private object Palette {
    val high = DayNightColor(day = Color(0xFFD9480F), night = Color(0xFFFF8A5C))
    val medium = DayNightColor(day = Color(0xFFB7791F), night = Color(0xFFF2C14E))
    val low = DayNightColor(day = Color(0xFF2F6FDE), night = Color(0xFF7FAEFF))
    val none = DayNightColor(day = Color(0xFF8A8794), night = Color(0xFF8F8A99))
    val soonBg = DayNightColor(day = Color(0xFFFFE8C7), night = Color(0xFF4A3A1F))
    val soonText = DayNightColor(day = Color(0xFF7A4300), night = Color(0xFFFFD8A0))

    fun priority(p: Int): ColorProvider = when (p) {
        Priority.HIGH -> high
        Priority.MEDIUM -> medium
        Priority.LOW -> low
        else -> none
    }

    fun ring(p: Int): Int = when (p) {
        Priority.HIGH -> R.drawable.ic_ring_thick
        Priority.MEDIUM -> R.drawable.ic_ring_medium
        else -> R.drawable.ic_ring_thin
    }
}

// ============================================================================= list model

private sealed interface Item {
    val key: Long
    data class Section(val label: String, override val key: Long) : Item
    data class TaskItem(val task: Task, val divider: Boolean) : Item { override val key get() = task.id }
    data class CompletedToggle(val count: Int, val expanded: Boolean) : Item { override val key get() = -1L }
}

private fun buildItems(ctx: WidgetCtx, filter: TaskFilter, showDone: Boolean): List<Item> {
    val out = mutableListOf<Item>()
    when (filter) {
        TaskFilter.TODAY -> {
            TaskLists.openToday(ctx.tasks, ctx.today).forEachIndexed { i, t -> out += Item.TaskItem(t, divider = i > 0) }
            val done = TaskLists.doneToday(ctx.tasks, ctx.today)
            if (done.isNotEmpty()) {
                out += Item.CompletedToggle(done.size, showDone)
                if (showDone) done.forEach { out += Item.TaskItem(it, divider = false) }
            }
        }
        TaskFilter.UPCOMING -> {
            var lastDate: Long? = null
            TaskLists.upcoming(ctx.tasks, ctx.today).forEach { t ->
                val newGroup = t.date != lastDate
                if (newGroup) out += Item.Section(TaskLists.sectionLabel(t.localDate!!, ctx.today), -1000L - (t.date ?: 0))
                out += Item.TaskItem(t, divider = !newGroup)
                lastDate = t.date
            }
        }
        TaskFilter.SOMEDAY -> TaskLists.someday(ctx.tasks).forEachIndexed { i, t -> out += Item.TaskItem(t, divider = i > 0) }
    }
    return out
}

// ============================================================================= full layout (≥ 4×2)

@Composable
private fun FullLayout(ctx: WidgetCtx, filter: TaskFilter, showDone: Boolean) {
    val items = buildItems(ctx, filter, showDone)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(28.dp)
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp)
    ) {
        FullHeader(ctx, filter)
        Spacer(GlanceModifier.height(10.dp))
        Tabs(ctx, filter)
        Spacer(GlanceModifier.height(10.dp))
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(20.dp)
                .padding(vertical = 4.dp)
        ) {
            if (items.isEmpty()) {
                EmptyState(filter)
            } else {
                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    items(items, itemId = { it.key }) { item ->
                        when (item) {
                            is Item.Section -> SectionHeader(item.label)
                            is Item.TaskItem -> TaskRow(ctx, item.task, item.divider, showDefer = filter == TaskFilter.TODAY)
                            is Item.CompletedToggle -> CompletedRow(item)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullHeader(ctx: WidgetCtx, filter: TaskFilter) {
    val context = LocalContext.current
    val (done, total) = TaskLists.progress(ctx.tasks, ctx.today)
    val subtitle = when (filter) {
        TaskFilter.TODAY -> if (total == 0) "Nothing planned" else "$done of $total done"
        TaskFilter.UPCOMING -> plural(TaskLists.upcoming(ctx.tasks, ctx.today).size, "planned")
        TaskFilter.SOMEDAY -> plural(TaskLists.someday(ctx.tasks).size, "parked")
    }
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = ctx.today.dayOfMonth.toString(),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 38.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(GlanceModifier.width(10.dp))
            Column {
                Text(
                    text = TaskLists.weekdayName(ctx.today),
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                )
                Text(
                    text = subtitle,
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                )
            }
        }
        if (filter == TaskFilter.TODAY && total > 0) {
            ProgressRing(done, total)
            Spacer(GlanceModifier.width(10.dp))
        }
        AddButton(filter, size = 44, radius = 16)
    }
}

@Composable
private fun ProgressRing(done: Int, total: Int) {
    val fraction = if (total == 0) 0f else done.toFloat() / total
    Box(modifier = GlanceModifier.size(40.dp), contentAlignment = Alignment.Center) {
        Image(
            provider = ImageProvider(RingBitmaps.track),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.secondaryContainer),
            modifier = GlanceModifier.size(40.dp),
        )
        if (fraction > 0f) {
            Image(
                provider = ImageProvider(RingBitmaps.arc(fraction)),
                contentDescription = "$done of $total done",
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(40.dp),
            )
        }
        Text(
            text = "${(fraction * 100).toInt()}%",
            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
private fun Tabs(ctx: WidgetCtx, selected: TaskFilter) {
    val openCount = TaskLists.openToday(ctx.tasks, ctx.today).size
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TaskFilter.entries.forEach { f ->
            val isSel = f == selected
            Row(
                modifier = (if (isSel) GlanceModifier.background(GlanceTheme.colors.secondaryContainer) else GlanceModifier)
                    .cornerRadius(16.dp)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .clickable(actionRunCallback<SetFilterAction>(actionParametersOf(FilterParamKey to f.ordinal))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = f.title,
                    style = TextStyle(
                        color = if (isSel) GlanceTheme.colors.onSecondaryContainer else GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    ),
                )
                if (f == TaskFilter.TODAY && openCount > 0) {
                    Spacer(GlanceModifier.width(6.dp))
                    Box(
                        modifier = GlanceModifier.background(GlanceTheme.colors.primary).cornerRadius(8.dp)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = openCount.toString(),
                            style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
            Spacer(GlanceModifier.width(4.dp))
        }
    }
}

@Composable
private fun TaskRow(ctx: WidgetCtx, task: Task, divider: Boolean, showDefer: Boolean) {
    val context = LocalContext.current
    val done = task.isDone
    val dueSoon = !done && TaskLists.minutesUntilDue(task, ctx.now) != null
    val overdue = !done && TaskLists.isOverdue(task, ctx.now)
    val timeText = task.dueMinutes?.let { TaskLists.timeLabel(it, ctx.use24h) }
    val meta = TaskLists.meta(task, ctx.today, skipTime = dueSoon || overdue, use24h = ctx.use24h)
    val metaIsWarning = !done && task.rolloverCount > 0

    Column(modifier = GlanceModifier.fillMaxWidth()) {
        if (divider) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Spacer(GlanceModifier.width(52.dp))
                Box(modifier = GlanceModifier.defaultWeight().height(1.dp).background(GlanceTheme.colors.surfaceVariant)) {}
                Spacer(GlanceModifier.width(12.dp))
            }
        }
        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(start = 6.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Checkbox: ring coloured by priority, thicker for higher priority.
            Box(
                modifier = GlanceModifier
                    .size(44.dp)
                    .clickable(actionRunCallback<ToggleTaskAction>(actionParametersOf(TaskIdKey to task.id))),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(if (done) R.drawable.ic_check_filled else Palette.ring(task.priority)),
                    contentDescription = if (done) "Mark ${task.title} not done" else "Complete ${task.title}",
                    colorFilter = ColorFilter.tint(if (done) GlanceTheme.colors.primary else Palette.priority(task.priority)),
                    modifier = GlanceModifier.size(22.dp),
                )
            }
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .padding(vertical = 6.dp)
                    .clickable(actionStartActivity(editIntent(context, task.id))),
            ) {
                Text(
                    text = task.title,
                    maxLines = 2,
                    style = TextStyle(
                        color = if (done) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = if (task.priority == Priority.HIGH && !done) FontWeight.Bold else FontWeight.Medium,
                        textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                )
                if (dueSoon || overdue) {
                    Spacer(GlanceModifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = GlanceModifier
                                .background(if (overdue) GlanceTheme.colors.errorContainer else Palette.soonBg)
                                .cornerRadius(6.dp)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = (if (overdue) "Overdue · " else "Due soon · ") + timeText,
                                style = TextStyle(
                                    color = if (overdue) GlanceTheme.colors.onErrorContainer else Palette.soonText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                        if (meta.isNotEmpty()) {
                            Text(
                                text = "  $meta",
                                maxLines = 1,
                                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                            )
                        }
                    }
                } else if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        maxLines = 1,
                        style = TextStyle(
                            color = if (metaIsWarning) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = if (metaIsWarning) FontWeight.Medium else FontWeight.Normal,
                        ),
                    )
                }
            }
            if (showDefer && task.status == TaskStatus.ACTIVE) {
                Box(
                    modifier = GlanceModifier
                        .size(44.dp)
                        .clickable(actionRunCallback<DeferTomorrowAction>(actionParametersOf(TaskIdKey to task.id))),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_defer),
                        contentDescription = "Move ${task.title} to tomorrow",
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                        modifier = GlanceModifier.size(20.dp),
                    )
                }
            } else {
                Spacer(GlanceModifier.width(10.dp))
            }
        }
    }
}

@Composable
private fun SectionHeader(label: String) {
    Text(
        text = label,
        maxLines = 1,
        modifier = GlanceModifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 2.dp),
        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold),
    )
}

@Composable
private fun CompletedRow(item: Item.CompletedToggle) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clickable(actionRunCallback<ToggleShowDoneAction>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(if (item.expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
            modifier = GlanceModifier.size(18.dp),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = "Completed · ${item.count}",
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun EmptyState(filter: TaskFilter) {
    val (title, hint) = when (filter) {
        TaskFilter.TODAY -> "All clear" to "Tap + to add a task"
        TaskFilter.UPCOMING -> "Nothing planned" to "Deferred tasks show up here"
        TaskFilter.SOMEDAY -> "No someday ideas" to "Parked tasks wait here"
    }
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        )
        Text(
            text = hint,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center),
        )
    }
}

// ============================================================================= compact layout (2×2, 3×2)

@Composable
private fun CompactLayout(ctx: WidgetCtx, filter: TaskFilter) {
    val context = LocalContext.current
    val list = TaskLists.forFilter(filter, ctx.tasks, ctx.today).filter { !it.isDone }
    val (done, total) = TaskLists.progress(ctx.tasks, ctx.today)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(28.dp)
            .padding(12.dp)
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight().clickable(actionRunCallback<CycleFilterAction>())) {
                Text(
                    text = filter.title,
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = if (filter == TaskFilter.TODAY) "$done of $total" else plural(list.size, "task"),
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                )
            }
            AddButton(filter, size = 36, radius = 12)
        }
        Spacer(GlanceModifier.height(8.dp))
        if (list.isEmpty()) {
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("All clear", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp))
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(list, itemId = { it.id }) { task ->
                    Column(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().background(GlanceTheme.colors.surface).cornerRadius(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = GlanceModifier.size(36.dp)
                                    .clickable(actionRunCallback<ToggleTaskAction>(actionParametersOf(TaskIdKey to task.id))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    provider = ImageProvider(Palette.ring(task.priority)),
                                    contentDescription = "Complete ${task.title}",
                                    colorFilter = ColorFilter.tint(Palette.priority(task.priority)),
                                    modifier = GlanceModifier.size(17.dp),
                                )
                            }
                            Text(
                                text = task.title,
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight().padding(end = 8.dp, top = 9.dp, bottom = 9.dp)
                                    .clickable(actionStartActivity(editIntent(context, task.id))),
                                style = TextStyle(
                                    color = GlanceTheme.colors.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = if (task.priority == Priority.HIGH) FontWeight.Bold else FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================= next-up layout (4×1, 2×1)

@Composable
private fun NextUpLayout(ctx: WidgetCtx) {
    val context = LocalContext.current
    val open = TaskLists.openToday(ctx.tasks, ctx.today)
    // Most urgent: anything overdue or due within the hour (earliest first), else the top of the list.
    val next = open.filter { TaskLists.isOverdue(it, ctx.now) || TaskLists.minutesUntilDue(it, ctx.now) != null }
        .minByOrNull { it.dueMinutes!! } ?: open.firstOrNull()

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(28.dp)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (next == null) {
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(Intent(context, MainActivity::class.java)))) {
                Text("ALL CLEAR", style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold))
                Text("Nothing left today", style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium))
            }
        } else {
            Box(
                modifier = GlanceModifier.size(44.dp)
                    .clickable(actionRunCallback<ToggleTaskAction>(actionParametersOf(TaskIdKey to next.id))),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(Palette.ring(next.priority)),
                    contentDescription = "Complete ${next.title}",
                    colorFilter = ColorFilter.tint(Palette.priority(next.priority)),
                    modifier = GlanceModifier.size(22.dp),
                )
            }
            Column(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(editIntent(context, next.id)))) {
                val time = next.dueMinutes?.let { " · " + TaskLists.timeLabel(it, ctx.use24h) } ?: ""
                Text(
                    text = "NEXT UP · ${open.size} LEFT$time".uppercase(),
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    text = next.title,
                    maxLines = 1,
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
        AddButton(TaskFilter.TODAY, size = 44, radius = 16)
    }
}

// ============================================================================= shared bits

@Composable
private fun AddButton(filter: TaskFilter, size: Int, radius: Int) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier
            .size(size.dp)
            .cornerRadius(radius.dp)
            .background(GlanceTheme.colors.primary)
            .clickable(actionStartActivity(addIntent(context, filter))),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_add),
            contentDescription = "Add task",
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
            modifier = GlanceModifier.size((size / 2).dp),
        )
    }
}

private fun plural(n: Int, word: String) = "$n $word"

/** White alpha masks for the progress ring, tinted at render time so they follow Material You. */
private object RingBitmaps {
    private const val PX = 120
    private const val STROKE = 14f

    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = STROKE
        strokeCap = Paint.Cap.ROUND
        color = android.graphics.Color.WHITE
    }

    private val rect = RectF(STROKE / 2 + 2, STROKE / 2 + 2, PX - STROKE / 2 - 2, PX - STROKE / 2 - 2)

    val track: Bitmap by lazy {
        Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888).also { Canvas(it).drawOval(rect, paint()) }
    }

    private val cache = HashMap<Int, Bitmap>()

    fun arc(fraction: Float): Bitmap {
        val pct = (fraction.coerceIn(0f, 1f) * 100).toInt()
        return synchronized(cache) {
            cache.getOrPut(pct) {
                Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888).also {
                    Canvas(it).drawArc(rect, -90f, 360f * pct / 100f, false, paint())
                }
            }
        }
    }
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
