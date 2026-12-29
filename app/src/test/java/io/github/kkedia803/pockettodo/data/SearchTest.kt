package io.github.kkedia803.pockettodo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SearchTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val d = today.toEpochDay()

    private fun matches(query: String, vararg fields: String) = Search.matches(Search.words(query), *fields)

    @Test fun everyWordMustAppearInAnyOrderAndAnyCase() {
        assertTrue(matches("bank card", "Call the bank about card"))
        assertTrue(matches("CARD Bank", "Call the bank about card"))
        assertTrue(matches("ban ar", "Call the bank about card"))
        assertFalse(matches("bank loan", "Call the bank about card"))
    }

    @Test fun wordsMayBeSplitBetweenTitleAndNotes() {
        assertTrue(matches("bank loan", "Call the bank", "Ask about the LOAN"))
        assertFalse(matches("bankask", "Call the bank", "Ask about the loan"))
    }

    @Test fun extraSpaceIsIgnoredAndABlankQueryMatchesNothing() {
        assertEquals(listOf("bank", "card"), Search.words("  bank \t\n card "))
        assertFalse(matches("", "Call the bank"))
        assertFalse(matches("   ", "Call the bank"))
    }

    @Test fun resultsAreGroupedAndOrdered() {
        val tasks = listOf(
            Task(id = 1, title = "Bank someday", status = TaskStatus.INACTIVE),
            Task(id = 2, title = "Bank next week", date = d + 7),
            Task(id = 3, title = "Bank today", date = d),
            Task(id = 4, title = "Bank done earlier", status = TaskStatus.DONE, completedAt = 1),
            Task(id = 5, title = "Bank done later", status = TaskStatus.DONE, completedAt = 2),
            Task(id = 6, title = "Groceries", date = d),
            Task(id = 7, title = "Errand", notes = "near the bank", date = d, priority = Priority.HIGH),
        )
        val ideas = listOf(Idea(id = 1, text = "A bank idea", createdAt = 1), Idea(id = 2, text = "Newer BANK idea", createdAt = 2),
            Idea(id = 3, audioFile = "a.m4a", createdAt = 3))

        val results = Search.find("bank", tasks, ideas, today)

        assertEquals(listOf(7L, 3L, 2L, 1L), results.open.map { it.id })
        assertEquals(listOf(5L, 4L), results.done.map { it.id })
        assertEquals(listOf(2L, 1L), results.ideas.map { it.id })
    }

    @Test fun nothingToSearchForOrNothingFoundIsEmpty() {
        val tasks = listOf(Task(id = 1, title = "Bank", date = d))
        assertTrue(Search.find(" ", tasks, emptyList(), today).isEmpty)
        assertTrue(Search.find("dentist", tasks, emptyList(), today).isEmpty)
        assertFalse(Search.find("bank", tasks, emptyList(), today).isEmpty)
    }
}
