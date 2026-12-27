package io.github.kkedia803.pockettodo.data

import io.github.kkedia803.pockettodo.widget.WItem
import io.github.kkedia803.pockettodo.widget.WidgetPaging
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WidgetPagingTest {
    private val today = LocalDate.of(2026, 11, 23)
    private val d = today.toEpochDay()
    private val row = WidgetPaging.ROW_DP

    @Test fun everythingFitsOnOnePage() {
        val items = (1..4L).map { WItem.Row(Task(id = it, title = "T$it", date = d)) }
        assertEquals(1, WidgetPaging.paginate(items, budgetDp = 4 * row).size)
    }

    @Test fun overflowGoesToTheNextPage() {
        val items = (1..5L).map { WItem.Row(Task(id = it, title = "T$it", date = d)) }
        assertEquals(listOf(3, 2), WidgetPaging.paginate(items, budgetDp = 3 * row).map { it.size })
    }

    @Test fun largeTextMakesRowsTaller() {
        assertEquals(row, WidgetPaging.rowDp(1f))
        assertTrue(WidgetPaging.rowDp(1.5f) > row)
    }

    @Test fun sectionHeaderIsNeverLeftAloneAtPageEnd() {
        val items = listOf(
            WItem.Row(Task(id = 1, title = "a", date = d + 1)),
            WItem.Section("WEDNESDAY"),
            WItem.Row(Task(id = 2, title = "b", date = d + 2)),
        )
        // Room for the first row + the header, but not the row under it.
        val pages = WidgetPaging.paginate(items, budgetDp = row + WidgetPaging.SECTION_DP + 10)
        assertEquals(2, pages.size)
        assertTrue(pages[1][0] is WItem.Section)
    }

    @Test fun upcomingIsGroupedByDay() {
        val tasks = listOf(Task(id = 1, title = "a", date = d + 1), Task(id = 2, title = "b", date = d + 1), Task(id = 3, title = "c", date = d + 3))
        val items = WidgetPaging.items(tasks, TaskFilter.UPCOMING, today, showDone = false)
        assertEquals(5, items.size)
        assertTrue(items[0] is WItem.Section && items[3] is WItem.Section)
    }
}
