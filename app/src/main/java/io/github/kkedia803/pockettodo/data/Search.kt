package io.github.kkedia803.pockettodo.data

import java.time.LocalDate

/** Finding tasks and ideas by their words. Pure, unit-tested. Attachment names are not searched. */
object Search {

    data class Results(
        /** Today's first, then upcoming, then Someday. */
        val open: List<Task> = emptyList(),
        /** Most recently finished first. */
        val done: List<Task> = emptyList(),
        /** Newest first. */
        val ideas: List<Idea> = emptyList(),
    ) {
        val isEmpty get() = open.isEmpty() && done.isEmpty() && ideas.isEmpty()
    }

    fun words(query: String): List<String> = query.split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** True when every word appears in at least one of [fields], ignoring case. No words match nothing. */
    fun matches(words: List<String>, vararg fields: String): Boolean =
        words.isNotEmpty() && words.all { word -> fields.any { it.contains(word, ignoreCase = true) } }

    fun find(query: String, tasks: List<Task>, ideas: List<Idea>, today: LocalDate): Results {
        val words = words(query)
        if (words.isEmpty()) return Results()
        val found = tasks.filter { matches(words, it.title, it.notes) }
        return Results(
            open = TaskLists.openToday(found, today) + TaskLists.upcoming(found, today) + TaskLists.someday(found),
            done = TaskLists.done(found),
            ideas = ideas.filter { matches(words, it.text) }.sortedByDescending { it.createdAt },
        )
    }
}
