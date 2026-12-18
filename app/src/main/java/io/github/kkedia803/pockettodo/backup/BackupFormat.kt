package io.github.kkedia803.pockettodo.backup

import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.MediaKind
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.data.Recurrence
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import org.json.JSONArray
import org.json.JSONObject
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

/** One file in a backup, with its size and SHA-256 (hex). */
data class BackupFile(val path: String, val size: Long, val sha256: String)

/** Ceilings while reading a backup, so a corrupt or hostile zip can't fill the disk or the memory. */
class BackupLimits(
    val maxTotalBytes: Long = Long.MAX_VALUE,
    val maxEntryBytes: Long = MAX_ENTRY_BYTES,
    val maxEntries: Int = MAX_ENTRIES,
) {
    companion object {
        const val MAX_ENTRY_BYTES = 4L * 1024 * 1024 * 1024
        const val MAX_ENTRIES = 50_000
    }
}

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
 *
 * No Android types here, so it runs in plain unit tests.
 */
object BackupFormat {
    /** 2 adds per-file checksums (checksums.json). The app still reads format 1 (no checksums to verify). */
    const val FORMAT = 2

    /** Written into every manifest. Backups from the app's earlier name ("todo-widget", v1 to v7) still restore. */
    const val APP_ID = "pocket-todo"
    private val ACCEPTED_APP_IDS = setOf(APP_ID, "todo-widget")
    const val MANIFEST = "manifest.json"
    const val DATA = "data.json"
    const val CHECKSUMS = "checksums.json"
    private const val FILES = "files/"
    private const val MAX_JSON_BYTES = 64 * 1024 * 1024
    private const val TOO_BIG = "There isn't enough free space to restore this backup"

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
    fun write(out: OutputStream, manifest: BackupManifest, data: BackupData, files: Map<String, File>) {
        ZipOutputStream(out.buffered()).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED) // photos and video are already compressed
            zip.putNextEntry(ZipEntry(MANIFEST)); zip.write(encodeManifest(manifest).toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry(DATA)); zip.write(encode(data).toByteArray()); zip.closeEntry()
            val written = ArrayList<BackupFile>(files.size)
            val buf = ByteArray(64 * 1024)
            for ((rel, file) in files) {
                require(isSafePath(rel)) { "bad path $rel" }
                zip.putNextEntry(ZipEntry(FILES + rel).apply { time = file.lastModified() })
                val md = MessageDigest.getInstance("SHA-256")
                var size = 0L
                file.inputStream().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n); zip.write(buf, 0, n); size += n
                    }
                }
                zip.closeEntry()
                written += BackupFile(rel, size, hex(md.digest()))
            }
            // Last, because the checksums are computed while the files stream past.
            zip.putNextEntry(ZipEntry(CHECKSUMS)); zip.write(encodeChecksums(written).toByteArray()); zip.closeEntry()
        }
    }

    /** Reads only the manifest (the first entry), for the "restore this?" preview. */
    fun readManifest(input: InputStream): BackupManifest {
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.name == MANIFEST) return checkFormat(decodeManifest(readSmall(zip).decodeToString()))
            }
        }
        throw BackupException("This isn't a Pocket Todo backup")
    }

    /**
     * Reads a whole backup, unpacking files into [dest] (which should be an empty folder) and verifying
     * every file against the stored checksums. Nothing outside [dest] is touched.
     * Entries that aren't ours, or that try to escape [dest], are skipped.
     * @throws BackupException if the backup is damaged, tampered with, too big for [limits], or not ours
     */
    fun read(input: InputStream, dest: File, limits: BackupLimits = BackupLimits()): Pair<BackupManifest, BackupData> {
        val r = scan(input, dest, limits)
        return r.manifest to r.data
    }

    /**
     * Checks that a backup is complete and intact, without unpacking it: every file's size and SHA-256 match,
     * and the counts in the manifest match what's inside. Used right after writing a backup.
     */
    fun verify(input: InputStream, limits: BackupLimits = BackupLimits()): BackupManifest {
        val r = scan(input, null, limits)
        val m = r.manifest
        if (m.tasks != r.data.tasks.size || m.ideas != r.data.ideas.size || m.attachments != r.data.attachments.size ||
            m.files != r.files.size
        ) throw BackupException("The backup is incomplete")
        return m
    }

    private class Scan(val manifest: BackupManifest, val data: BackupData, val files: List<BackupFile>)

    /** Single pass over the zip. With [dest] null the file bytes are checked and thrown away. */
    private fun scan(input: InputStream, dest: File?, limits: BackupLimits): Scan {
        var manifest: BackupManifest? = null
        var data: BackupData? = null
        var expected: Map<String, BackupFile>? = null
        val seen = LinkedHashMap<String, BackupFile>()
        val root = dest?.canonicalFile
        var entries = 0
        var total = 0L
        val buf = ByteArray(64 * 1024)
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (++entries > limits.maxEntries) throw BackupException("The backup has too many files")
                when {
                    e.isDirectory -> Unit
                    e.name == MANIFEST -> manifest = checkFormat(decodeManifest(readSmall(zip).decodeToString()))
                    e.name == DATA -> data = decode(readSmall(zip).decodeToString())
                    e.name == CHECKSUMS -> expected = decodeChecksums(readSmall(zip).decodeToString())
                    e.name.startsWith(FILES) -> {
                        val rel = e.name.removePrefix(FILES)
                        if (!isSafePath(rel)) continue
                        if (rel in seen) throw BackupException("The backup is damaged")
                        val target = root?.let { File(it, rel).canonicalFile }
                        if (target != null) {
                            if (!target.path.startsWith(root.path + File.separator)) continue
                            target.parentFile?.mkdirs()
                        }
                        val md = MessageDigest.getInstance("SHA-256")
                        var size = 0L
                        (target?.outputStream() ?: NullOutput).use { out ->
                            while (true) {
                                val n = zip.read(buf)
                                if (n < 0) break
                                size += n; total += n
                                // Count real bytes: a zip's declared sizes can lie.
                                if (size > limits.maxEntryBytes || total > limits.maxTotalBytes) throw BackupException(TOO_BIG)
                                md.update(buf, 0, n); out.write(buf, 0, n)
                            }
                        }
                        seen[rel] = BackupFile(rel, size, hex(md.digest()))
                    }
                }
            }
        }
        val m = manifest ?: throw BackupException("This isn't a Pocket Todo backup")
        val d = data ?: throw BackupException("The backup is incomplete")
        if (m.format >= 2) {
            val want = expected ?: throw BackupException("The backup is incomplete")
            if (want.keys != seen.keys) throw BackupException("The backup is damaged: its files don't match its list")
            seen.forEach { (path, got) ->
                if (want.getValue(path) != got) throw BackupException("The backup is damaged: $path doesn't match")
            }
        }
        return Scan(m, d, seen.values.toList())
    }

    /** Small JSON entries only: a hostile zip can't make us buffer gigabytes. */
    private fun readSmall(zip: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val n = zip.read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_JSON_BYTES) throw BackupException("The backup is damaged")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun checkFormat(m: BackupManifest): BackupManifest {
        if (m.format > FORMAT) throw BackupException("This backup is from a newer version of the app. Update the app, then restore.")
        if (m.format < 1) throw BackupException("This isn't a Pocket Todo backup")
        return m
    }

    private object NullOutput : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun encodeChecksums(files: List<BackupFile>): String = JSONObject().put(
        "files",
        JSONObject().also { o -> files.forEach { o.put(it.path, JSONObject().put("size", it.size).put("sha256", it.sha256)) } },
    ).toString()

    private fun decodeChecksums(s: String): Map<String, BackupFile> {
        try {
            val o = JSONObject(s).getJSONObject("files")
            return o.keys().asSequence().associateWith { path ->
                val f = o.getJSONObject(path)
                BackupFile(path, f.getLong("size"), f.getString("sha256"))
            }
        } catch (e: Exception) {
            throw BackupException("The backup is damaged")
        }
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
