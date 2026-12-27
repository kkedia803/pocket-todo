package io.github.kkedia803.pockettodo.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import io.github.kkedia803.pockettodo.R
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskFilter
import io.github.kkedia803.pockettodo.data.TaskLists
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.ideas.RecordIdeaActivity
import io.github.kkedia803.pockettodo.ui.MainActivity
import io.github.kkedia803.pockettodo.ui.TaskEditorActivity
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/**
 * Builds plain RemoteViews for one widget. Everything here is synchronous and cheap
 * (no bitmaps, no Compose, no WorkManager), so a tap → redraw takes a few milliseconds.
 *
 * Look (docs/design/WIDGET.md): dark in both system themes, one rounded row per task with two lines, and colour
 * only where it means something: orange = high priority, yellow = carried over, mint = everything else.
 */
object WidgetRenderer {

    class Size(val widthDp: Int, val heightDp: Int)

    private class Ctx(
        val context: Context,
        val widgetId: Int,
        val tasks: List<Task>,
        val today: LocalDate,
        val now: Long,
        val use24h: Boolean = DateFormat.is24HourFormat(context),
    )

    fun render(
        context: Context,
        widgetId: Int,
        tasks: List<Task>,
        size: Size,
        clock: Clock = Clock.systemDefaultZone(),
    ): RemoteViews {
        val now = clock.millis()
        val today = Instant.ofEpochMilli(now).atZone(clock.zone).toLocalDate()
        val ctx = Ctx(context, widgetId, tasks, today, now)
        val rv = when {
            size.heightDp in 1 until 110 -> nextUp(ctx)
            size.widthDp in 1 until 250 -> compact(ctx, size)
            else -> full(ctx, size)
        }
        // Mic: record an idea straight from the home screen (ideas themselves are only shown in the app).
        rv.click(R.id.record, recordIntent(context))
        return rv
    }

    // ============================================================== full (4×2 and up)

    private fun full(ctx: Ctx, size: Size): RemoteViews {
        val c = ctx.context
        val id = ctx.widgetId
        val filter = WidgetState.filter(c, id)
        val showDone = WidgetState.showDone(c, id)
        val rv = RemoteViews(c.packageName, R.layout.widget_full)

        // Header: list name and how many are waiting in it
        val doneToday = TaskLists.doneToday(ctx.tasks, ctx.today)
        rv.setTextViewText(R.id.title, filter.title)
        rv.setTextViewText(R.id.subtitle, countLabel(ctx, filter))
        rv.click(R.id.add, addIntent(c, filter))
        rv.click(R.id.header_open, openApp(c))

        // Tabs
        tab(rv, ctx, R.id.tab_today, "Today", TaskFilter.TODAY, filter)
        tab(rv, ctx, R.id.tab_upcoming, "Upcoming", TaskFilter.UPCOMING, filter)
        tab(rv, ctx, R.id.tab_someday, "Someday", TaskFilter.SOMEDAY, filter)

        // List, one page. Done and the page arrows sit beside the tabs, or on their own line when narrow.
        val doneCount = if (filter == TaskFilter.TODAY) doneToday.size else 0
        val items = WidgetPaging.items(ctx.tasks, filter, ctx.today, showDone)
        val rowDp = WidgetPaging.rowDp(c.resources.configuration.fontScale)
        val budget = size.heightDp.takeIf { it > 0 }?.minus(FULL_OVERHEAD_DP) ?: 260
        fun paginate(dp: Int) = WidgetPaging.paginate(items, dp.coerceAtLeast(rowDp), rowDp)
        var pages = paginate(budget)
        val narrow = size.widthDp in 1 until INLINE_EXTRAS_DP
        val ownLine = narrow && (doneCount > 0 || pages.size > 1)
        if (ownLine) pages = paginate(budget - EXTRAS_ROW_DP)
        val page = WidgetState.page(c, id).coerceIn(0, (pages.size - 1).coerceAtLeast(0))

        rv.removeAllViews(R.id.list)
        if (pages.isEmpty()) {
            rv.addView(R.id.list, empty(ctx, filter, doneToday.isNotEmpty()))
        } else {
            pages[page].forEach { item ->
                rv.addView(R.id.list, when (item) {
                    is WItem.Section -> RemoteViews(c.packageName, R.layout.widget_row_section).apply {
                        setTextViewText(R.id.section, item.label)
                    }
                    is WItem.Row -> taskRow(ctx, item.task, showDefer = filter == TaskFilter.TODAY)
                })
            }
        }

        val showExtras = doneCount > 0 || pages.size > 1
        rv.setViewVisibility(R.id.extras_row, if (ownLine) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.extras, if (showExtras && !ownLine) View.VISIBLE else View.GONE)
        // Tabs are centred until something shares their line.
        rv.setViewVisibility(R.id.space_start, if (showExtras && !ownLine) View.GONE else View.VISIBLE)
        val slot = if (ownLine) Extras(R.id.done_row, R.id.prev_row, R.id.next_row) else Extras(R.id.done, R.id.prev, R.id.next)
        rv.setViewVisibility(slot.done, if (doneCount > 0) View.VISIBLE else View.GONE)
        if (doneCount > 0) {
            rv.setTextViewText(slot.done, "✓ $doneCount")
            rv.setContentDescription(slot.done, if (showDone) "Hide $doneCount completed" else "Show $doneCount completed")
            rv.setInt(slot.done, "setBackgroundResource", if (showDone) R.drawable.wg_tab_on else R.drawable.wg_tab_off)
            textColor(rv, c, slot.done, if (showDone) R.color.w_bg else R.color.w_ink)
            rv.click(slot.done, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE_COMPLETED, id))
        }
        val paged = if (pages.size > 1) View.VISIBLE else View.GONE
        rv.setViewVisibility(slot.prev, paged)
        rv.setViewVisibility(slot.next, paged)
        if (pages.size > 1) {
            rv.setInt(slot.prev, "setImageAlpha", if (page > 0) 255 else 90)
            rv.setInt(slot.next, "setImageAlpha", if (page < pages.size - 1) 255 else 90)
            rv.click(slot.prev, broadcast(c, TodoWidgetReceiver.ACTION_PAGE, id, arg = -1))
            rv.click(slot.next, broadcast(c, TodoWidgetReceiver.ACTION_PAGE, id, arg = 1))
        }
        return rv
    }

    private class Extras(val done: Int, val prev: Int, val next: Int)

    private fun countLabel(ctx: Ctx, filter: TaskFilter): String {
        val count = TaskLists.forFilter(filter, ctx.tasks, ctx.today).count { !it.isDone }
        return if (count > 0) "$count" else ""
    }

    /** Selected tab: a light pill. */
    private fun tab(rv: RemoteViews, ctx: Ctx, viewId: Int, label: String, f: TaskFilter, selected: TaskFilter) {
        val sel = f == selected
        rv.setTextViewText(viewId, label)
        rv.setInt(viewId, "setBackgroundResource", if (sel) R.drawable.wg_tab_on else R.drawable.wg_tab_off)
        textColor(rv, ctx.context, viewId, if (sel) R.color.w_bg else R.color.w_dim)
        rv.click(viewId, broadcast(ctx.context, TodoWidgetReceiver.ACTION_SET_FILTER, ctx.widgetId, arg = f.ordinal))
    }

    private fun dueLine(ctx: Ctx, t: Task): Pair<String, Boolean>? = TaskLists.dueLine(t, ctx.now, ctx.use24h)

    private fun taskRow(ctx: Ctx, task: Task, showDefer: Boolean): RemoteViews {
        val c = ctx.context
        val rv = RemoteViews(c.packageName, R.layout.widget_row_task)
        val done = task.isDone

        rv.setImageViewResource(R.id.ring, ringRes(task))
        rv.setContentDescription(R.id.ring_hit, if (done) "Mark ${task.title} not done" else "Complete ${task.title}")
        rv.click(R.id.ring_hit, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE, ctx.widgetId, task.id, arg = if (done) 0 else 1))

        rv.setTextViewText(R.id.title, if (done) {
            SpannableString(task.title).apply { setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        } else task.title)
        textColor(rv, c, R.id.title, if (done) R.color.w_dim else R.color.w_ink)
        rv.click(R.id.body, editIntent(c, task.id))

        val due = dueLine(ctx, task)
        val detail = listOfNotNull(
            due?.first,
            TaskLists.meta(task, ctx.today, skipTime = due != null, use24h = ctx.use24h).ifEmpty { null },
            when (task.priority) { Priority.HIGH -> "High"; Priority.MEDIUM -> "Medium"; else -> null }.takeIf { !done },
        ).joinToString(" · ")
        rv.setViewVisibility(R.id.meta, if (detail.isEmpty()) View.GONE else View.VISIBLE)
        rv.setTextViewText(R.id.meta, detail)
        textColor(rv, c, R.id.meta, when {
            done -> R.color.w_dim
            due?.second == true -> R.color.w_red
            task.priority == Priority.HIGH -> R.color.w_coral
            task.rolloverCount > 0 -> R.color.w_sun
            else -> R.color.w_dim
        })

        if (showDefer && task.status == TaskStatus.ACTIVE) {
            rv.setViewVisibility(R.id.defer, View.VISIBLE)
            rv.setContentDescription(R.id.defer, "Move ${task.title} to tomorrow")
            rv.click(R.id.defer, broadcast(c, TodoWidgetReceiver.ACTION_DEFER, ctx.widgetId, task.id))
        } else {
            rv.setViewVisibility(R.id.defer, View.GONE)
        }
        return rv
    }

    private fun empty(ctx: Ctx, filter: TaskFilter, allDone: Boolean): RemoteViews =
        RemoteViews(ctx.context.packageName, R.layout.widget_row_empty).apply {
            val (title, hint) = when (filter) {
                TaskFilter.TODAY -> if (allDone) "All done for today" to "Nice work" else "All clear" to "Tap + to add a task"
                TaskFilter.UPCOMING -> "Nothing planned" to "Deferred tasks show up here"
                TaskFilter.SOMEDAY -> "No someday ideas" to "Parked tasks wait here"
            }
            setTextViewText(R.id.empty_title, title)
            setTextViewText(R.id.empty_hint, hint)
        }

    // ============================================================== compact (2×2, 3×2)

    private fun compact(ctx: Ctx, size: Size): RemoteViews {
        val c = ctx.context
        val filter = WidgetState.filter(c, ctx.widgetId)
        val rv = RemoteViews(c.packageName, R.layout.widget_compact)
        val list = TaskLists.forFilter(filter, ctx.tasks, ctx.today).filter { !it.isDone }

        rv.setTextViewText(R.id.c_title, filter.title)
        rv.setTextViewText(R.id.c_sub, countLabel(ctx, filter))
        rv.click(R.id.title_box, broadcast(c, TodoWidgetReceiver.ACTION_CYCLE, ctx.widgetId))
        rv.click(R.id.add, addIntent(c, filter))

        rv.removeAllViews(R.id.list)
        // padding 16 + header 40 + gap 4; rows are 40; a "+N more" line is 22.
        val avail = (if (size.heightDp > 0) size.heightDp else 170) - 16 - 40 - 4
        val fit = if (list.size * 40 <= avail) list.size else ((avail - 22) / 40).coerceAtLeast(1)
        if (list.isEmpty()) {
            rv.addView(R.id.list, RemoteViews(c.packageName, R.layout.widget_row_more).apply {
                setTextViewText(R.id.more, "Nothing left today")
            })
        } else {
            val shown = list.take(fit)
            shown.forEach { t ->
                rv.addView(R.id.list, RemoteViews(c.packageName, R.layout.widget_row_compact).apply {
                    setImageViewResource(R.id.ring, ringRes(t))
                    setContentDescription(R.id.ring_hit, "Complete ${t.title}")
                    click(R.id.ring_hit, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE, ctx.widgetId, t.id, arg = 1))
                    setTextViewText(R.id.title, t.title)
                    click(R.id.title, editIntent(c, t.id))
                })
            }
            if (shown.size < list.size) {
                rv.addView(R.id.list, RemoteViews(c.packageName, R.layout.widget_row_more).apply {
                    setTextViewText(R.id.more, "+${list.size - shown.size} more")
                    click(R.id.more, openApp(c))
                })
            }
        }
        return rv
    }

    // ============================================================== next up (4×1, 2×1)

    private fun nextUp(ctx: Ctx): RemoteViews {
        val c = ctx.context
        val rv = RemoteViews(c.packageName, R.layout.widget_nextup)
        val open = TaskLists.openToday(ctx.tasks, ctx.today)
        val next = open.filter { TaskLists.isOverdue(it, ctx.now) || TaskLists.minutesUntilDue(it, ctx.now) != null }
            .minByOrNull { it.dueMinutes!! } ?: open.firstOrNull()
        rv.click(R.id.add, addIntent(c, TaskFilter.TODAY))
        if (next == null) {
            rv.setViewVisibility(R.id.ring_hit, View.INVISIBLE)
            rv.setTextViewText(R.id.label, "All clear")
            rv.setTextViewText(R.id.title, "Nothing left today")
            rv.click(R.id.body, openApp(c))
        } else {
            rv.setViewVisibility(R.id.ring_hit, View.VISIBLE)
            rv.setImageViewResource(R.id.ring, ringRes(next))
            rv.setContentDescription(R.id.ring_hit, "Complete ${next.title}")
            rv.click(R.id.ring_hit, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE, ctx.widgetId, next.id, arg = 1))
            val due = dueLine(ctx, next)
            rv.setTextViewText(R.id.label, if (due != null) due.first.let { if (due.second) it else "Due $it" } else "Next up · ${open.size} left")
            textColor(rv, c, R.id.label, when { due == null -> R.color.w_dim; due.second -> R.color.w_red; else -> R.color.w_coral })
            rv.setTextViewText(R.id.title, next.title)
            rv.click(R.id.body, editIntent(c, next.id))
        }
        return rv
    }

    // ============================================================== helpers

    /** Padding 20 + header 44 + gap 8 + tabs 40, in dp, subtracted from the widget height for the list. */
    private const val FULL_OVERHEAD_DP = 112
    private const val EXTRAS_ROW_DP = 32
    /** Below this width the tabs leave no room for Done and the page arrows beside them. */
    private const val INLINE_EXTRAS_DP = 345

    /** The circle's colour says what the row's colour says in the app. */
    private fun ringRes(t: Task): Int = when {
        t.isDone -> R.drawable.wg_ring_done
        t.priority == Priority.HIGH -> R.drawable.wg_ring_high
        t.rolloverCount > 0 -> R.drawable.wg_ring_carried
        else -> R.drawable.wg_ring_none
    }

    private fun textColor(rv: RemoteViews, c: Context, viewId: Int, @ColorRes res: Int) {
        rv.setTextColor(viewId, ContextCompat.getColor(c, res))
    }

    private fun broadcast(c: Context, action: String, widgetId: Int, taskId: Long = -1L, arg: Int = 0): PendingIntent? {
        val intent = Intent(c, TodoWidgetReceiver::class.java)
            .setAction(action)
            // Unique data → a distinct PendingIntent per widget / action / task / argument.
            .setData(Uri.parse("pockettodo://w/$widgetId/$action/$taskId/$arg"))
            .putExtra(TodoWidgetReceiver.EXTRA_WIDGET_ID, widgetId)
            .putExtra(TodoWidgetReceiver.EXTRA_TASK_ID, taskId)
            .putExtra(TodoWidgetReceiver.EXTRA_ARG, arg)
        return PendingIntent.getBroadcast(c, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun activity(c: Context, intent: Intent): PendingIntent? =
        PendingIntent.getActivity(c, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun RemoteViews.click(viewId: Int, pi: PendingIntent?) {
        if (pi != null) setOnClickPendingIntent(viewId, pi)
    }

    private fun editIntent(c: Context, taskId: Long) = activity(
        c,
        Intent(c, TaskEditorActivity::class.java)
            .setData(Uri.parse("pockettodo://task/$taskId"))
            .putExtra(TaskEditorActivity.EXTRA_TASK_ID, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun addIntent(c: Context, filter: TaskFilter) = activity(
        c,
        Intent(c, TaskEditorActivity::class.java)
            .setData(Uri.parse("pockettodo://add/${filter.name}"))
            .putExtra(TaskEditorActivity.EXTRA_DEFAULT_SOMEDAY, filter == TaskFilter.SOMEDAY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun recordIntent(c: Context) = activity(
        c,
        Intent(c, RecordIdeaActivity::class.java)
            .setData(Uri.parse("pockettodo://record"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun openApp(c: Context) = activity(
        c,
        Intent(c, MainActivity::class.java).setData(Uri.parse("pockettodo://app")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
