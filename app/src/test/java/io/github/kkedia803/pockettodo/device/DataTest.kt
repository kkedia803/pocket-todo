package io.github.kkedia803.pockettodo.device

import java.time.DayOfWeek
import android.net.Uri
import io.github.kkedia803.pockettodo.backup.BackupFormat
import io.github.kkedia803.pockettodo.backup.BackupManager
import io.github.kkedia803.pockettodo.data.AppSettings
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.data.Recurrence
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TodoDatabase
import io.github.kkedia803.pockettodo.media.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataTest {
    @get:Rule val fresh = FreshApp()

    private val repo get() = TaskRepository.get(app)
    private val media get() = MediaRepository.get(app)

    @Test fun completingARepeatingTaskFromManyPlacesMakesOneNextOccurrence() = runBlocking {
        val id = repo.add("Stretch", LocalDate.now(), recurrence = Recurrence.DAILY)
        (1..12).map { async(Dispatchers.IO) { repo.markDone(id) } }.awaitAll()
        assertEquals(2, repo.getAll().size)
    }

    /** A backup destination that runs [whileWriting] on another thread the first time data arrives. */
    private fun destination(uri: Uri, whileWriting: suspend () -> Unit): ByteArrayOutputStream {
        val bytes = ByteArrayOutputStream()
        var ran = false
        val out = object : OutputStream() {
            fun hook() {
                if (ran) return
                ran = true
                val done = java.util.concurrent.CountDownLatch(1)
                var failure: Throwable? = null
                Thread {
                    try { runBlocking { whileWriting() } } catch (e: Throwable) { failure = e }
                    done.countDown()
                }.start()
                check(done.await(10, java.util.concurrent.TimeUnit.SECONDS)) { "the app was blocked while the backup was written" }
                failure?.let { throw AssertionError(it) }
            }
            override fun write(b: Int) { hook(); bytes.write(b) }
            override fun write(b: ByteArray, off: Int, len: Int) { hook(); bytes.write(b, off, len) }
        }
        shadowOf(app.contentResolver).registerOutputStream(uri, out)
        shadowOf(app.contentResolver).registerInputStreamSupplier(uri) { bytes.toByteArray().inputStream() }
        return bytes
    }

    @Test fun tasksCanBeSavedAndFilesRemovedWhileABackupIsWritten() = runBlocking {
        val id = repo.add("Before the backup", LocalDate.now())
        val source = java.io.File(app.cacheDir, "note.txt").apply { writeText("keep me") }
        media.attach(listOf(media.import(Uri.fromFile(source))), OwnerType.TASK, id)
        val attachment = TodoDatabase.get(app).attachmentDao().getAll().single()

        val uri = Uri.parse("content://test/backup.zip")
        val bytes = destination(uri) {
            withTimeout(5_000) {
                repo.add("Added during the backup", LocalDate.now())
                media.delete(attachment)
            }
        }
        val manifest = withContext(Dispatchers.IO) { BackupManager.get(app).backupTo(uri) }

        assertEquals(1, manifest.tasks)
        assertEquals(1, manifest.files)
        assertEquals(manifest, BackupFormat.verify(bytes.toByteArray().inputStream()))
        assertEquals(2, repo.getAll().size)
        assertFalse("removed once the backup had read it", media.file(attachment).exists())
    }

    @Test fun theThemeChoiceTravelsWithABackup() = runBlocking {
        val uri = Uri.parse("content://test/theme.zip")
        destination(uri) {}
        AppSettings.setTheme(app, AppSettings.Theme.DARK)
        repo.add("Something to back up", LocalDate.now())
        withContext(Dispatchers.IO) { BackupManager.get(app).backupTo(uri) }

        AppSettings.setTheme(app, AppSettings.Theme.LIGHT)
        BackupManager.get(app).restore(uri)

        assertEquals(AppSettings.Theme.DARK, AppSettings.theme(app))
    }

    @Test fun aCustomRepeatIsStored() = runBlocking {
        val repo = TaskRepository.get(app)
        val repeat = Recurrence.on(listOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY))
        val id = repo.add("Gym", LocalDate.now(), recurrence = repeat)
        assertEquals(repeat, repo.get(id)?.recurrence)
    }

    @Test fun doneYesterdayLeavesTodaysOccurrenceOfAMissedDailyTask() = runBlocking {
        val repo = TaskRepository.get(app)
        val today = LocalDate.now()
        val id = repo.add("Read", today.minusDays(1), recurrence = Recurrence.DAILY)
        repo.rollover(today)

        repo.markDoneYesterday(id)

        val done = repo.get(id)!!
        assertEquals(today.minusDays(1).toEpochDay(), done.completedOn)
        assertEquals(today.toEpochDay(), repo.get(done.spawnedId!!)?.date)
    }

    @Test fun doneYesterdayOnTodaysOwnOccurrenceSchedulesTheOneAfter() = runBlocking {
        val repo = TaskRepository.get(app)
        val today = LocalDate.now()
        val id = repo.add("Stretch", today, recurrence = Recurrence.DAILY)

        repo.markDoneYesterday(id)

        assertEquals(today.plusDays(1).toEpochDay(), repo.get(repo.get(id)!!.spawnedId!!)?.date)
    }
}

