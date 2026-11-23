package com.todowidget.widget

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
import com.todowidget.R
import com.todowidget.data.Priority
import com.todowidget.data.Task
import com.todowidget.data.TaskFilter
import com.todowidget.data.TaskLists
import com.todowidget.data.TaskStatus
import com.todowidget.ui.MainActivity
import com.todowidget.ui.TaskEditorActivity
import java.time.LocalDate

/**
 * Builds plain RemoteViews for one widget. Everything here is synchronous and cheap
 * (no bitmaps, no Compose, no WorkManager), so a tap → redraw takes a few milliseconds.
 */
object WidgetRenderer {

    class Size(val widthDp: Int, val heightDp: Int)

    private class Ctx(
        val context: Context,
        val widgetId: Int,
        val tasks: List<Task>,
        val today: LocalDate = LocalDate.now(),
        val now: Long = System.currentTimeMillis(),
        val use24h: Boolean = DateFormat.is24HourFormat(context),
    )

    fun render(context: Context, widgetId: Int, tasks: List<Task>, size: Size): RemoteViews {
        val ctx = Ctx(context, widgetId, tasks)
        val style = WidgetState.style(context)
        val rv = when {
            size.heightDp in 1 until 110 -> nextUp(ctx)
            size.widthDp in 1 until 250 -> compact(ctx, size)
            else -> full(ctx, size)
        }
        rv.setInt(R.id.root, "setBackgroundResource", style.background)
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
        val (done, total) = TaskLists.progress(ctx.tasks, ctx.today)
        rv.setTextViewText(R.id.day, ctx.today.dayOfMonth.toString())
        rv.setTextViewText(R.id.weekday, TaskLists.weekdayName(ctx.today))
        rv.setTextViewText(R.id.subtitle, when (filter) {
            TaskFilter.TODAY -> if (total == 0) "Nothing planned" else "$done of $total done"
            TaskFilter.UPCOMING -> "${TaskLists.upcoming(ctx.tasks, ctx.today).size} planned"
            TaskFilter.SOMEDAY -> "${TaskLists.someday(ctx.tasks).size} parked"
        })
        if (filter == TaskFilter.TODAY && total > 0) {
            val pct = done * 100 / total
            rv.setViewVisibility(R.id.progress_box, View.VISIBLE)
            rv.setImageViewResource(R.id.progress_arc, progressRes(pct))
            rv.setTextViewText(R.id.progress_pct, "$pct%")
            rv.setContentDescription(R.id.progress_box, "$done of $total done")
        } else {
            rv.setViewVisibility(R.id.progress_box, View.GONE)
        }
        rv.click(R.id.add, addIntent(c, filter))
        rv.click(R.id.header_open, openApp(c))

        // Tabs
        val openCount = TaskLists.openToday(ctx.tasks, ctx.today).size
        tab(rv, c, id, R.id.tab_today, if (openCount > 0) "Today · $openCount" else "Today", TaskFilter.TODAY, filter)
        tab(rv, c, id, R.id.tab_upcoming, "Upcoming", TaskFilter.UPCOMING, filter)
        tab(rv, c, id, R.id.tab_someday, "Someday", TaskFilter.SOMEDAY, filter)

        // List, one page
        val items = WidgetPaging.items(ctx.tasks, filter, ctx.today, showDone)
        val budget = size.heightDp.takeIf { it > 0 }?.minus(FULL_OVERHEAD_DP) ?: 260
        val pages = WidgetPaging.paginate(items, budget.coerceAtLeast(WidgetPaging.ROW_DP), size.widthDp.takeIf { it > 0 } ?: 320) {
            extras(ctx, it)
        }
        val page = WidgetState.page(c, id).coerceIn(0, (pages.size - 1).coerceAtLeast(0))

        rv.removeAllViews(R.id.list)
        if (pages.isEmpty()) {
            rv.addView(R.id.list, empty(c, filter, TaskLists.doneToday(ctx.tasks, ctx.today).isNotEmpty()))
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
        val doneCount = if (filter == TaskFilter.TODAY) TaskLists.doneToday(ctx.tasks, ctx.today).size else 0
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
            rv.setInt(R.id.prev, "setImageAlpha", if (page > 0) 255 else 70)
            rv.setInt(R.id.next, "setImageAlpha", if (page < pages.size - 1) 255 else 70)
            rv.click(R.id.prev, broadcast(c, TodoWidgetReceiver.ACTION_PAGE, id, arg = -1))
            rv.click(R.id.next, broadcast(c, TodoWidgetReceiver.ACTION_PAGE, id, arg = 1))
        }
        return rv
    }

    private fun tab(rv: RemoteViews, c: Context, id: Int, viewId: Int, label: String, f: TaskFilter, selected: TaskFilter) {
        val sel = f == selected
        rv.setTextViewText(viewId, if (sel) bold(label) else label)
        rv.setInt(viewId, "setBackgroundResource", if (sel) R.drawable.wg_seg_sel else 0)
        textColor(rv, c, viewId, if (sel) R.color.w_glass_on else R.color.w_glass_on_variant)
        rv.click(viewId, broadcast(c, TodoWidgetReceiver.ACTION_SET_FILTER, id, arg = f.ordinal))
    }

    /** Mirrors taskRow(): whether the row shows a chip and/or a meta line (for paging). */
    private fun extras(ctx: Ctx, t: Task): WidgetPaging.Extras {
        val chip = !t.isDone && t.dueMinutes != null && (isDueSoon(ctx, t) || TaskLists.isOverdue(t, ctx.now))
        val meta = TaskLists.meta(t, ctx.today, skipTime = chip).isNotEmpty()
        return WidgetPaging.Extras(meta = meta, chip = chip)
    }

    private fun isDueSoon(ctx: Ctx, t: Task) = TaskLists.minutesUntilDue(t, ctx.now) != null

    private fun taskRow(ctx: Ctx, task: Task, divider: Boolean, showDefer: Boolean): RemoteViews {
        val c = ctx.context
        val rv = RemoteViews(c.packageName, R.layout.widget_row_task)
        val done = task.isDone
        rv.setViewVisibility(R.id.divider, if (divider) View.VISIBLE else View.GONE)

        rv.setImageViewResource(R.id.ring, ringRes(task))
        rv.setContentDescription(R.id.ring_hit, if (done) "Mark ${task.title} not done" else "Complete ${task.title}")
        rv.click(R.id.ring_hit, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE, ctx.widgetId, task.id))

        rv.setTextViewText(R.id.title, when {
            done -> SpannableString(task.title).apply { setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            task.priority == Priority.HIGH -> bold(task.title)
            else -> task.title
        })
        textColor(rv, c, R.id.title, if (done) R.color.w_glass_on_variant else R.color.w_glass_on)
        rv.click(R.id.body, editIntent(c, task.id))

        val overdue = !done && TaskLists.isOverdue(task, ctx.now)
        val soon = !done && isDueSoon(ctx, task)
        if ((overdue || soon) && task.dueMinutes != null) {
            rv.setViewVisibility(R.id.chip, View.VISIBLE)
            rv.setTextViewText(R.id.chip, (if (overdue) "Overdue · " else "Due soon · ") + TaskLists.timeLabel(task.dueMinutes, ctx.use24h))
            rv.setInt(R.id.chip, "setBackgroundResource", if (overdue) R.drawable.wg_chip_overdue else R.drawable.wg_chip_soon)
            textColor(rv, c, R.id.chip, if (overdue) R.color.w_warn_text else R.color.w_soon_text)
        } else {
            rv.setViewVisibility(R.id.chip, View.GONE)
        }
        val meta = TaskLists.meta(task, ctx.today, skipTime = overdue || soon, use24h = ctx.use24h)
        if (meta.isNotEmpty()) {
            rv.setViewVisibility(R.id.meta, View.VISIBLE)
            rv.setTextViewText(R.id.meta, meta)
            textColor(rv, c, R.id.meta, if (!done && task.rolloverCount > 0) R.color.w_warn_text else R.color.w_glass_on_variant)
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

    private fun empty(c: Context, filter: TaskFilter, allDone: Boolean): RemoteViews =
        RemoteViews(c.packageName, R.layout.widget_row_empty).apply {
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
        val (done, total) = TaskLists.progress(ctx.tasks, ctx.today)

        rv.setTextViewText(R.id.c_title, filter.title)
        rv.setTextViewText(R.id.c_sub, if (filter == TaskFilter.TODAY) "$done of $total" else "${list.size} tasks")
        rv.click(R.id.title_box, broadcast(c, TodoWidgetReceiver.ACTION_CYCLE, ctx.widgetId))
        rv.click(R.id.add, addIntent(c, filter))

        rv.removeAllViews(R.id.list)
        // padding 24 + header 36 + gap 8; rows are 34 + 5 spacing; a "+N more" line is 18.
        val avail = (if (size.heightDp > 0) size.heightDp else 170) - 24 - 36 - 8
        val fit = if (list.size * 39 <= avail) list.size else ((avail - 18) / 39).coerceAtLeast(1)
        if (list.isEmpty()) {
            rv.addView(R.id.list, RemoteViews(c.packageName, R.layout.widget_row_more).apply {
                setTextViewText(R.id.more, "All clear")
            })
        } else {
            val shown = list.take(fit)
            shown.forEach { t ->
                rv.addView(R.id.list, RemoteViews(c.packageName, R.layout.widget_row_compact).apply {
                    setImageViewResource(R.id.ring, ringRes(t))
                    setContentDescription(R.id.ring_hit, "Complete ${t.title}")
                    click(R.id.ring_hit, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE, ctx.widgetId, t.id))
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
            rv.setTextViewText(R.id.label, "ALL CLEAR")
            rv.setTextViewText(R.id.title, "Nothing left today")
            rv.click(R.id.body, openApp(c))
        } else {
            rv.setViewVisibility(R.id.ring_hit, View.VISIBLE)
            rv.setImageViewResource(R.id.ring, ringRes(next))
            rv.setContentDescription(R.id.ring_hit, "Complete ${next.title}")
            rv.click(R.id.ring_hit, broadcast(c, TodoWidgetReceiver.ACTION_TOGGLE, ctx.widgetId, next.id))
            val time = next.dueMinutes?.let { " · " + TaskLists.timeLabel(it, ctx.use24h) } ?: ""
            rv.setTextViewText(R.id.label, "NEXT UP · ${open.size} LEFT$time".uppercase())
            rv.setTextViewText(R.id.title, next.title)
            rv.click(R.id.body, editIntent(c, next.id))
        }
        return rv
    }

    // ============================================================== helpers

    /** Header + tabs + paddings + footer, in dp, subtracted from the widget height for the list. */
    private const val FULL_OVERHEAD_DP = 166

    private fun ringRes(t: Task): Int = when {
        t.isDone -> R.drawable.wg_ring_done
        t.priority == Priority.HIGH -> R.drawable.wg_ring_high
        t.priority == Priority.MEDIUM -> R.drawable.wg_ring_medium
        t.priority == Priority.LOW -> R.drawable.wg_ring_low
        else -> R.drawable.wg_ring_none
    }

    private val progressDrawables = intArrayOf(
        R.drawable.wg_progress_00, R.drawable.wg_progress_01, R.drawable.wg_progress_02, R.drawable.wg_progress_03,
        R.drawable.wg_progress_04, R.drawable.wg_progress_05, R.drawable.wg_progress_06, R.drawable.wg_progress_07,
        R.drawable.wg_progress_08, R.drawable.wg_progress_09, R.drawable.wg_progress_10, R.drawable.wg_progress_11,
        R.drawable.wg_progress_12, R.drawable.wg_progress_13, R.drawable.wg_progress_14, R.drawable.wg_progress_15,
        R.drawable.wg_progress_16, R.drawable.wg_progress_17, R.drawable.wg_progress_18, R.drawable.wg_progress_19,
        R.drawable.wg_progress_20,
    )

    private fun progressRes(pct: Int): Int = progressDrawables[((pct + 2) / 5).coerceIn(0, 20)]

    private fun bold(s: String): CharSequence =
        SpannableString(s).apply { setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }

    /** Colour from a resource, resolved by the launcher on Android 12+ so day/night switches instantly. */
    private fun textColor(rv: RemoteViews, c: Context, viewId: Int, @ColorRes res: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rv.setColorStateList(viewId, "setTextColor", res)
        else rv.setTextColor(viewId, ContextCompat.getColor(c, res))
    }

    private fun broadcast(c: Context, action: String, widgetId: Int, taskId: Long = -1L, arg: Int = 0): PendingIntent? {
        val intent = Intent(c, TodoWidgetReceiver::class.java)
            .setAction(action)
            // Unique data → a distinct PendingIntent per widget / action / task / argument.
            .setData(Uri.parse("todowidget://w/$widgetId/$action/$taskId/$arg"))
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
            .setData(Uri.parse("todowidget://task/$taskId"))
            .putExtra(TaskEditorActivity.EXTRA_TASK_ID, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun addIntent(c: Context, filter: TaskFilter) = activity(
        c,
        Intent(c, TaskEditorActivity::class.java)
            .setData(Uri.parse("todowidget://add/${filter.name}"))
            .putExtra(TaskEditorActivity.EXTRA_DEFAULT_SOMEDAY, filter == TaskFilter.SOMEDAY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun openApp(c: Context) = activity(
        c,
        Intent(c, MainActivity::class.java).setData(Uri.parse("todowidget://app")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
