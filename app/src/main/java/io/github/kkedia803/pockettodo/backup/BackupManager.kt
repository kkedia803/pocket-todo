package io.github.kkedia803.pockettodo.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import io.github.kkedia803.pockettodo.BuildConfig
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.MediaKind
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TodoDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class RestoreResult(val manifest: BackupManifest, val missingFiles: Int)

/** Device-only backup settings. Not itself backed up: a folder permission doesn't move to another phone. */
object BackupSettings {
    private const val PREFS = "backup_settings"
    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun folder(c: Context): Uri? = p(c).getString("folder", null)?.let(Uri::parse)
    fun setFolder(c: Context, uri: Uri?) = p(c).edit().putString("folder", uri?.toString()).apply()
    fun lastAuto(c: Context): Long = p(c).getLong("last_auto", 0)
    fun lastError(c: Context): String? = p(c).getString("last_error", null)
    internal fun setAutoResult(c: Context, at: Long, error: String?) =
        p(c).edit().putLong("last_auto", at).putString("last_error", error).apply()

    /** When a backup (manual or automatic) was last written and read back successfully. */
    fun lastVerified(c: Context): Long = p(c).getLong("last_verified", 0)
    internal fun setLastVerified(c: Context, at: Long) = p(c).edit().putLong("last_verified", at).apply()
}

/**
 * Backup and restore of everything in the app: tasks (with history), ideas, attachments,
 * voice notes and settings, into one zip ([BackupFormat]).
 */
class BackupManager private constructor(private val context: Context) {
    private val db = TodoDatabase.get(context)
    private val files get() = context.filesDir

    /** Preferences that travel with a backup. backup_settings stays on this device. */
    private val prefsFiles = listOf("notify_settings", "app_settings")

    // ------------------------------------------------------------------ backup

    /** Writes a complete backup to [out]. */
    suspend fun export(out: OutputStream): BackupManifest = withContext(Dispatchers.IO) {
        // One transaction, so the three tables come from the same moment even if a task is ticked meanwhile.
        val (tasks, ideas, attachments) = db.withTransaction {
            Triple(db.taskDao().getAll(), db.ideaDao().getAll(), db.attachmentDao().getAll())
        }
        val payload = LinkedHashMap<String, File>()
        attachments.forEach { a -> File(files, a.relativePath).takeIf { it.isFile }?.let { payload[a.relativePath] = it } }
        ideas.forEach { i -> i.audioFile?.let { name -> File(files, "ideas/$name").takeIf { it.isFile }?.let { payload["ideas/$name"] = it } } }
        val prefs = prefsFiles.associateWith { name ->
            @Suppress("UNCHECKED_CAST")
            (context.getSharedPreferences(name, Context.MODE_PRIVATE).all.filterValues { it != null } as Map<String, Any>)
        }
        val safe = payload.filterKeys(BackupFormat::isSafePath)
        val manifest = BackupManifest(
            BackupFormat.FORMAT, System.currentTimeMillis(), BuildConfig.VERSION_CODE,
            tasks.size, ideas.size, attachments.size, safe.size,
        )
        BackupFormat.write(out, manifest, BackupData(tasks, ideas, attachments, prefs), safe)
        manifest
    }

    /** Writes a backup to [uri], then reads it back and checks it, so a bad backup is never reported as good. */
    suspend fun backupTo(uri: Uri): BackupManifest = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw BackupException("Couldn't open that location")
        val manifest = try {
            out.use { export(it) }
        } catch (e: IOException) {
            throw BackupException("Couldn't write the backup. Is there enough free space?")
        }
        verifyAt(uri)
        BackupSettings.setLastVerified(context, System.currentTimeMillis())
        manifest
    }

    /** Re-reads the backup at [uri] and checks every file against its checksum. */
    private fun verifyAt(uri: Uri) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw BackupException("The backup was written but can't be read back. Try another location.")
        try {
            input.use { BackupFormat.verify(it) }
        } catch (e: BackupException) {
            throw BackupException("The backup didn't pass its check (${e.message}). Try again or choose another location.")
        } catch (e: IOException) {
            throw BackupException("The backup was written but can't be read back. Try again or choose another location.")
        }
    }

    // ------------------------------------------------------------------ restore

    suspend fun inspect(uri: Uri): BackupManifest = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("Couldn't open that file")
        try {
            input.use { BackupFormat.readManifest(it) }
        } catch (e: IOException) {
            throw BackupException("This isn't a Pocket Todo backup")
        }
    }

    /**
     * Replaces everything in the app with the backup at [uri]. The order is what makes it safe:
     *
     *  1. unpack and verify into a staging folder (damaged or oversized backups stop here, nothing has changed);
     *  2. write a safety copy of the current data (see [lastSafetyCopy]);
     *  3. move the backup's files in, next to the existing ones (file names are random, so nothing is overwritten);
     *  4. replace all rows in one database transaction;
     *  5. delete files that no row refers to any more.
     *
     * A crash between any two steps leaves an app that opens and works: the database is either fully old or
     * fully new, and every row's file exists. Spare files are removed by the next orphan sweep.
     */
    suspend fun restore(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val staging = stagingDir().apply { deleteRecursively(); mkdirs() }
        try {
            val limits = BackupLimits(maxTotalBytes = (files.usableSpace - SPACE_HEADROOM).coerceAtLeast(0))
            val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("Couldn't open that file")
            val (manifest, data) = try {
                input.use { BackupFormat.read(it, staging, limits) }
            } catch (e: IOException) {
                throw BackupException("Couldn't read the backup. It may be damaged.")
            }

            // Rows whose file didn't make it are dropped rather than shown broken.
            val attachments = data.attachments.filter { File(staging, it.relativePath).isFile }
            val ideas = data.ideas.map { i -> if (i.audioFile != null && !File(staging, "ideas/${i.audioFile}").isFile) i.copy(audioFile = null) else i }
            val missing = data.attachments.size - attachments.size + ideas.zip(data.ideas).count { (a, b) -> a.audioFile != b.audioFile }

            safetyCopy()
            moveIn(staging)
            db.withTransaction {
                db.attachmentDao().deleteAll()
                db.ideaDao().deleteAll()
                db.taskDao().deleteAll()
                db.taskDao().insertAll(data.tasks)
                db.ideaDao().insertAll(ideas)
                db.attachmentDao().insertAll(attachments)
            }
            deleteUnreferenced(attachments, ideas)

            data.prefs.filterKeys { it in prefsFiles }.forEach { (name, entries) ->
                val e = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                entries.forEach { (k, v) ->
                    @Suppress("UNCHECKED_CAST")
                    when (v) {
                        is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is Long -> e.putLong(k, v)
                        is Float -> e.putFloat(k, v); is String -> e.putString(k, v); is Set<*> -> e.putStringSet(k, v as Set<String>)
                    }
                }
                e.commit()
            }

            TaskRepository.get(context).onChanged() // widgets + reminders
            RestoreResult(manifest, missing)
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Staging is under filesDir (not cacheDir, which the system may clear) so files can be moved, not copied. */
    private fun stagingDir() = File(files, "restore-staging")

    /** Called at app start: removes a staging folder left behind if the app was killed mid-restore. */
    fun cleanLeftovers() {
        stagingDir().deleteRecursively()
    }

    /** Moves every unpacked file into place, keeping any file that's already there. */
    private fun moveIn(staging: File) {
        staging.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = f.relativeTo(staging).invariantSeparatorsPath
            if (!BackupFormat.isSafePath(rel)) return@forEach
            val target = File(files, rel)
            target.parentFile?.mkdirs()
            if (target.exists()) return@forEach
            if (!f.renameTo(target)) { f.copyTo(target); f.delete() }
        }
    }

    /** After a restore: deletes media and voice files that no attachment or idea points to. */
    private fun deleteUnreferenced(attachments: List<Attachment>, ideas: List<Idea>) {
        val keep = HashSet<String>()
        attachments.forEach { keep += it.relativePath }
        ideas.forEach { i -> i.audioFile?.let { keep += "ideas/$it" } }
        MediaKind.entries.forEach { kind ->
            File(files, "media/${kind.folder}").listFiles()?.forEach { f ->
                if ("media/${kind.folder}/${f.name}" !in keep) f.delete()
            }
        }
        File(files, "ideas").listFiles()?.forEach { f -> if ("ideas/${f.name}" !in keep) f.delete() }
    }

    private suspend fun safetyCopy() {
        val dir = File(files, "backups").apply { mkdirs() }
        val copy = File(dir, "before-restore-${stamp()}.zip")
        try {
            copy.outputStream().use { export(it) }
        } catch (e: IOException) {
            copy.delete()
            throw BackupException("There isn't enough free space to keep a safety copy of your current data first")
        }
        dir.listFiles { f -> f.name.startsWith("before-restore-") }?.sortedByDescending { it.name }?.drop(SAFETY_KEEP)?.forEach { it.delete() }
    }

    /** The newest automatic safety copy, made just before the last restore. */
    fun lastSafetyCopy(): File? =
        File(files, "backups").listFiles { f -> f.name.startsWith("before-restore-") }?.maxByOrNull { it.name }

    // ------------------------------------------------------------------ automatic

    /** Remembers [tree] (from OpenDocumentTree) and starts the daily job. */
    fun setAutoFolder(tree: Uri?) {
        val old = BackupSettings.folder(context)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        if (old != null && old != tree) runCatching { context.contentResolver.releasePersistableUriPermission(old, flags) }
        if (tree != null) context.contentResolver.takePersistableUriPermission(tree, flags)
        BackupSettings.setFolder(context, tree)
        BackupSettings.setAutoResult(context, BackupSettings.lastAuto(context), null)
        BackupWorker.schedule(context, tree != null)
    }

    /** One automatic backup into the chosen folder, verified, keeping the newest [AUTO_KEEP]. */
    suspend fun autoBackup(): Boolean = withContext(Dispatchers.IO) {
        val tree = BackupSettings.folder(context) ?: return@withContext true
        try {
            val resolver = context.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(resolver, parent, "application/zip", "$AUTO_PREFIX${stamp()}.zip")
                ?: throw BackupException("Couldn't write to the backup folder")
            try {
                (resolver.openOutputStream(doc, "wt") ?: throw BackupException("Couldn't write to the backup folder")).use { export(it) }
                verifyAt(doc)
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, doc) } // never keep a backup that failed its check
                throw e
            }
            prune(tree)
            val now = System.currentTimeMillis()
            BackupSettings.setAutoResult(context, now, null)
            BackupSettings.setLastVerified(context, now)
            true
        } catch (e: SecurityException) {
            BackupSettings.setAutoResult(context, BackupSettings.lastAuto(context), "Lost access to the backup folder. Choose it again.")
            false
        } catch (e: Exception) {
            BackupSettings.setAutoResult(context, BackupSettings.lastAuto(context), e.message ?: "Backup failed")
            false
        }
    }

    private fun prune(tree: Uri) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val ours = mutableListOf<Pair<String, String>>() // name, documentId
        resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (name.startsWith(AUTO_PREFIX) && name.endsWith(".zip")) ours += name to c.getString(0)
            }
        }
        ours.sortedByDescending { it.first }.drop(AUTO_KEEP).forEach { (_, id) ->
            runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }

    companion object {
        const val AUTO_KEEP = 7
        private const val SAFETY_KEEP = 3
        private const val AUTO_PREFIX = "todo-backup-"
        private const val SPACE_HEADROOM = 100L * 1024 * 1024

        private fun stamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss"))

        /** Suggested name for "Back up now". */
        fun suggestedName(): String = "$AUTO_PREFIX${stamp()}.zip"

        @Volatile private var instance: BackupManager? = null
        fun get(context: Context): BackupManager = instance ?: synchronized(this) {
            instance ?: BackupManager(context.applicationContext).also { instance = it }
        }
    }
}
