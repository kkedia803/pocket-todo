package io.github.kkedia803.pockettodo.device

import android.app.NotificationManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import io.github.kkedia803.pockettodo.backup.BackupManager
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Recurrence
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TodoDatabase
import io.github.kkedia803.pockettodo.notify.EventKind
import io.github.kkedia803.pockettodo.notify.Notifier
import io.github.kkedia803.pockettodo.notify.ReminderEvent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** A posted reminder leaves the shade once its task changes so that it no longer applies. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StaleReminderTest {
    @get:Rule val fresh = FreshApp()

    private val repo get() = TaskRepository.get(app)
    private val dao get() = TodoDatabase.get(app).taskDao()
    private val manager get() = app.getSystemService(NotificationManager::class.java)
    private val today get() = LocalDate.now()

    private suspend fun add(title: String = "Call the bank", recurrence: Recurrence = Recurrence.NONE): Long =
        repo.add(title, today, recurrence = recurrence, dueMinutes = 18 * 60, reminderMinutes = 30)

    private suspend fun remind(id: Long, kind: EventKind = EventKind.REMINDER) {
        Notifier.post(app, ReminderEvent(System.currentTimeMillis(), kind, id), repo.getAll())
        assertNotNull("posted", shown(id))
    }

    private fun shown(id: Long) = shadowOf(manager).getNotification(Notifier.taskNotificationId(id))

    /** Posts a reminder for a new task, applies [change] and says whether the reminder is still there. */
    private fun survives(recurrence: Recurrence = Recurrence.NONE, change: suspend (Long) -> Unit): Boolean = runBlocking {
        val id = add(recurrence = recurrence)
        remind(id)
        change(id)
        shown(id) != null
    }

    private fun assertRemoved(recurrence: Recurrence = Recurrence.NONE, change: suspend (Long) -> Unit) =
        org.junit.Assert.assertFalse("reminder should be gone", survives(recurrence, change))

    private fun assertKept(change: suspend (Long) -> Unit) =
        org.junit.Assert.assertTrue("reminder should stay", survives(change = change))

    private suspend fun edit(id: Long, title: String = "Call the bank", notes: String = "", priority: Int = Priority.NONE,
                             due: Int? = 18 * 60, reminder: Int? = 30) =
        repo.updateDetails(id, title, notes, priority, Recurrence.NONE, due, reminder)

    @Test fun tickedOffInTheApp() = assertRemoved { repo.toggleDone(it) }

    @Test fun tickedOffOnTheWidget() = assertRemoved { repo.setDone(it, true) }

    @Test fun markedDoneYesterday() = assertRemoved { repo.markDoneYesterday(it) }

    @Test fun aRepeatingTaskTickedOff() = assertRemoved(Recurrence.DAILY) { repo.toggleDone(it) }

    @Test fun movedToTomorrow() = assertRemoved { repo.deferToTomorrow(it) }

    @Test fun rescheduled() = assertRemoved { repo.deferTo(it, today.plusDays(5)) }

    @Test fun parkedInSomeday() = assertRemoved { repo.makeInactive(it) }

    @Test fun deleted() = assertRemoved { repo.delete(it) }

    @Test fun dueTimeChanged() = assertRemoved { edit(it, due = 19 * 60) }

    @Test fun dueTimeRemoved() = assertRemoved { edit(it, due = null, reminder = null) }

    @Test fun snoozed() = assertRemoved { repo.snooze(it, 15) }

    @Test fun movedAllToTomorrow() = assertRemoved { repo.moveAllOpenToTomorrow() }

    @Test fun titleNotesPriorityAndReminderEditsLeaveIt() = assertKept {
        edit(it, title = "Call the bank about the card", notes = "Branch opens at 9", priority = Priority.HIGH, reminder = 60)
    }

    @Test fun anotherTaskChangingLeavesIt() = assertKept { repo.toggleDone(add("Something else")) }

    @Test fun aRedrawWithNothingChangedLeavesIt() = assertKept { repo.rolloverAndRefresh() }

    @Test fun theSnoozedReminderItselfStaysThroughUnrelatedEdits() = runBlocking {
        val id = add()
        repo.snooze(id, 15)
        remind(id, EventKind.SNOOZE)
        edit(id, title = "Call the bank today")
        assertNotNull(shown(id))
        repo.snooze(id, 60)
        assertNull(shown(id))
    }

    @Test fun carryingOverToTheNextDayLeavesItButMovingItThenRemovesIt() = runBlocking {
        val id = add()
        remind(id, EventKind.DUE)
        repo.rollover(today.plusDays(1))
        repo.onChanged()
        assertNotNull("still waiting to be done", shown(id))
        repo.deferTo(id, today.plusDays(3))
        assertNull(shown(id))
    }

    @Test fun clearingCompletedTasksRemovesALeftOverReminder() = runBlocking {
        val id = add()
        remind(id)
        dao.update(dao.getById(id)!!.copy(status = io.github.kkedia803.pockettodo.data.TaskStatus.DONE))
        repo.clearCompleted()
        assertNull(shown(id))
    }

    @Test fun restoringABackupKeepsRemindersThatStillFitAndRemovesTheRest() = runBlocking {
        val kept = add("In the backup")
        val zip = Uri.fromFile(File(app.cacheDir, "stale.zip"))
        BackupManager.get(app).backupTo(zip)
        val gone = add("Added afterwards")
        remind(kept)
        remind(gone)

        BackupManager.get(app).restore(zip)

        assertNotNull(shown(kept))
        assertNull(shown(gone))
    }

    @Test fun aDifferentTaskUnderTheSameIdDoesNotKeepTheOldReminder() = runBlocking {
        val id = add()
        remind(id)
        dao.update(dao.getById(id)!!.let { it.copy(title = "From a backup", createdAt = it.createdAt - 1) })
        repo.onChanged()
        assertNull(shown(id))
    }

    @Test fun aReminderFromAnOlderVersionGoesWhenItsTaskIsDone() = runBlocking {
        val id = add()
        Notifier.createChannels(app)
        manager.notify(Notifier.taskNotificationId(id),
            NotificationCompat.Builder(app, Notifier.CHANNEL_REMINDERS).setContentTitle("Call the bank").build())
        repo.onChanged()
        assertNotNull(shown(id))
        repo.toggleDone(id)
        assertNull(shown(id))
    }

    @Test fun theMorningAndEveningSummariesStay() = runBlocking {
        val id = add()
        Notifier.post(app, ReminderEvent(System.currentTimeMillis(), EventKind.MORNING), repo.getAll())
        Notifier.post(app, ReminderEvent(System.currentTimeMillis(), EventKind.EVENING), repo.getAll())
        repo.toggleDone(id)
        assertNotNull(shadowOf(manager).getNotification(1))
        assertNotNull(shadowOf(manager).getNotification(2))
    }
}
