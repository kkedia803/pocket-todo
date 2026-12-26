package io.github.kkedia803.pockettodo.data

import io.github.kkedia803.pockettodo.backup.BackupData
import io.github.kkedia803.pockettodo.backup.BackupFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate

class CustomRepeatTest {
    private val monday = LocalDate.of(2026, 12, 14)

    @Test fun everyNDaysWeeksAndMonths() {
        assertEquals(monday.plusDays(3), Recurrence.every(3, RepeatUnit.DAY).next(monday))
        assertEquals(monday.plusWeeks(2), Recurrence.every(2, RepeatUnit.WEEK).next(monday))
        val quarterly = Recurrence.every(3, RepeatUnit.MONTH)
        val end = LocalDate.of(2026, 11, 30)
        assertEquals(LocalDate.of(2027, 2, 28), quarterly.next(end, 31))
        assertEquals(LocalDate.of(2027, 5, 31), quarterly.next(LocalDate.of(2027, 2, 28), 31))
    }

    @Test fun chosenWeekdaysStepThroughTheWeek() {
        val repeat = Recurrence.on(listOf(THURSDAY, TUESDAY))
        assertEquals(monday.plusDays(1), repeat.next(monday))
        assertEquals(monday.plusDays(3), repeat.next(monday.plusDays(1)))
        assertEquals(monday.plusDays(8), repeat.next(monday.plusDays(3)))
        assertEquals("Every Tue, Thu", repeat.label)
    }

    @Test fun codesRoundTripAndOldOnesStillRead() {
        val custom = listOf(Recurrence.every(2, RepeatUnit.WEEK), Recurrence.on(listOf(MONDAY, THURSDAY)))
        (Recurrence.presets + custom).forEach { assertEquals(it, Recurrence.parse(it.code)) }
        assertEquals(Recurrence.WEEKLY, Recurrence.parse("WEEKLY"))
        assertEquals(Recurrence.NONE, Recurrence.parse("ON:"))
        assertEquals(Recurrence.NONE, Recurrence.parse("DAY:0"))
    }

    @Test fun aBackupKeepsACustomRepeat() {
        val task = Task(id = 1, title = "Gym", recurrence = Recurrence.on(listOf(TUESDAY, THURSDAY)))
        val json = BackupFormat.encode(BackupData(listOf(task), emptyList(), emptyList()))
        assertEquals(task.recurrence, BackupFormat.decode(json).tasks.single().recurrence)
    }

    @Test fun quickAddUnderstandsThem() {
        fun parse(text: String) = QuickParse.parse(text, monday)
        assertEquals(Recurrence.every(2, RepeatUnit.WEEK), parse("water plants every 2 weeks").recurrence)
        assertEquals(Recurrence.every(2, RepeatUnit.DAY), parse("run every other day").recurrence)
        val gym = parse("gym every tue and thu 7pm")
        assertEquals("gym", gym.title)
        assertEquals(Recurrence.on(listOf(TUESDAY, THURSDAY)), gym.recurrence)
        assertEquals(monday.plusDays(1), gym.date)
        assertEquals(monday, parse("standup every mon, thu").date)
        assertEquals("call mum and dad", parse("call mum and dad every sun").title)
        assertNull(parse("read every chapter").recurrence)
    }
}
