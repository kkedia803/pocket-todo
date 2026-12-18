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
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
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

    @Test fun anchorDayRoundTrips() {
        val t = Task(id = 9, title = "Rent", recurrence = Recurrence.MONTHLY, date = 20000, anchorDay = 31, createdAt = 1)
        assertEquals(listOf(t), BackupFormat.decode(BackupFormat.encode(BackupData(listOf(t), emptyList(), emptyList()))).tasks)
    }

    // ---------------------------------------------------------------- format 2: checksums, limits, verify

    private fun sha(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** A hand-built format-2 zip, so tests can break exactly one thing. */
    private fun zipOf(
        files: Map<String, ByteArray> = mapOf("media/images/a.jpg" to byteArrayOf(1, 2, 3, 4)),
        checksums: Map<String, ByteArray>? = files,
        manifest: BackupManifest = manifest().copy(tasks = tasks.size, ideas = 0, attachments = 0, files = files.size),
        withChecksums: Boolean = true,
    ): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry(BackupFormat.MANIFEST)); z.write(BackupFormat.encodeManifest(manifest).toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry(BackupFormat.DATA)); z.write(BackupFormat.encode(BackupData(tasks, emptyList(), emptyList())).toByteArray()); z.closeEntry()
            files.forEach { (p, b) -> z.putNextEntry(ZipEntry("files/$p")); z.write(b); z.closeEntry() }
            if (withChecksums) {
                val json = org.json.JSONObject().put("files", org.json.JSONObject().also { o ->
                    checksums!!.forEach { (p, b) -> o.put(p, org.json.JSONObject().put("size", b.size).put("sha256", sha(b))) }
                })
                z.putNextEntry(ZipEntry(BackupFormat.CHECKSUMS)); z.write(json.toString().toByteArray()); z.closeEntry()
            }
        }
    }.toByteArray()

    private fun failure(block: () -> Unit): String? = try { block(); null } catch (e: BackupException) { e.message }

    @Test fun goodBackupVerifiesAndReadsBack() {
        val bytes = backup()
        assertEquals(manifest(), BackupFormat.verify(ByteArrayInputStream(bytes)))
        BackupFormat.read(ByteArrayInputStream(zipOf()), tmp.newFolder("ok"))
    }

    @Test fun aFileThatDoesntMatchItsChecksumIsRejected() {
        val bytes = zipOf(checksums = mapOf("media/images/a.jpg" to byteArrayOf(9, 9, 9, 9)))
        val msg = failure { BackupFormat.read(ByteArrayInputStream(bytes), tmp.newFolder("x")) }
        assertTrue(msg!!, msg.contains("damaged") && msg.contains("media/images/a.jpg"))
    }

    @Test fun aMissingChecksumListIsRejectedForFormat2() {
        assertTrue(failure { BackupFormat.read(ByteArrayInputStream(zipOf(withChecksums = false)), tmp.newFolder("y")) }!!.contains("incomplete"))
    }

    @Test fun anExtraFileNotInTheListIsRejected() {
        val files = mapOf("media/images/a.jpg" to byteArrayOf(1, 2, 3, 4), "media/images/sneaky.jpg" to byteArrayOf(5))
        val bytes = zipOf(files = files, checksums = mapOf("media/images/a.jpg" to byteArrayOf(1, 2, 3, 4)))
        assertTrue(failure { BackupFormat.read(ByteArrayInputStream(bytes), tmp.newFolder("z")) }!!.contains("damaged"))
    }

    @Test fun verifyCatchesCountsThatDontAddUp() {
        val bytes = zipOf(manifest = manifest().copy(tasks = 99, ideas = 0, attachments = 0, files = 1))
        assertEquals("The backup is incomplete", failure { BackupFormat.verify(ByteArrayInputStream(bytes)) })
    }

    @Test fun limitsStopOversizedBackups() {
        val bytes = zipOf()
        assertTrue(failure { BackupFormat.read(ByteArrayInputStream(bytes), tmp.newFolder("a"), BackupLimits(maxEntryBytes = 3)) }!!.contains("free space"))
        assertTrue(failure { BackupFormat.read(ByteArrayInputStream(bytes), tmp.newFolder("b"), BackupLimits(maxTotalBytes = 3)) }!!.contains("free space"))
        assertEquals("The backup has too many files", failure { BackupFormat.read(ByteArrayInputStream(bytes), tmp.newFolder("c"), BackupLimits(maxEntries = 2)) })
    }

    /** The limits count the bytes actually read, so a zip that lies about its sizes can't get past them. */
    @Test fun aHighlyCompressedBombIsStopped() {
        val big = ByteArray(2 * 1024 * 1024) // 2 MB of zeros compresses to a few KB
        val bytes = zipOf(files = mapOf("media/files/bomb.bin" to big))
        assertTrue(bytes.size < 50_000)
        assertTrue(failure { BackupFormat.read(ByteArrayInputStream(bytes), tmp.newFolder("d"), BackupLimits(maxEntryBytes = 1024 * 1024)) }!!.contains("free space"))
    }

    @Test fun backupsAreWrittenAsFormat2WithAChecksumList() {
        val names = mutableListOf<String>()
        java.util.zip.ZipInputStream(ByteArrayInputStream(backup())).use { z -> generateSequence { z.nextEntry }.forEach { names += it.name } }
        assertEquals(listOf("manifest.json", "data.json", "files/media/images/image-x.jpg", "files/ideas/idea-a.m4a", "checksums.json"), names)
        assertEquals(2, BackupFormat.FORMAT)
    }
}
