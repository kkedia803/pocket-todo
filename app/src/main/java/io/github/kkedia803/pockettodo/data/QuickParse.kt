package io.github.kkedia803.pockettodo.data

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Understands a few shortcuts typed into quick add:
 *  - dates: today, tonight, tomorrow/tmrw/tmr, mon…sun / monday…sunday, next week, someday
 *  - times: 6pm, 6:30pm, 18:30, at 9, at 9am
 *  - priority: !high !med !low, !3 !2 !1, !!! !! !
 *  - repeat: daily, every day, weekdays, weekly, every week, monthly, every month,
 *    every 2 weeks, every other day, every monday, every tue and thu
 * Matched words are removed from the title.
 */
object QuickParse {

    data class Result(
        val title: String,
        val date: LocalDate? = null,
        val someday: Boolean = false,
        val dueMinutes: Int? = null,
        val priority: Int? = null,
        val recurrence: Recurrence? = null,
    ) {
        val hasAnything get() = date != null || someday || dueMinutes != null || priority != null || recurrence != null
    }

    private val days = mapOf(
        "mon" to DayOfWeek.MONDAY, "monday" to DayOfWeek.MONDAY,
        "tue" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY, "tuesday" to DayOfWeek.TUESDAY,
        "wed" to DayOfWeek.WEDNESDAY, "wednesday" to DayOfWeek.WEDNESDAY,
        "thu" to DayOfWeek.THURSDAY, "thur" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY, "thursday" to DayOfWeek.THURSDAY,
        "fri" to DayOfWeek.FRIDAY, "friday" to DayOfWeek.FRIDAY,
        // No "sat"/"sun" short forms: too easy to hit in normal titles ("buy sun cream").
        "saturday" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY,
    )

    /** Short forms that are only safe straight after "every". */
    private val daysAfterEvery = days + mapOf("sat" to DayOfWeek.SATURDAY, "sun" to DayOfWeek.SUNDAY)
    private val units = mapOf(
        "day" to RepeatUnit.DAY, "days" to RepeatUnit.DAY, "week" to RepeatUnit.WEEK, "weeks" to RepeatUnit.WEEK,
        "month" to RepeatUnit.MONTH, "months" to RepeatUnit.MONTH,
    )

    /** "every 3 weeks", "every other day", "every tue and thu". Returns the repeat and how many words it took. */
    private fun parseEvery(words: List<String>, at: Int): Pair<Recurrence, Int>? {
        fun word(i: Int) = words.getOrNull(i)?.lowercase()?.trimEnd(',', '.')
        val first = word(at + 1) ?: return null
        units[first]?.let { return Recurrence.every(1, it) to 2 }
        if (first == "weekday") return Recurrence.WEEKDAYS to 2
        val count = if (first == "other") 2 else first.toIntOrNull()
        if (count != null) {
            val unit = units[word(at + 2)] ?: return null
            return if (count in 1..Recurrence.MAX_EVERY) Recurrence.every(count, unit) to 3 else null
        }
        val chosen = mutableListOf<DayOfWeek>()
        var i = at + 1
        while (true) {
            val joined = word(i) == "and" || word(i) == "&"
            val found = word(if (joined) i + 1 else i)?.split(',')?.map { daysAfterEvery[it] } ?: break
            if (found.any { it == null } || (joined && chosen.isEmpty())) break
            chosen += found.filterNotNull()
            i += if (joined) 2 else 1
        }
        return if (chosen.isEmpty()) null else Recurrence.on(chosen) to (i - at)
    }

    private val ampm = Regex("""(?i)^(\d{1,2})(?::(\d{2}))?\s*(am|pm)$""")
    private val h24 = Regex("""^(\d{1,2}):(\d{2})$""")

    fun parse(input: String, today: LocalDate): Result {
        val words = input.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        val keep = BooleanArray(words.size) { true }
        var date: LocalDate? = null
        var someday = false
        var minutes: Int? = null
        var priority: Int? = null
        var recurrence: Recurrence? = null
        var startOnChosenDay = false

        var i = 0
        while (i < words.size) {
            val w = words[i].lowercase().trimEnd(',', '.')
            val next = words.getOrNull(i + 1)?.lowercase()?.trimEnd(',', '.')
            fun consume(n: Int = 1) { for (k in i until i + n) keep[k] = false }

            when {
                w == "today" -> { date = today; consume() }
                w == "tonight" -> { date = today; if (minutes == null) minutes = 20 * 60; consume() }
                w == "tomorrow" || w == "tmrw" || w == "tmr" -> { date = today.plusDays(1); consume() }
                w == "someday" -> { someday = true; consume() }
                w == "next" && next == "week" -> { date = today.plusWeeks(1); consume(2); i++ }
                w in days && (i > 0 || words.size > 1) -> {
                    // Next occurrence strictly after today ("fri" on a Friday = next Friday).
                    val target = days.getValue(w)
                    var d = today.plusDays(1)
                    while (d.dayOfWeek != target) d = d.plusDays(1)
                    date = d; consume()
                }
                w == "daily" -> { recurrence = Recurrence.DAILY; consume() }
                w == "weekdays" -> { recurrence = Recurrence.WEEKDAYS; consume() }
                w == "weekly" -> { recurrence = Recurrence.WEEKLY; consume() }
                w == "monthly" -> { recurrence = Recurrence.MONTHLY; consume() }
                w == "every" && parseEvery(words, i) != null -> {
                    val (repeat, used) = parseEvery(words, i)!!
                    recurrence = repeat
                    if (repeat.days.isNotEmpty() && repeat != Recurrence.WEEKDAYS) startOnChosenDay = true
                    consume(used); i += used - 1
                }
                w.startsWith("!") -> {
                    val p = when (w) {
                        "!high", "!h", "!3", "!!!", "!p1" -> Priority.HIGH
                        "!med", "!medium", "!m", "!2", "!!", "!p2" -> Priority.MEDIUM
                        "!low", "!l", "!1", "!", "!p3" -> Priority.LOW
                        else -> null
                    }
                    if (p != null) { priority = p; consume() }
                }
                w == "at" && next != null && parseTime(next) != null -> {
                    minutes = parseTime(next); consume(2); i++
                }
                w == "at" && next != null && next.toIntOrNull() in 1..23 -> {
                    // "at 9" → 9:00, "at 3" → assume PM for 1–6
                    val h = next.toInt()
                    minutes = (if (h in 1..6) h + 12 else h) * 60; consume(2); i++
                }
                parseTime(w) != null -> { minutes = parseTime(w); consume() }
            }
            i++
        }

        // "every tue" with no date starts on the next Tuesday, which may be today.
        if (startOnChosenDay && date == null && !someday) date = recurrence?.next(today.minusDays(1))

        val title = words.filterIndexed { idx, _ -> keep[idx] }.joinToString(" ").trim()
        return Result(
            // Never return an empty title: if everything was a keyword, keep the original text.
            title = title.ifEmpty { input.trim() },
            date = date,
            someday = someday,
            dueMinutes = minutes,
            priority = priority,
            recurrence = recurrence,
        )
    }

    /** "6pm" → 1080, "6:30am" → 390, "18:30" → 1110, otherwise null. */
    fun parseTime(token: String): Int? {
        ampm.matchEntire(token)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].ifEmpty { "0" }.toInt()
            if (h !in 1..12 || min !in 0..59) return null
            val pm = m.groupValues[3].equals("pm", ignoreCase = true)
            val hour = (h % 12) + if (pm) 12 else 0
            return hour * 60 + min
        }
        h24.matchEntire(token)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            if (h !in 0..23 || min !in 0..59) return null
            return h * 60 + min
        }
        return null
    }
}
