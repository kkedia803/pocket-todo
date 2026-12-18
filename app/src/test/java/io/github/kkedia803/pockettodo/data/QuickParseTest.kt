package io.github.kkedia803.pockettodo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuickParseTest {
    private val today = LocalDate.of(2026, 11, 22) // Sunday

    @Test fun fullSentence() {
        val r = QuickParse.parse("Pay electricity bill tomorrow 6pm !high", today)
        assertEquals("Pay electricity bill", r.title)
        assertEquals(today.plusDays(1), r.date)
        assertEquals(18 * 60, r.dueMinutes)
        assertEquals(Priority.HIGH, r.priority)
    }

    @Test fun times() {
        assertEquals(6 * 60 + 30, QuickParse.parseTime("6:30am"))
        assertEquals(12 * 60, QuickParse.parseTime("12pm"))
        assertEquals(0, QuickParse.parseTime("12am"))
        assertEquals(18 * 60 + 45, QuickParse.parseTime("18:45"))
        assertNull(QuickParse.parseTime("25:00"))
        assertNull(QuickParse.parseTime("13pm"))
        assertEquals(15 * 60, QuickParse.parse("Call mom at 3", today).dueMinutes)
        assertEquals(9 * 60 + 30, QuickParse.parse("Standup at 9:30am", today).dueMinutes)
    }

    @Test fun weekdaysAndRepeat() {
        val r = QuickParse.parse("Gym friday every week", today)
        assertEquals("Gym", r.title)
        assertEquals(LocalDate.of(2026, 11, 27), r.date)
        assertEquals(Recurrence.WEEKLY, r.recurrence)
        assertEquals(LocalDate.of(2026, 11, 29), QuickParse.parse("Plan sunday", today).date) // next Sunday, not today
    }

    @Test fun plainTitleIsUntouched() {
        val r = QuickParse.parse("Buy sun cream", today)
        assertEquals("Buy sun cream", r.title)
        assertFalse(r.hasAnything)
    }

    @Test fun somedayAndShortPriority() {
        val r = QuickParse.parse("Learn piano someday !", today)
        assertEquals("Learn piano", r.title)
        assertTrue(r.someday)
        assertEquals(Priority.LOW, r.priority)
    }

    @Test fun onlyKeywordsKeepsOriginalTitle() {
        assertEquals("tomorrow", QuickParse.parse("tomorrow", today).title)
    }
}
