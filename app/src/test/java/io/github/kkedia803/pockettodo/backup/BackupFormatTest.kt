package io.github.kkedia803.pockettodo.backup

import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.MediaKind
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.data.Recurrence
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupFormatTest {
    @get:Rule val tmp = TemporaryFolder()

    private val tasks = listOf(
        Task(id = 1, title = "Pay rent", notes = "line 1\nline \"2\"", priority = 3, date = 20000, dueMinutes = 1110, reminderMinutes = 30, createdAt = 5),
        Task(id = 2, title = "Gym", status = TaskStatus.DONE, recurrence = Recurrence.WEEKDAYS, date = 19999, completedOn = 19999, completedAt = 9, spawnedId = 3, createdAt = 6),
        Task(id = 3, title = "Someday 🌱", status = TaskStatus.INACTIVE, createdAt = 7),
    )
    private val ideas = listOf(Idea(id = 4, text = "voice", audioFile = "idea-a.m4a", durationMs = 3200, createdAt = 8))
    private val attachments = listOf(
        Attachment(id = 9, ownerType = OwnerType.TASK, ownerId = 1, kind = MediaKind.IMAGE, fileName = "image-x.jpg",
            mimeType = "image/jpeg", displayName = "Receipt.jpg", sizeBytes = 3, createdAt = 10),
    )
    private val prefs = mapOf("notify_settings" to mapOf<String, Any>("reminders" to true, "morning_min" to 480, "x" to 3L, "f" to 1.5f, "s" to "hi"))

    private fun manifest() = BackupManifest(BackupFormat.FORMAT, 123, 7, 3, 1, 1, 2)

    private fun backup(): ByteArray {
        val src = tmp.newFolder("src")
        val img = File(src, "img").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val voice = File(src, "voice").apply { writeText("audio") }
        return ByteArrayOutputStream().also {
            BackupFormat.write(it, manifest(), BackupData(tasks, ideas, attachments, prefs),
                mapOf("media/images/image-x.jpg" to img, "ideas/idea-a.m4a" to voice))
        }.toByteArray()
    }

    @Test fun roundTripKeepsEverything() {
        val dest = tmp.newFolder("dest")
        val (m, d) = BackupFormat.read(ByteArrayInputStream(backup()), dest)
        assertEquals(manifest(), m)
        assertEquals(tasks, d.tasks)
        assertEquals(ideas, d.ideas)
        assertEquals(attachments, d.attachments)
        assertEquals(prefs, d.prefs)
        assertEquals(listOf<Byte>(1, 2, 3), File(dest, "media/images/image-x.jpg").readBytes().toList())
        assertEquals("audio", File(dest, "ideas/idea-a.m4a").readText())
    }

    @Test fun previewReadsTheManifestOnly() {
        assertEquals(manifest(), BackupFormat.readManifest(ByteArrayInputStream(backup())))
    }

    @Test fun pathsMustStayInOurFolders() {
        assertTrue(BackupFormat.isSafePath("media/videos/video-1.mp4"))
        assertTrue(BackupFormat.isSafePath("ideas/idea-2.m4a"))
        listOf("../evil", "media/../../x", "media/images/../x", "media/images/..", "/etc/passwd", "databases/todo.db",
            "media/images/a/b.jpg", "media/images/.hidden", "shared_prefs/x.xml", "media/images/").forEach {
            assertFalse(it, BackupFormat.isSafePath(it))
        }
    }

    @Test fun hostileEntriesAreSkipped() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry(BackupFormat.MANIFEST)); z.write(BackupFormat.encodeManifest(manifest().copy(format = 1)).toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry(BackupFormat.DATA)); z.write(BackupFormat.encode(BackupData(tasks, ideas, attachments)).toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("files/../../escaped.txt")); z.write(1); z.closeEntry()
                z.putNextEntry(ZipEntry("files/databases/todo.db")); z.write(1); z.closeEntry()
            }
        }.toByteArray()
        val dest = tmp.newFolder("dest")
        BackupFormat.read(ByteArrayInputStream(bytes), dest)
        assertFalse(File(tmp.root, "escaped.txt").exists())
        assertEquals(0, dest.walk().count { it.isFile })
    }

    @Test fun newerFormatIsRefused() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry(BackupFormat.MANIFEST))
                z.write(BackupFormat.encodeManifest(manifest().copy(format = BackupFormat.FORMAT + 1)).toByteArray())
                z.closeEntry()
            }
        }.toByteArray()
        try {
            BackupFormat.readManifest(ByteArrayInputStream(bytes)); fail()
        } catch (e: BackupException) {
            assertTrue(e.message!!.contains("newer version"))
        }
    }

    @Test fun otherZipsAreRefused() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z -> z.putNextEntry(ZipEntry("photo.jpg")); z.write(1); z.closeEntry() }
        }.toByteArray()
        try {
            BackupFormat.read(ByteArrayInputStream(bytes), tmp.newFolder()); fail()
        } catch (e: BackupException) {
            assertEquals("This isn't a Pocket Todo backup", e.message)
        }
    }

    /** A real backup written by v7 (when the app was called "todo-widget") must restore for ever. Never edit the file. */
    @Test fun backupFromTheOldAppNameStillRestores() {
        val stream = javaClass.getResourceAsStream("/backups/v7-todo-widget.zip")!!
        val dest = tmp.newFolder("dest")
        val (m, d) = BackupFormat.read(stream, dest)
        assertEquals(1, m.format)
        assertEquals(7, m.appVersion)
        assertEquals(listOf("Pay rent", "Gym", "Gym", "Someday 🌱"), d.tasks.map { it.title })
        assertEquals("line 1\nline \"2\"", d.tasks[0].notes)
        assertEquals(3, d.tasks[0].priority)
        assertEquals(TaskStatus.DONE, d.tasks[1].status)
        assertEquals(Recurrence.WEEKDAYS, d.tasks[1].recurrence)
        assertEquals(null, d.tasks[1].anchorDay) // field added after v7: absent means null
        assertEquals("idea-golden.m4a", d.ideas[0].audioFile)
        assertEquals("Receipt.jpg", d.attachments[0].displayName)
        assertEquals(480, d.prefs["notify_settings"]!!["morning_min"])
        assertEquals("audio-bytes", File(dest, "ideas/idea-golden.m4a").readText())
        assertEquals(4, File(dest, "media/images/image-golden.jpg").length())
    }

    @Test fun newBackupsAreLabelledWithTheNewName() {
        assertTrue(BackupFormat.encodeManifest(manifest()).contains("\"app\": \"pocket-todo\""))
    }

    @Test fun verifiesWrittenContentsWithoutExtractingFiles() {
        assertEquals(manifest(), BackupFormat.verify(ByteArrayInputStream(backup())))
    }

    @Test fun detectsMediaThatDoesNotMatchTheRecordedChecksum() {
        val out = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(backup())).use { source ->
            ZipOutputStream(out).use { replacement ->
                while (true) {
                    val entry = source.nextEntry ?: break
                    replacement.putNextEntry(ZipEntry(entry.name))
                    if (entry.name == "files/ideas/idea-a.m4a") replacement.write("VOICE".toByteArray())
                    else source.copyTo(replacement)
                    replacement.closeEntry()
                }
            }
        }
        val error = assertThrows(BackupException::class.java) { BackupFormat.verify(ByteArrayInputStream(out.toByteArray())) }
        assertEquals("The backup failed its integrity check", error.message)
    }

    @Test fun anchorDayRoundTrips() {
        val t = Task(id = 9, title = "Rent", recurrence = Recurrence.MONTHLY, date = 20000, anchorDay = 31, createdAt = 1)
        assertEquals(listOf(t), BackupFormat.decode(BackupFormat.encode(BackupData(listOf(t), emptyList(), emptyList()))).tasks)
    }
}
