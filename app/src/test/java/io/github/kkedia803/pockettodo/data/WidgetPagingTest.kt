package io.github.kkedia803.pockettodo.data

import io.github.kkedia803.pockettodo.widget.WItem
import io.github.kkedia803.pockettodo.widget.WidgetPaging
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WidgetPagingTest {
    private val today = LocalDate.of(2026, 11, 23)
    private val d = today.toEpochDay()
    private val plain = { _: Task -> WidgetPaging.Extras(meta = false, chip = false) }

    @Test fun everythingFitsOnOnePage() {
        val items = (1..4L).map { WItem.Row(Task(id = it, title = "T$it", date = d)) }
        val pages = WidgetPaging.paginate(items, budgetDp = 4 * 57, widthDp = 360, extras = plain)
        assertEquals(1, pages.size)
    }

    @Test fun overflowGoesToNextPageAndDividersReset() {
        val items = (1..5L).map { WItem.Row(Task(id = it, title = "T$it", date = d)) }
        val pages = WidgetPaging.paginate(items, budgetDp = 3 * 57, widthDp = 360, extras = plain)
        assertEquals(listOf(3, 2), pages.map { it.size })
        assertFalse((pages[1][0] as WItem.Row).divider)
        assertTrue((pages[1][1] as WItem.Row).divider)
    }

    @Test fun sectionHeaderIsNeverLeftAloneAtPageEnd() {
        val items = listOf(
            WItem.Row(Task(id = 1, title = "a", date = d + 1)),
            WItem.Section("WEDNESDAY"),
            WItem.Row(Task(id = 2, title = "b", date = d + 2)),
        )
        // Room for the first row + the header, but not the row under it.
        val pages = WidgetPaging.paginate(items, budgetDp = 57 + 32 + 10, widthDp = 360, extras = plain)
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
