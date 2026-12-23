package io.github.kkedia803.pockettodo.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    /** The old behaviour drifted: 31 Jan → 28 Feb → 28 Mar → 28 Apr for ever. */
    @Test fun monthlyOnThe31stKeepsItsDay() {
        var date = d(2027, 1, 31)
        val seen = mutableListOf<LocalDate>()
        repeat(5) { date = Recurrence.MONTHLY.next(date, anchorDay = 31); seen += date }
        assertEquals(listOf(d(2027, 2, 28), d(2027, 3, 31), d(2027, 4, 30), d(2027, 5, 31), d(2027, 6, 30)), seen)
    }

    @Test fun leapYearFebruary() {
        assertEquals(d(2028, 2, 29), Recurrence.MONTHLY.next(d(2028, 1, 31), anchorDay = 31))
        assertEquals(d(2028, 3, 29), Recurrence.MONTHLY.next(d(2028, 2, 29), anchorDay = 29))
        assertEquals(d(2029, 2, 28), Recurrence.MONTHLY.next(d(2029, 1, 29), anchorDay = 29))
    }

    @Test fun withoutAnAnchorItUsesTheStartDay() {
        assertEquals(d(2027, 2, 15), Recurrence.MONTHLY.next(d(2027, 1, 15)))
        assertEquals(d(2027, 2, 28), Recurrence.MONTHLY.next(d(2027, 1, 31)))
    }

    @Test fun yearEndRollsOver() {
        assertEquals(d(2027, 1, 31), Recurrence.MONTHLY.next(d(2026, 12, 31), anchorDay = 31))
        assertEquals(d(2027, 1, 15), Recurrence.MONTHLY.next(d(2026, 12, 15)))
    }

    /** Completing the 31 Jan rent on 3 Feb: the next one is the 28th of Feb (still ahead), not 3 Mar. */
    @Test fun lateCompletionStillLandsOnTheNextScheduledDay() {
        assertEquals(d(2027, 2, 28), Recurrence.MONTHLY.next(d(2027, 2, 3), anchorDay = 31))
        // Done on 20 Jan for a task dated 15 Jan: next is 15 Feb.
        assertEquals(d(2027, 2, 15), Recurrence.MONTHLY.next(d(2027, 1, 20), anchorDay = 15))
    }

    @Test fun otherRepeatsAreUnchanged() {
        assertEquals(d(2027, 1, 2), Recurrence.DAILY.next(d(2027, 1, 1)))
        assertEquals(d(2027, 1, 8), Recurrence.WEEKLY.next(d(2027, 1, 1)))
        assertEquals(d(2027, 1, 4), Recurrence.WEEKDAYS.next(d(2027, 1, 1))) // Fri → Mon
        assertEquals(d(2027, 1, 1), Recurrence.NONE.next(d(2027, 1, 1)))
    }

    @Test fun firstMonthlyCompletionAfterRolloverUsesTheOriginalDay() {
        val original = Task(title = "Rent", date = d(2027, 1, 31).toEpochDay(), recurrence = Recurrence.MONTHLY)
        val carried = original.copy(date = d(2027, 2, 3).toEpochDay(), rolloverCount = 3)
        assertEquals(31, carried.monthlyAnchor)
        assertEquals(d(2027, 2, 28), carried.recurrence.next(carried.localDate!!, carried.monthlyAnchor))
        assertEquals(31, carried.copy(anchorDay = 31, rolloverCount = 0).monthlyAnchor)
    }
}
