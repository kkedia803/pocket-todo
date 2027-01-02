package io.github.kkedia803.pockettodo.device

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertFalse
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import io.github.kkedia803.pockettodo.backup.BackupFormat
import io.github.kkedia803.pockettodo.backup.BackupManager
import io.github.kkedia803.pockettodo.backup.BackupWorker
import io.github.kkedia803.pockettodo.backup.RestoreState
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.notify.Notifier
import io.github.kkedia803.pockettodo.notify.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundTest {
    @get:Rule val fresh = FreshApp()

    private val repo get() = TaskRepository.get(app)
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val state get() = app.getSharedPreferences("reminder_state", Context.MODE_PRIVATE)

    /** A task due a few minutes ago, as if its alarm had been delayed and never run. */
    private fun overdueAlarm(): Long = runBlocking {
        val now = System.currentTimeMillis()
        val due = LocalTime.now().minusMinutes(5)
        val id = repo.add("Call the bank", LocalDate.now(), dueMinutes = due.hour * 60 + due.minute)
        val dao = io.github.kkedia803.pockettodo.data.TodoDatabase.get(app).taskDao()
        dao.update(dao.getById(id)!!.copy(createdAt = now - 3_600_000))
        state.edit().putLong("last_check", now - 3_600_000).putLong("armed_at", now - 6 * 60_000).commit()
        id
    }

    @Test fun replanningPostsTheReminderAnOverdueAlarmOwed() = runBlocking {
        org.junit.Assume.assumeTrue("needs a due time earlier today", LocalTime.now().isAfter(LocalTime.of(0, 10)))
        val id = overdueAlarm()
        ReminderScheduler.reschedule(app, repo.getAll())
        assertNotNull(notifications.getNotification(Notifier.taskNotificationId(id)))
    }

    @Test fun replanningDoesNotAnnounceATaskJustCreatedWithAPastTime() = runBlocking {
        org.junit.Assume.assumeTrue("needs a due time earlier today", LocalTime.now().isAfter(LocalTime.of(0, 10)))
        val now = System.currentTimeMillis()
        state.edit().putLong("last_check", now - 3_600_000).putLong("armed_at", now - 6 * 60_000).commit()
        val due = LocalTime.now().minusMinutes(5)
        val id = repo.add("Typed just now", LocalDate.now(), dueMinutes = due.hour * 60 + due.minute)
        assertNull(notifications.getNotification(Notifier.taskNotificationId(id)))
    }

    private fun worker(vararg input: Pair<String, Any>) =
        TestListenableWorkerBuilder<BackupWorker>(app).setInputData(workDataOf(*input)).build()

    @Test fun manualBackupRunsAsABackgroundJob() = runBlocking {
        repo.add("Keep me", LocalDate.now())
        val target = File(app.cacheDir, "manual.zip")
        val result = worker("uri" to Uri.fromFile(target).toString()).doWork()
        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(1, target.inputStream().use { BackupFormat.verify(it) }.tasks)
    }

    @Test fun failedManualBackupSaysSo() = runBlocking {
        val result = worker("uri" to Uri.fromFile(File(app.cacheDir, "no/such/folder.zip")).toString()).doWork()
        assertTrue(result is ListenableWorker.Result.Failure)
        assertNotNull((result as ListenableWorker.Result.Failure).outputData.getString("error"))
    }

    @Test fun aStoppedManualBackupIsNotStartedAgainAndSaysWhy() = runBlocking {
        repo.add("Keep me", LocalDate.now())
        val uri = Uri.parse("content://test/stopped.zip")
        var job: Job? = null
        var writes = 0
        // Android stopping the job, as its first bytes reach the destination.
        val out = object : ByteArrayOutputStream() {
            override fun write(b: ByteArray, off: Int, len: Int) { writes++; job?.cancel(); super.write(b, off, len) }
        }
        shadowOf(app.contentResolver).registerOutputStream(uri, out)
        shadowOf(app.contentResolver).registerInputStreamSupplier(uri) { out.toByteArray().inputStream() }
        job = launch(Dispatchers.IO, start = CoroutineStart.LAZY) { worker("uri" to uri.toString()).doWork() }
        job.start()
        job.join()
        val writtenBeforeTheStop = writes

        val second = worker("uri" to uri.toString()).doWork()

        assertTrue(second.toString(), second is ListenableWorker.Result.Failure)
        val error = (second as ListenableWorker.Result.Failure).outputData.getString("error").orEmpty()
        assertTrue(error, error.startsWith("Android stopped the backup"))
        assertEquals("nothing more written", writtenBeforeTheStop, writes)
    }

    /** A second attempt also follows the app being killed, which says nothing about why this one failed. */
    @Test fun aRetryThatFailsForAnotherReasonSaysThatReason() = runBlocking {
        val gone = Uri.fromFile(File(app.cacheDir, "no/such/folder.zip")).toString()
        val retry = TestListenableWorkerBuilder<BackupWorker>(app).setInputData(workDataOf("uri" to gone)).setRunAttemptCount(1).build()
        val error = (retry.doWork() as ListenableWorker.Result.Failure).outputData.getString("error").orEmpty()
        assertFalse(error, error.startsWith("Android stopped"))
    }

    @Test fun restoreFinishesWithoutAnyScreenWatching() = runBlocking {
        repo.add("In the backup", LocalDate.now())
        val zip = Uri.fromFile(File(app.cacheDir, "restore.zip"))
        val manager = BackupManager.get(app)
        manager.backupTo(zip)
        repo.add("Added afterwards", LocalDate.now())

        manager.startRestore(zip)
        val end = withTimeout(10_000) { manager.restoreState.first { it !is RestoreState.Running } }

        assertTrue(end.toString(), end is RestoreState.Done)
        assertEquals(listOf("In the backup"), repo.getAll().map { it.title })
        assertNotNull("undo copy", manager.lastSafetyCopy())
    }

    @Test fun overdueDailyBackupRunsWhenTheAppIsOpened() {
        val tree = DocumentsContract.buildTreeDocumentUri("com.example.docs", "root")
        app.getSharedPreferences("backup_settings", Context.MODE_PRIVATE).edit().putString("folder", tree.toString()).commit()
        BackupManager.get(app).catchUpAutoBackup()
        val queued = androidx.work.WorkManager.getInstance(app).getWorkInfosForUniqueWork("auto-backup-now").get()
        assertEquals(1, queued.size)
    }
}
