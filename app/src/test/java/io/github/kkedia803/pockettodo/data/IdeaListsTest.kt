package io.github.kkedia803.pockettodo.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class IdeaListsTest {
    private val today = LocalDate.of(2026, 11, 27)
    private fun at(day: LocalDate, h: Int) = day.atTime(h, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test fun durationFormat() {
        assertEquals("0:00", IdeaLists.duration(0))
        assertEquals("0:07", IdeaLists.duration(6_600))
        assertEquals("1:42", IdeaLists.duration(102_000))
        assertEquals("12:05", IdeaLists.duration(725_000))
    }

    @Test fun groupedByDayNewestFirst() {
        val ideas = listOf(
            Idea(id = 1, text = "old", createdAt = at(LocalDate.of(2026, 11, 20), 9)),
            Idea(id = 2, text = "yesterday", createdAt = at(today.minusDays(1), 22)),
            Idea(id = 3, text = "morning", createdAt = at(today, 8)),
            Idea(id = 4, audioFile = "a.m4a", durationMs = 5000, createdAt = at(today, 21)),
        )
        val groups = IdeaLists.byDay(ideas, today, ZoneOffset.UTC)
        assertEquals(listOf("TODAY", "YESTERDAY", "FRI, 20 NOV"), groups.map { it.first })
        assertEquals(listOf(4L, 3L), groups[0].second.map { it.id })
    }
}
