package io.github.kkedia803.pockettodo.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import io.github.kkedia803.pockettodo.BuildConfig
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TodoDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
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
        val tasks = db.taskDao().getAll()
        val ideas = db.ideaDao().getAll()
        val attachments = db.attachmentDao().getAll()
        val payload = LinkedHashMap<String, File>()
        attachments.forEach { a -> File(files, a.relativePath).takeIf { it.isFile }?.let { payload[a.relativePath] = it } }
        ideas.forEach { i -> i.audioFile?.let { name -> File(files, "ideas/$name").takeIf { it.isFile }?.let { payload["ideas/$name"] = it } } }
        val prefs = prefsFiles.associateWith { name ->
            @Suppress("UNCHECKED_CAST")
            (context.getSharedPreferences(name, Context.MODE_PRIVATE).all.filterValues { it != null } as Map<String, Any>)
        }
        val manifest = BackupManifest(
            BackupFormat.FORMAT, System.currentTimeMillis(), BuildConfig.VERSION_CODE,
            tasks.size, ideas.size, attachments.size, payload.size,
        )
        BackupFormat.write(out, manifest, BackupData(tasks, ideas, attachments, prefs), payload.filterKeys(BackupFormat::isSafePath))
        manifest
    }

    suspend fun backupTo(uri: Uri): BackupManifest = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw BackupException("Couldn't open that location")
        out.use { export(it) }
    }

    // ------------------------------------------------------------------ restore

    suspend fun inspect(uri: Uri): BackupManifest = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("Couldn't open that file")
        input.use { BackupFormat.readManifest(it) }
    }

    /**
     * Replaces everything in the app with the backup at [uri].
     * A safety copy of the current data is written first (files/backups), and the database is
     * swapped in one transaction, so a damaged backup leaves the app as it was.
     */
    suspend fun restore(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("Couldn't open that file")
            val (manifest, data) = input.use { BackupFormat.read(it, staging) }

            // Rows whose file didn't make it are dropped rather than shown broken.
            val attachments = data.attachments.filter { File(staging, it.relativePath).isFile }
            val ideas = data.ideas.map { i -> if (i.audioFile != null && !File(staging, "ideas/${i.audioFile}").isFile) i.copy(audioFile = null) else i }
            val missing = data.attachments.size - attachments.size + ideas.zip(data.ideas).count { (a, b) -> a.audioFile != b.audioFile }

            safetyCopy()

            db.withTransaction {
                db.attachmentDao().deleteAll()
                db.ideaDao().deleteAll()
                db.taskDao().deleteAll()
                db.taskDao().insertAll(data.tasks)
                db.ideaDao().insertAll(ideas)
                db.attachmentDao().insertAll(attachments)
            }

            swapDir("media", File(staging, "media"))
            swapDir("ideas", File(staging, "ideas"))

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

    /** Moves [from] into place as files/[name], replacing what's there. */
    private fun swapDir(name: String, from: File) {
        val target = File(files, name)
        val old = File(files, "$name.old").apply { deleteRecursively() }
        if (target.exists() && !target.renameTo(old)) target.copyRecursively(old, overwrite = true).also { target.deleteRecursively() }
        if (from.exists()) {
            if (!from.renameTo(target)) from.copyRecursively(target, overwrite = true)
        }
        target.mkdirs()
        old.deleteRecursively()
    }

    private suspend fun safetyCopy() {
        val dir = File(files, "backups").apply { mkdirs() }
        File(dir, "before-restore-${stamp()}.zip").outputStream().use { export(it) }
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

    /** One automatic backup into the chosen folder, keeping the newest [AUTO_KEEP]. */
    suspend fun autoBackup(): Boolean = withContext(Dispatchers.IO) {
        val tree = BackupSettings.folder(context) ?: return@withContext true
        try {
            val resolver = context.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(resolver, parent, "application/zip", "$AUTO_PREFIX${stamp()}.zip")
                ?: throw BackupException("Couldn't write to the backup folder")
            try {
                (resolver.openOutputStream(doc, "wt") ?: throw BackupException("Couldn't write to the backup folder")).use { export(it) }
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, doc) }
                throw e
            }
            prune(tree)
            BackupSettings.setAutoResult(context, System.currentTimeMillis(), null)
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

        private fun stamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss"))

        /** Suggested name for "Back up now". */
        fun suggestedName(): String = "$AUTO_PREFIX${stamp()}.zip"

        @Volatile private var instance: BackupManager? = null
        fun get(context: Context): BackupManager = instance ?: synchronized(this) {
            instance ?: BackupManager(context.applicationContext).also { instance = it }
        }
    }
}
