package io.github.kkedia803.pockettodo.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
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
import java.time.format.DateTimeFormatter

/**
 * Builds plain RemoteViews for one widget. Everything here is synchronous and cheap
 * (no bitmaps, no Compose, no WorkManager), so a tap → redraw takes a few milliseconds.
 *
 * Look: a solid surface in the system's colours (Material You on Android 12+), neutral text,
 * and colour only where it means something: red/amber ring = priority, amber text = due soon,
 * red text = overdue or carried over. All colours are resources, so dark mode and the wallpaper
 * theme apply without any redraw from us.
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

    private val shortDate = DateTimeFormatter.ofPattern("EEE d MMM")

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

        // Header
        val open = TaskLists.openToday(ctx.tasks, ctx.today)
        val doneToday = TaskLists.doneToday(ctx.tasks, ctx.today)
        rv.setTextViewText(R.id.title, filter.title)
        rv.setTextViewText(R.id.subtitle, when (filter) {
            TaskFilter.TODAY -> ctx.today.format(shortDate) + " · " + when {
                open.isNotEmpty() -> "${open.size} left"
                doneToday.isNotEmpty() -> "all done"
                else -> "nothing planned"
            }
            TaskFilter.UPCOMING -> "${TaskLists.upcoming(ctx.tasks, ctx.today).size} planned"
            TaskFilter.SOMEDAY -> "${TaskLists.someday(ctx.tasks).size} parked"
        })
        rv.click(R.id.add, addIntent(c, filter))
        rv.click(R.id.header_open, openApp(c))

        // Tabs
        tab(rv, ctx, R.id.tab_today, "Today", TaskFilter.TODAY, filter)
        tab(rv, ctx, R.id.tab_upcoming, "Upcoming", TaskFilter.UPCOMING, filter)
        tab(rv, ctx, R.id.tab_someday, "Someday", TaskFilter.SOMEDAY, filter)

        // List, one page
        val items = WidgetPaging.items(ctx.tasks, filter, ctx.today, showDone)
        val budget = size.heightDp.takeIf { it > 0 }?.minus(FULL_OVERHEAD_DP) ?: 260
        val pages = WidgetPaging.paginate(items, budget.coerceAtLeast(WidgetPaging.ROW_DP), size.widthDp.takeIf { it > 0 } ?: 320) {
            extras(ctx, it)
        }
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
                    is WItem.Row -> taskRow(ctx, item.task, item.divider, showDefer = filter == TaskFilter.TODAY)
                })
            }
        }

        // Footer: "Completed · n" and pager
        val doneCount = if (filter == TaskFilter.TODAY) doneToday.size else 0
        val showCompleted = doneCount > 0
        val showPager = pages.size > 1
        rv.setViewVisibility(R.id.footer, if (showCompleted || showPager) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.completed, if (showCompleted) View.VISIBLE else View.INVISIBLE)
        if (showCompleted) {
            rv.setTextViewText(R.id.completed_text, "Completed · $doneCount")
            rv.setImageViewResource(R.id.completed_icon, if (showDone) R.drawable.wg_chevron_up else R.drawable.wg_chevron_down)
            rv.click(R.id.completed, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE_COMPLETED, id))
        }
        rv.setViewVisibility(R.id.pager, if (showPager) View.VISIBLE else View.GONE)
        if (showPager) {
            rv.setTextViewText(R.id.page, "${page + 1} / ${pages.size}")
            rv.setInt(R.id.prev, "setImageAlpha", if (page > 0) 255 else 90)
            rv.setInt(R.id.next, "setImageAlpha", if (page < pages.size - 1) 255 else 90)
            rv.click(R.id.prev, broadcast(c, TodoWidgetReceiver.ACTION_PAGE, id, arg = -1))
            rv.click(R.id.next, broadcast(c, TodoWidgetReceiver.ACTION_PAGE, id, arg = 1))
        }
        return rv
    }

    /** Selected tab: bold, ink, accent underline. Others: plain dim text. */
    private fun tab(rv: RemoteViews, ctx: Ctx, viewId: Int, label: String, f: TaskFilter, selected: TaskFilter) {
        val sel = f == selected
        rv.setTextViewText(viewId, if (sel) bold(label) else label)
        rv.setInt(viewId, "setBackgroundResource", if (sel) R.drawable.wg_tab_selected else 0)
        textColor(rv, ctx.context, viewId, if (sel) R.color.c_ink else R.color.c_dim)
        rv.click(viewId, broadcast(ctx.context, TodoWidgetReceiver.ACTION_SET_FILTER, ctx.widgetId, arg = f.ordinal))
    }

    /** Mirrors taskRow(): whether the row shows a due line and/or a meta line (for paging). */
    private fun extras(ctx: Ctx, t: Task): WidgetPaging.Extras {
        val chip = dueLine(ctx, t) != null
        val meta = TaskLists.meta(t, ctx.today, skipTime = chip).isNotEmpty()
        return WidgetPaging.Extras(meta = meta, chip = chip)
    }

    private fun dueLine(ctx: Ctx, t: Task): Pair<String, Boolean>? = TaskLists.dueLine(t, ctx.now, ctx.use24h)

    private fun taskRow(ctx: Ctx, task: Task, divider: Boolean, showDefer: Boolean): RemoteViews {
        val c = ctx.context
        val rv = RemoteViews(c.packageName, R.layout.widget_row_task)
        val done = task.isDone
        rv.setViewVisibility(R.id.divider, if (divider) View.VISIBLE else View.GONE)

        rv.setImageViewResource(R.id.ring, ringRes(task))
        rv.setContentDescription(R.id.ring_hit, if (done) "Mark ${task.title} not done" else "Complete ${task.title}")
        rv.click(R.id.ring_hit, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE, ctx.widgetId, task.id, arg = if (done) 0 else 1))

        rv.setTextViewText(R.id.title, when {
            done -> SpannableString(task.title).apply { setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            task.priority == Priority.HIGH -> bold(task.title)
            else -> task.title
        })
        textColor(rv, c, R.id.title, if (done) R.color.c_dim else R.color.c_ink)
        rv.click(R.id.body, editIntent(c, task.id))

        val due = dueLine(ctx, task)
        if (due != null) {
            val (text, overdue) = due
            rv.setViewVisibility(R.id.chip, View.VISIBLE)
            rv.setTextViewText(R.id.chip, text)
            rv.setTextViewCompoundDrawablesRelative(R.id.chip, if (overdue) R.drawable.wg_clock_overdue else R.drawable.wg_clock_due, 0, 0, 0)
            textColor(rv, c, R.id.chip, if (overdue) R.color.c_red else R.color.c_amber)
        } else {
            rv.setViewVisibility(R.id.chip, View.GONE)
        }
        val meta = TaskLists.meta(task, ctx.today, skipTime = due != null, use24h = ctx.use24h)
        if (meta.isNotEmpty()) {
            rv.setViewVisibility(R.id.meta, View.VISIBLE)
            rv.setTextViewText(R.id.meta, meta)
            val late = !done && task.rolloverCount > 0
            textColor(rv, c, R.id.meta, if (late) R.color.c_red else R.color.c_dim)
            if (late) rv.setTextViewText(R.id.meta, bold(meta))
        } else {
            rv.setViewVisibility(R.id.meta, View.GONE)
        }

        if (showDefer && task.status == TaskStatus.ACTIVE) {
            rv.setViewVisibility(R.id.defer, View.VISIBLE)
            rv.setContentDescription(R.id.defer, "Move ${task.title} to tomorrow")
            rv.click(R.id.defer, broadcast(c, TodoWidgetReceiver.ACTION_DEFER, ctx.widgetId, task.id))
        } else {
            rv.setViewVisibility(R.id.defer, View.INVISIBLE)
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
        val open = TaskLists.openToday(ctx.tasks, ctx.today)

        rv.setTextViewText(R.id.c_title, filter.title)
        rv.setTextViewText(R.id.c_sub, when {
            filter != TaskFilter.TODAY -> "${list.size} tasks"
            open.isNotEmpty() -> "${open.size} left"
            else -> "All done"
        })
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
                    setTextViewText(R.id.title, if (t.priority == Priority.HIGH) bold(t.title) else t.title)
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
            textColor(rv, c, R.id.label, when { due == null -> R.color.c_dim; due.second -> R.color.c_red; else -> R.color.c_amber })
            rv.setTextViewText(R.id.title, next.title)
            rv.click(R.id.body, editIntent(c, next.id))
        }
        return rv
    }

    // ============================================================== helpers

    /** Header 48 + tabs 40 + hairline 1 + footer 44 + paddings 18, in dp, subtracted from the widget height for the list. */
    private const val FULL_OVERHEAD_DP = 151

    /** Ring colour/thickness = priority (high red, medium amber, otherwise neutral); a filled tick when done. */
    private fun ringRes(t: Task): Int = when {
        t.isDone -> R.drawable.wg_ring_done
        t.priority == Priority.HIGH -> R.drawable.wg_ring_high
        t.priority == Priority.MEDIUM -> R.drawable.wg_ring_medium
        else -> R.drawable.wg_ring_none
    }

    private fun bold(s: String): CharSequence =
        SpannableString(s).apply { setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }

    /** Colour from a resource; on Android 12+ the launcher resolves it, so day/night switches instantly. */
    private fun textColor(rv: RemoteViews, c: Context, viewId: Int, @ColorRes res: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rv.setColorStateList(viewId, "setTextColor", res)
        else rv.setTextColor(viewId, ContextCompat.getColor(c, res))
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
