package io.github.kkedia803.pockettodo.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** A span of days shown in the History heatmap. */
data class HistoryPeriod(val label: String, val start: LocalDate, val end: LocalDate) {
    fun contains(day: LocalDate) = !day.isBefore(start) && !day.isAfter(end)
}

/** Headline numbers for a period. */
data class HistorySummary(
    val completed: Int,
    val activeDays: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val busiestDay: LocalDate?,
    val busiestCount: Int,
)

/**
 * Pure maths for the History screen (unit-tested): completions per day, GitHub-style shade
 * levels, streaks and the week-column grid.
 */
object History {

    /** Completed tasks per day (epoch day → count). */
    fun countsByDay(tasks: List<Task>): Map<Long, Int> =
        tasks.asSequence().filter { it.isDone && it.completedOn != null }.groupingBy { it.completedOn!! }.eachCount()

    /** "Past year" plus every calendar year that has completions, newest first. */
    fun periods(counts: Map<Long, Int>, today: LocalDate): List<HistoryPeriod> {
        val years = counts.keys.map { LocalDate.ofEpochDay(it).year }.distinct().sortedDescending()
        return listOf(HistoryPeriod("Past year", today.minusDays(364), today)) +
            (years + today.year).distinct().sortedDescending().map { y ->
                HistoryPeriod(y.toString(), LocalDate.of(y, 1, 1), minOf(LocalDate.of(y, 12, 31), today))
            }
    }

    /**
     * Cut-offs for shade levels 1–3 (level 4 is above the last), from the quartiles of the
     * non-zero days, like GitHub: it adapts to how much you do, so light and heavy users both
     * get a readable map.
     */
    fun thresholds(nonZero: List<Int>): IntArray {
        if (nonZero.isEmpty()) return intArrayOf(1, 1, 1)
        val s = nonZero.sorted()
        fun q(p: Double) = s[((s.size - 1) * p).toInt()]
        return intArrayOf(q(0.25), q(0.5), q(0.75))
    }

    /** 0 = nothing, 1–4 = lighter → stronger. */
    fun level(count: Int, cut: IntArray): Int = when {
        count <= 0 -> 0
        count <= cut[0] -> 1
        count <= cut[1] -> 2
        count <= cut[2] -> 3
        else -> 4
    }

    fun summary(counts: Map<Long, Int>, period: HistoryPeriod, today: LocalDate): HistorySummary {
        val inPeriod = counts.filterKeys { period.contains(LocalDate.ofEpochDay(it)) }
        val busiest = inPeriod.maxWithOrNull(compareBy<Map.Entry<Long, Int>> { it.value }.thenBy { it.key })
        return HistorySummary(
            completed = inPeriod.values.sum(),
            activeDays = inPeriod.count { it.value > 0 },
            currentStreak = currentStreak(counts.keys, today),
            bestStreak = bestStreak(inPeriod.keys),
            busiestDay = busiest?.key?.let(LocalDate::ofEpochDay),
            busiestCount = busiest?.value ?: 0,
        )
    }

    /** Consecutive days with at least one completion, ending today (or yesterday, if today is still empty). */
    fun currentStreak(days: Set<Long>, today: LocalDate): Int {
        var d = today.toEpochDay()
        if (d !in days) d -= 1
        var n = 0
        while (d in days) { n++; d-- }
        return n
    }

    fun bestStreak(days: Set<Long>): Int {
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in days.sorted()) {
            run = if (d == prev + 1) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    /**
     * Week columns covering [period], Monday first. Each column has 7 cells; days outside the
     * period are null (shown empty) so the grid stays rectangular.
     */
    fun weeks(period: HistoryPeriod): List<List<LocalDate?>> {
        val first = period.start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val out = mutableListOf<List<LocalDate?>>()
        var monday = first
        while (!monday.isAfter(period.end)) {
            out += (0L until 7L).map { i -> monday.plusDays(i).takeIf { period.contains(it) } }
            monday = monday.plusWeeks(1)
        }
        return out
    }

    /** Completed tasks grouped by completion day, newest day first, latest completion first. */
    fun byDay(tasks: List<Task>): List<Pair<LocalDate, List<Task>>> =
        tasks.filter { it.isDone && it.completedOn != null }
            .groupBy { it.completedOn!! }
            .toSortedMap(compareByDescending { it })
            .map { (d, list) -> LocalDate.ofEpochDay(d) to list.sortedByDescending { it.completedAt ?: 0 } }
}
