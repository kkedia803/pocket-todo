package io.github.kkedia803.pockettodo.backup

import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.MediaKind
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.data.Recurrence
import io.github.kkedia803.pockettodo.data.StorageLimits
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupException(message: String) : Exception(message)

/** What a backup holds, besides the files. [prefs] maps a SharedPreferences file name to its entries. */
data class BackupData(
    val tasks: List<Task>,
    val ideas: List<Idea>,
    val attachments: List<Attachment>,
    val prefs: Map<String, Map<String, Any>> = emptyMap(),
)

data class BackupManifest(
    val format: Int,
    val createdAt: Long,
    val appVersion: Int,
    val tasks: Int,
    val ideas: Int,
    val attachments: Int,
    val files: Int,
)

/**
 * The backup file: a plain zip that a person can open on a computer.
 *
 *   manifest.json   format version and counts (written first, so a preview reads only this)
 *   data.json       tasks, ideas, attachment rows and settings
 *   files/media/{images,videos,audio,files}/…   attachments
 *   files/ideas/…   voice ideas
 *   checksums.json   uncompressed byte counts and SHA-256 hashes (format 2)
 *
 * No Android types here, so it runs in plain unit tests.
 */
object BackupFormat {
    const val FORMAT = 2

    /** Written into every manifest. Backups from the app's earlier name ("todo-widget", v1 to v7) still restore. */
    const val APP_ID = "pocket-todo"
    private val ACCEPTED_APP_IDS = setOf(APP_ID, "todo-widget")
    const val MANIFEST = "manifest.json"
    const val DATA = "data.json"
    private const val FILES = "files/"
    private const val CHECKSUMS = "checksums.json"
    private const val MAX_FILES = 10_000
    private const val MAX_METADATA_BYTES = 4L * 1024 * 1024
    private const val MAX_DATA_BYTES = 32L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 4L * 1024 * 1024 * 1024

    /** The only folders a backup may write into (relative to the app's files dir). */
    val ALLOWED_DIRS = listOf("media/images", "media/videos", "media/audio", "media/files", "ideas")
    private val NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,200}")

    /** True for "media/images/x.jpg"-style paths in an allowed folder. Rejects "..", absolute paths and sub-folders. */
    fun isSafePath(rel: String): Boolean {
        val slash = rel.lastIndexOf('/')
        if (slash <= 0) return false
        val dir = rel.substring(0, slash)
        val name = rel.substring(slash + 1)
        return dir in ALLOWED_DIRS && NAME.matches(name) && !name.contains("..")
    }

    // ------------------------------------------------------------------ zip

    /** Writes a backup. [files] maps a relative path ("media/images/x.jpg") to the file on disk. */
    fun write(
        out: OutputStream,
        manifest: BackupManifest,
        data: BackupData,
        files: Map<String, File>,
        checkActive: () -> Unit = {},
    ) {
        require(manifest.format == FORMAT)
        if (files.size > MAX_FILES) throw BackupException("A backup can contain at most $MAX_FILES files")
        val budget = ArchiveBudget(checkActive)
        val checksums = JSONObject()
        ZipOutputStream(out.buffered()).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED) // photos and video are already compressed
            fun writeEntry(name: String, input: InputStream, limit: Long) {
                zip.putNextEntry(ZipEntry(name))
                val entry = budget.copy(input, zip, limit)
                zip.closeEntry()
                checksums.put(name, JSONObject().put("size", entry.size).put("sha256", entry.sha256))
            }
            writeEntry(MANIFEST, ByteArrayInputStream(encodeManifest(manifest).toByteArray()), MAX_METADATA_BYTES)
            writeEntry(DATA, ByteArrayInputStream(encode(data).toByteArray()), MAX_DATA_BYTES)
            for ((rel, file) in files) {
                require(isSafePath(rel)) { "bad path $rel" }
                file.inputStream().use { writeEntry(FILES + rel, it, StorageLimits.MAX_FILE_BYTES) }
            }
            zip.putNextEntry(ZipEntry(CHECKSUMS))
            budget.copy(ByteArrayInputStream(checksums.toString().toByteArray()), zip, MAX_METADATA_BYTES)
            zip.closeEntry()
        }
    }

    /** Reads only the manifest (the first entry), for the "restore this?" preview. */
    fun readManifest(input: InputStream): BackupManifest {
        ZipInputStream(input.buffered()).use { zip ->
            if (zip.nextEntry?.name == MANIFEST) {
                val bytes = ByteArrayOutputStream()
                ArchiveBudget().copy(zip, bytes, MAX_METADATA_BYTES)
                return checkFormat(decodeManifest(bytes.toString(Charsets.UTF_8.name())))
            }
        }
        throw BackupException("This isn't a Pocket Todo backup")
    }

    /**
     * Reads a whole backup, unpacking files into [dest] (which should be an empty folder).
     * Entries that aren't ours, or that try to escape [dest], are skipped.
     */
    fun read(input: InputStream, dest: File): Pair<BackupManifest, BackupData> =
        readArchive(input, dest.canonicalFile)

    /** Reads back written contents without extracting any files. */
    fun verify(input: InputStream, checkActive: () -> Unit = {}): BackupManifest =
        readArchive(input, null, checkActive).first

    private fun readArchive(
        input: InputStream,
        root: File?,
        checkActive: () -> Unit = {},
    ): Pair<BackupManifest, BackupData> {
        var manifest: BackupManifest? = null
        var data: BackupData? = null
        var checksums: String? = null
        var skippedEntries = false
        val budget = ArchiveBudget(checkActive)
        val contents = mutableMapOf<String, EntryIntegrity>()

        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                budget.countEntry()
                val name = e.name
                val relativePath = name.removePrefix(FILES)
                if (name in contents || (name == CHECKSUMS && checksums != null)) {
                    throw BackupException("The backup contains a duplicate entry")
                }
                when {
                    name == MANIFEST || name == DATA || name == CHECKSUMS -> {
                        val bytes = ByteArrayOutputStream()
                        val entry = budget.copy(zip, bytes, if (name == DATA) MAX_DATA_BYTES else MAX_METADATA_BYTES)
                        val json = bytes.toString(Charsets.UTF_8.name())
                        when (name) {
                            MANIFEST -> manifest = checkFormat(decodeManifest(json))
                            DATA -> data = decode(json)
                            CHECKSUMS -> checksums = json
                        }
                        if (name != CHECKSUMS) contents[name] = entry
                    }
                    !e.isDirectory && name.startsWith(FILES) && isSafePath(relativePath) -> {
                        if (root == null) {
                            contents[name] = budget.copy(zip, null, StorageLimits.MAX_FILE_BYTES)
                        } else {
                            val target = File(root, relativePath).canonicalFile
                            if (!target.path.startsWith(root.path + File.separator)) {
                                throw BackupException("The backup contains an invalid file path")
                            }
                            val parent = checkNotNull(target.parentFile)
                            if (!parent.isDirectory && !parent.mkdirs()) throw BackupException("Couldn't prepare restore storage")
                            contents[name] = target.outputStream().use {
                                budget.copy(zip, it, StorageLimits.MAX_FILE_BYTES, parent)
                            }
                        }
                    }
                    else -> {
                        skippedEntries = true
                        // Advancing ZipInputStream also decompresses skipped entries. Apply the same byte budget.
                        budget.copy(zip, null, StorageLimits.MAX_FILE_BYTES)
                    }
                }
            }
        }
        val m = manifest ?: throw BackupException("This isn't a Pocket Todo backup")
        val d = data ?: throw BackupException("The backup is incomplete")
        validateRows(d)
        if (m.format == FORMAT) {
            if (skippedEntries || checksums == null || m.files != contents.size - 2 ||
                m.tasks != d.tasks.size || m.ideas != d.ideas.size || m.attachments != d.attachments.size
            ) {
                throw BackupException("The backup is incomplete or damaged")
            }
            verifyChecksums(checkNotNull(checksums), contents)
        }
        return m to d
    }

    private data class EntryIntegrity(val size: Long, val sha256: String)

    private class ArchiveBudget(private val checkActive: () -> Unit = {}) {
        private var bytes = 0L
        private var entries = 0
        private val buffer = ByteArray(64 * 1024)

        fun countEntry() {
            if (++entries > MAX_FILES + 3) throw BackupException("The backup has too many entries")
        }

        fun copy(input: InputStream, output: OutputStream?, limit: Long, disk: File? = null): EntryIntegrity {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            while (true) {
                checkActive()
                val read = input.read(buffer)
                if (read < 0) break
                size += read
                bytes += read
                if (size > limit || bytes > MAX_TOTAL_BYTES) throw BackupException("The backup exceeds the size limit")
                if (disk != null && !StorageLimits.hasSpace(disk, read.toLong())) {
                    throw BackupException("Not enough free space to restore this backup")
                }
                digest.update(buffer, 0, read)
                output?.write(buffer, 0, read)
            }
            return EntryIntegrity(size, digest.digest().joinToString("") { "%02x".format(it) })
        }
    }

    private fun verifyChecksums(json: String, contents: Map<String, EntryIntegrity>) {
        val valid = try {
            val checksums = JSONObject(json)
            checksums.length() == contents.size && contents.all { (name, info) ->
                val entry = checksums.optJSONObject(name)
                entry != null && entry.getLong("size") == info.size && entry.getString("sha256") == info.sha256
            }
        } catch (_: org.json.JSONException) {
            false
        }
        if (!valid) throw BackupException("The backup failed its integrity check")
    }

    private fun validateRows(data: BackupData) {
        val taskIds = data.tasks.mapTo(HashSet()) { it.id }
        val ideaIds = data.ideas.mapTo(HashSet()) { it.id }
        val attachmentIds = data.attachments.mapTo(HashSet()) { it.id }
        val paths = data.attachments.map { it.relativePath } + data.ideas.mapNotNull { it.audioFile?.let { name -> "ideas/$name" } }
        val invalidTask = data.tasks.any {
            it.id <= 0 || (it.anchorDay != null && it.anchorDay !in 1..31) ||
                (it.dueMinutes != null && it.dueMinutes !in 0..1439) || it.rolloverCount < 0 ||
                (it.date != null && it.date !in MIN_DATE..MAX_DATE) ||
                (it.completedOn != null && it.completedOn !in MIN_DATE..MAX_DATE)
        }
        if (taskIds.size != data.tasks.size || ideaIds.size != data.ideas.size ||
            attachmentIds.size != data.attachments.size || paths.toSet().size != paths.size || invalidTask ||
            data.ideas.any { it.id <= 0 || (it.audioFile != null && !isSafePath("ideas/${it.audioFile}")) } ||
            data.attachments.any {
                val owners = if (it.ownerType == OwnerType.TASK) taskIds else ideaIds
                it.id <= 0 || it.ownerId !in owners || !isSafePath(it.relativePath)
            }
        ) throw BackupException("The backup contains invalid records")
    }

    private val MIN_DATE = java.time.LocalDate.MIN.toEpochDay()
    private val MAX_DATE = java.time.LocalDate.MAX.toEpochDay()

    private fun checkFormat(m: BackupManifest): BackupManifest {
        if (m.format > FORMAT) throw BackupException("This backup is from a newer version of the app. Update the app, then restore.")
        if (m.format < 1) throw BackupException("This isn't a Pocket Todo backup")
        return m
    }

    // ------------------------------------------------------------------ json

    fun encodeManifest(m: BackupManifest): String = JSONObject()
        .put("app", APP_ID).put("format", m.format).put("createdAt", m.createdAt).put("appVersion", m.appVersion)
        .put("tasks", m.tasks).put("ideas", m.ideas).put("attachments", m.attachments).put("files", m.files)
        .toString(2)

    fun decodeManifest(s: String): BackupManifest {
        val o = try { JSONObject(s) } catch (e: Exception) { throw BackupException("This isn't a Pocket Todo backup") }
        if (o.optString("app") !in ACCEPTED_APP_IDS) throw BackupException("This isn't a Pocket Todo backup")
        return BackupManifest(
            o.getInt("format"), o.getLong("createdAt"), o.optInt("appVersion"),
            o.optInt("tasks"), o.optInt("ideas"), o.optInt("attachments"), o.optInt("files"),
        )
    }

    fun encode(d: BackupData): String = JSONObject()
        .put("tasks", JSONArray(d.tasks.map(::taskJson)))
        .put("ideas", JSONArray(d.ideas.map(::ideaJson)))
        .put("attachments", JSONArray(d.attachments.map(::attachmentJson)))
        .put("prefs", JSONObject().also { all -> d.prefs.forEach { (file, entries) -> all.put(file, prefsJson(entries)) } })
        .toString()

    fun decode(s: String): BackupData {
        val o = try { JSONObject(s) } catch (e: Exception) { throw BackupException("The backup is damaged") }
        return try {
            val prefs = o.optJSONObject("prefs")
            BackupData(
                tasks = o.getJSONArray("tasks").objects().map(::task),
                ideas = o.getJSONArray("ideas").objects().map(::idea),
                attachments = o.getJSONArray("attachments").objects().map(::attachment),
                prefs = prefs?.keys()?.asSequence()?.associateWith { prefsFrom(prefs.getJSONObject(it)) } ?: emptyMap(),
            )
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException("The backup is damaged")
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.longOrNull(k: String): Long? = if (has(k) && !isNull(k)) getLong(k) else null
    private fun JSONObject.intOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun JSONObject.stringOrNull(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    private fun JSONObject.putOpt2(k: String, v: Any?): JSONObject = put(k, v ?: JSONObject.NULL)

    private fun taskJson(t: Task) = JSONObject()
        .put("id", t.id).put("title", t.title).put("notes", t.notes).put("priority", t.priority)
        .put("status", t.status.name).putOpt2("date", t.date).put("recurrence", t.recurrence.name)
        .put("rolloverCount", t.rolloverCount).put("deferCount", t.deferCount).put("createdAt", t.createdAt)
        .putOpt2("completedAt", t.completedAt).putOpt2("completedOn", t.completedOn).putOpt2("spawnedId", t.spawnedId)
        .putOpt2("dueMinutes", t.dueMinutes).putOpt2("reminderMinutes", t.reminderMinutes).putOpt2("snoozeUntil", t.snoozeUntil).putOpt2("anchorDay", t.anchorDay)

    private fun task(o: JSONObject) = Task(
        id = o.getLong("id"), title = o.getString("title"), notes = o.optString("notes"), priority = o.optInt("priority"),
        status = enumOr(o.optString("status"), TaskStatus.ACTIVE), date = o.longOrNull("date"),
        recurrence = enumOr(o.optString("recurrence"), Recurrence.NONE),
        rolloverCount = o.optInt("rolloverCount"), deferCount = o.optInt("deferCount"), createdAt = o.getLong("createdAt"),
        completedAt = o.longOrNull("completedAt"), completedOn = o.longOrNull("completedOn"), spawnedId = o.longOrNull("spawnedId"),
        dueMinutes = o.intOrNull("dueMinutes"), reminderMinutes = o.intOrNull("reminderMinutes"), snoozeUntil = o.longOrNull("snoozeUntil"),
        anchorDay = o.intOrNull("anchorDay"),
    )

    private fun ideaJson(i: Idea) = JSONObject()
        .put("id", i.id).put("text", i.text).putOpt2("audioFile", i.audioFile).put("durationMs", i.durationMs).put("createdAt", i.createdAt)

    private fun idea(o: JSONObject) = Idea(
        id = o.getLong("id"), text = o.optString("text"), audioFile = o.stringOrNull("audioFile"),
        durationMs = o.optLong("durationMs"), createdAt = o.getLong("createdAt"),
    )

    private fun attachmentJson(a: Attachment) = JSONObject()
        .put("id", a.id).put("ownerType", a.ownerType.name).put("ownerId", a.ownerId).put("kind", a.kind.name)
        .put("fileName", a.fileName).put("mimeType", a.mimeType).put("displayName", a.displayName)
        .put("sizeBytes", a.sizeBytes).put("durationMs", a.durationMs).put("createdAt", a.createdAt)

    private fun attachment(o: JSONObject) = Attachment(
        id = o.getLong("id"), ownerType = OwnerType.valueOf(o.getString("ownerType")), ownerId = o.getLong("ownerId"),
        kind = enumOr(o.optString("kind"), MediaKind.FILE), fileName = o.getString("fileName"),
        mimeType = o.optString("mimeType", "application/octet-stream"), displayName = o.optString("displayName"),
        sizeBytes = o.optLong("sizeBytes"), durationMs = o.optLong("durationMs"), createdAt = o.getLong("createdAt"),
    )

    private inline fun <reified E : Enum<E>> enumOr(name: String, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    /** SharedPreferences entries with their types, so an Int comes back as an Int. */
    private fun prefsJson(entries: Map<String, Any>): JSONObject = JSONObject().also { o ->
        entries.forEach { (k, v) ->
            val typed = when (v) {
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                is String -> JSONObject().put("t", "s").put("v", v)
                is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
                else -> null
            }
            if (typed != null) o.put(k, typed)
        }
    }

    private fun prefsFrom(o: JSONObject): Map<String, Any> = o.keys().asSequence().mapNotNull { k ->
        val e = o.getJSONObject(k)
        val v: Any? = when (e.getString("t")) {
            "b" -> e.getBoolean("v")
            "i" -> e.getInt("v")
            "l" -> e.getLong("v")
            "f" -> e.getDouble("v").toFloat()
            "s" -> e.getString("v")
            "ss" -> e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
            else -> null
        }
        v?.let { k to it }
    }.toMap()
}
