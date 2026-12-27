package io.github.kkedia803.pockettodo.widget

import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskFilter
import io.github.kkedia803.pockettodo.data.TaskLists
import java.time.LocalDate

/** One line in the widget list. */
sealed interface WItem {
    data class Section(val label: String) : WItem
    data class Row(val task: Task) : WItem
}

/**
 * Pure list building + paging (unit-tested). The widget shows one page at a time instead of a
 * scrolling list: every row then gets its own direct click actions (a scrolling collection only
 * allows one shared click template, which is what made taps slow before).
 */
object WidgetPaging {
    const val SECTION_DP = 26
    const val ROW_DP = 52          // 48dp row (the circle's touch target) + 4dp gap

    /** Rows hold one title line and one detail line, so only large text makes them taller. */
    fun rowDp(fontScale: Float): Int = maxOf(ROW_DP, kotlin.math.ceil(fontScale * 36).toInt() + 16)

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

    /** Splits [items] into pages that fit [budgetDp]. A section header never ends a page on its own. */
    fun paginate(items: List<WItem>, budgetDp: Int, rowDp: Int = ROW_DP): List<List<WItem>> {
        if (items.isEmpty()) return emptyList()
        fun height(item: WItem) = if (item is WItem.Section) SECTION_DP else rowDp
        val pages = mutableListOf<MutableList<WItem>>()
        var current = mutableListOf<WItem>()
        var used = 0
        for ((i, item) in items.withIndex()) {
            // Keep a header together with the row after it.
            val needed = height(item) + if (item is WItem.Section) items.getOrNull(i + 1)?.let(::height) ?: 0 else 0
            if (current.isNotEmpty() && used + needed > budgetDp) {
                pages += current; current = mutableListOf(); used = 0
            }
            current += item
            used += height(item)
        }
        if (current.isNotEmpty()) pages += current
        return pages
    }
}
