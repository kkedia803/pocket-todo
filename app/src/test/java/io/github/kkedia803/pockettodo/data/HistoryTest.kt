package io.github.kkedia803.pockettodo.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HistoryTest {
    private val today = LocalDate.of(2026, 12, 8) // Tuesday
    private val d = today.toEpochDay()
    private fun done(id: Long, day: Long) = Task(id = id, title = "t$id", status = TaskStatus.DONE, completedOn = day, completedAt = day * 1000 + id)

    @Test fun countsOnlyCompleted() {
        val tasks = listOf(done(1, d), done(2, d), done(3, d - 1), Task(id = 4, title = "open", date = d))
        assertEquals(mapOf(d to 2, d - 1 to 1), History.countsByDay(tasks))
    }

    @Test fun quartileLevelsAdaptToTheUser() {
        val cut = History.thresholds(listOf(1, 2, 3, 4, 5, 6, 7, 8))
        assertArrayEquals(intArrayOf(2, 4, 6), cut)
        assertEquals(0, History.level(0, cut))
        assertEquals(1, History.level(2, cut))
        assertEquals(2, History.level(3, cut))
        assertEquals(3, History.level(6, cut))
        assertEquals(4, History.level(20, cut))
        // No activity at all: everything stays empty.
        assertEquals(0, History.level(0, History.thresholds(emptyList())))
    }

    @Test fun streaks() {
        val days = setOf(d, d - 1, d - 2, d - 10, d - 11, d - 12, d - 13)
        assertEquals(3, History.currentStreak(days, today))
        // Today still empty: yesterday's run still counts.
        assertEquals(2, History.currentStreak(setOf(d - 1, d - 2), today))
        assertEquals(0, History.currentStreak(setOf(d - 3), today))
        assertEquals(4, History.bestStreak(days))
    }

    @Test fun summaryForPeriod() {
        val counts = mapOf(d to 3, d - 1 to 5, d - 400 to 9)
        val year = History.periods(counts, today).first()
        val s = History.summary(counts, year, today)
        assertEquals(8, s.completed)
        assertEquals(2, s.activeDays)
        assertEquals(today.minusDays(1), s.busiestDay)
        assertEquals(5, s.busiestCount)
    }

    @Test fun periodsIncludeEachYearWithData() {
        val counts = mapOf(LocalDate.of(2025, 3, 1).toEpochDay() to 1)
        assertEquals(listOf("Past year", "2026", "2025"), History.periods(counts, today).map { it.label })
        assertEquals(today, History.periods(counts, today)[1].end) // current year stops at today
    }

    @Test fun weeksAreMondayColumnsWithBlanksOutsideThePeriod() {
        val p = HistoryPeriod("x", LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 8)) // Wed .. Tue
        val weeks = History.weeks(p)
        assertEquals(2, weeks.size)
        assertTrue(weeks.all { it.size == 7 })
        assertNull(weeks[0][0]) // Mon 30 Nov is outside
        assertEquals(DayOfWeek.WEDNESDAY, weeks[0][2]!!.dayOfWeek)
        assertEquals(LocalDate.of(2026, 12, 8), weeks[1][1])
        assertNull(weeks[1][2])
    }

    @Test fun listIsNewestDayFirst() {
        val groups = History.byDay(listOf(done(1, d - 2), done(2, d), done(3, d)))
        assertEquals(listOf(today, today.minusDays(2)), groups.map { it.first })
        assertEquals(listOf(3L, 2L), groups[0].second.map { it.id })
    }
}
