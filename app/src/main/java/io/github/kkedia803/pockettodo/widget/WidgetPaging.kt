package io.github.kkedia803.pockettodo.widget

import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskFilter
import io.github.kkedia803.pockettodo.data.TaskLists
import java.time.LocalDate

/** One line in the widget list. */
sealed interface WItem {
    data class Section(val label: String) : WItem
    data class Row(val task: Task, val divider: Boolean = false) : WItem
}

/**
 * Pure list building + paging (unit-tested). The widget shows one page at a time instead of a
 * scrolling list: every row then gets its own direct click actions (a scrolling collection only
 * allows one shared click template, which is what made taps slow before).
 */
object WidgetPaging {
    const val SECTION_DP = 32
    const val ROW_DP = 56          // minimum row height (ring touch target)
    private const val PAD_DP = 16  // body padding top + bottom
    private const val LINE_DP = 22 // one line of 16sp title
    private const val META_DP = 19 // 13sp meta line incl. margin
    private const val CHIP_DP = 19 // due-soon / overdue line incl. margin
    private const val DIVIDER_DP = 1

    /** What a row shows besides its title. */
    data class Extras(val meta: Boolean, val chip: Boolean)

    fun items(tasks: List<Task>, filter: TaskFilter, today: LocalDate, showDone: Boolean): List<WItem> = when (filter) {
        TaskFilter.TODAY -> TaskLists.openToday(tasks, today).map { WItem.Row(it) } +
            (if (showDone) TaskLists.doneToday(tasks, today).map { WItem.Row(it) } else emptyList())
        TaskFilter.UPCOMING -> buildList {
            var last: Long? = null
            TaskLists.upcoming(tasks, today).forEach { t ->
                if (t.date != last) add(WItem.Section(TaskLists.sectionLabel(t.localDate!!, today)))
                add(WItem.Row(t)); last = t.date
            }
        }
        TaskFilter.SOMEDAY -> TaskLists.someday(tasks).map { WItem.Row(it) }
    }

    /** Estimated height of a row in dp. Errs on the tall side so the last row is never clipped. */
    fun heightOf(item: WItem, widthDp: Int, extras: (Task) -> Extras): Int = when (item) {
        is WItem.Section -> SECTION_DP
        is WItem.Row -> {
            val charsPerLine = ((widthDp - 120) / 7.6).toInt().coerceAtLeast(12)
            val lines = if (item.task.title.length > charsPerLine) 2 else 1
            val e = extras(item.task)
            val content = PAD_DP + lines * LINE_DP + (if (e.meta) META_DP else 0) + (if (e.chip) CHIP_DP else 0)
            maxOf(ROW_DP, content) + DIVIDER_DP
        }
    }

    /**
     * Splits [items] into pages that fit [budgetDp]. A section header never ends a page on its own,
     * and dividers are recomputed so the first row of a page / after a header has none.
     */
    fun paginate(items: List<WItem>, budgetDp: Int, widthDp: Int, extras: (Task) -> Extras): List<List<WItem>> {
        if (items.isEmpty()) return emptyList()
        val pages = mutableListOf<MutableList<WItem>>()
        var current = mutableListOf<WItem>()
        var used = 0
        for ((i, item) in items.withIndex()) {
            var h = heightOf(item, widthDp, extras)
            // Keep a header together with the row after it.
            if (item is WItem.Section) items.getOrNull(i + 1)?.let { h += heightOf(it, widthDp, extras) }
            if (current.isNotEmpty() && used + h > budgetDp) {
                pages += current; current = mutableListOf(); used = 0
            }
            current += item
            used += heightOf(item, widthDp, extras)
        }
        if (current.isNotEmpty()) pages += current
        return pages.map { page ->
            page.mapIndexed { i, item ->
                if (item is WItem.Row) item.copy(divider = i > 0 && page[i - 1] is WItem.Row) else item
            }
        }
    }
}
