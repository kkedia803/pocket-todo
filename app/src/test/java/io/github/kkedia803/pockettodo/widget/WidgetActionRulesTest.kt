package io.github.kkedia803.pockettodo.widget

import io.github.kkedia803.pockettodo.data.TaskFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetActionRulesTest {
    private val live = setOf(11, 12)
    private fun v(action: String?, widget: Int = 11, task: Long = -1, arg: Int = 0) =
        WidgetActionRules.validate(action, widget, task, arg, live)

    @Test fun validTapsPass() {
        assertEquals(WidgetCall(WidgetActionReceiver.ACTION_TOGGLE, 11, 5, 0), v(WidgetActionReceiver.ACTION_TOGGLE, task = 5))
        assertEquals(WidgetCall(WidgetActionReceiver.ACTION_DEFER, 12, 9, 0), v(WidgetActionReceiver.ACTION_DEFER, 12, 9))
        assertEquals(WidgetCall(WidgetActionReceiver.ACTION_CYCLE, 11, -1, 0), v(WidgetActionReceiver.ACTION_CYCLE))
    }

    @Test fun unknownActionsAndWidgetsAreIgnored() {
        assertNull(v(null))
        assertNull(v("android.intent.action.BOOT_COMPLETED"))
        assertNull(v(WidgetActionReceiver.ACTION_CYCLE, widget = 99)) // not a widget that exists
        assertNull(v(WidgetActionReceiver.ACTION_CYCLE, widget = -1))
    }

    @Test fun dataActionsNeedARealTaskId() {
        assertNull(v(WidgetActionReceiver.ACTION_TOGGLE, task = -1))
        assertNull(v(WidgetActionReceiver.ACTION_TOGGLE, task = 0))
        assertNull(v(WidgetActionReceiver.ACTION_DEFER, task = -7))
    }

    @Test fun argumentsAreKeptInRange() {
        assertEquals(1, v(WidgetActionReceiver.ACTION_PAGE, arg = 500)!!.arg)
        assertEquals(-1, v(WidgetActionReceiver.ACTION_PAGE, arg = -500)!!.arg)
        assertNull(v(WidgetActionReceiver.ACTION_SET_FILTER, arg = TaskFilter.entries.size))
        assertNull(v(WidgetActionReceiver.ACTION_SET_FILTER, arg = -1))
        assertEquals(TaskFilter.SOMEDAY.ordinal, v(WidgetActionReceiver.ACTION_SET_FILTER, arg = TaskFilter.SOMEDAY.ordinal)!!.arg)
    }
}
