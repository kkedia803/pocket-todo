package io.github.kkedia803.pockettodo.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import io.github.kkedia803.pockettodo.BuildConfig
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TodoDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

data class RestoreResult(val manifest: BackupManifest, val missingFiles: Int, val settingsRestored: Boolean)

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
    private val staging get() = File(files, "restore-staging")
    private val operations = Mutex()

    /** Preferences that travel with a backup. backup_settings stays on this device. */
    private val prefsFiles = listOf("notify_settings", "app_settings")

    // ------------------------------------------------------------------ backup

    /** Called inside a Room transaction so queries and their referenced files stay consistent. */
    private suspend fun writeSnapshot(out: OutputStream): BackupManifest {
        val tasks = db.taskDao().getAll()
        val ideas = db.ideaDao().getAll()
        val attachments = db.attachmentDao().getAll()
        val paths = attachments.map { it.relativePath } + ideas.mapNotNull { it.audioFile?.let { name -> "ideas/$name" } }
        val payload = paths.filter(BackupFormat::isSafePath).associateWith { File(files, it) }.filterValues { it.isFile }
        val prefs = prefsFiles.associateWith { name ->
            @Suppress("UNCHECKED_CAST")
            (context.getSharedPreferences(name, Context.MODE_PRIVATE).all.filterValues { it != null } as Map<String, Any>)
        }
        val manifest = BackupManifest(
            BackupFormat.FORMAT, System.currentTimeMillis(), BuildConfig.VERSION_CODE,
            tasks.size, ideas.size, attachments.size, payload.size,
        )
        BackupFormat.write(out, manifest, BackupData(tasks, ideas, attachments, prefs), payload)
        return manifest
    }

    suspend fun backupTo(uri: Uri): BackupManifest = withContext(Dispatchers.IO) {
        operations.withLock {
            try {
                writeVerified(uri)
            } catch (e: Exception) {
                // This URI is the new document created by the backup picker.
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                throw e
            }
        }
    }

    private suspend fun writeVerified(uri: Uri): BackupManifest {
        val resolver = context.contentResolver
        val out = resolver.openOutputStream(uri, "wt") ?: throw BackupException("Couldn't open that location")
        val manifest = out.use { db.withTransaction { writeSnapshot(it) } }
        val input = resolver.openInputStream(uri) ?: throw BackupException("Couldn't reopen the backup to verify it")
        if (BackupFormat.verify(input) != manifest) throw BackupException("The written backup couldn't be verified")
        return manifest
    }

    // ------------------------------------------------------------------ restore

    suspend fun inspect(uri: Uri): BackupManifest = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("Couldn't open that file")
        input.use { BackupFormat.readManifest(it) }
    }

    /** Keeps old files in place until the fully staged replacement has been committed in Room. */
    suspend fun restore(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        operations.withLock {
            if (!staging.deleteRecursively() || !staging.mkdirs()) throw BackupException("Couldn't prepare restore storage")
            try {
                val input = context.contentResolver.openInputStream(uri) ?: throw BackupException("Couldn't open that file")
                val (manifest, data) = input.use { BackupFormat.read(it, staging) }
                validateSettings(data.prefs)

                val presentAttachments = data.attachments.filter { File(staging, it.relativePath).isFile }
                val missing = data.attachments.size - presentAttachments.size + data.ideas.count {
                    it.audioFile != null && !File(staging, "ideas/${it.audioFile}").isFile
                }
                // Defer cancellation through the commit and settings update so leaving the screen can't interrupt them.
                withContext(NonCancellable) {
                    val oldPaths = db.withTransaction {
                        safetyCopy()
                        val attachments = presentAttachments.map { a -> a.copy(fileName = promote(a.relativePath)) }
                        val ideas = data.ideas.map { idea ->
                            val name = idea.audioFile
                            when {
                                name == null -> idea
                                !File(staging, "ideas/$name").isFile -> idea.copy(audioFile = null, durationMs = 0)
                                else -> idea.copy(audioFile = promote("ideas/$name"))
                            }
                        }
                        val retired = db.attachmentDao().getAll().map { it.relativePath } +
                            db.ideaDao().getAll().mapNotNull { it.audioFile?.let { name -> "ideas/$name" } }
                        db.attachmentDao().deleteAll()
                        db.ideaDao().deleteAll()
                        db.taskDao().deleteAll()
                        db.taskDao().insertAll(data.tasks)
                        db.ideaDao().insertAll(ideas)
                        db.attachmentDao().insertAll(attachments)
                        retired
                    }
                    oldPaths.filter(BackupFormat::isSafePath).forEach { File(files, it).delete() }
                    val settingsRestored = restoreSettings(data.prefs)
                    TaskRepository.get(context).onChanged()
                    RestoreResult(manifest, missing, settingsRestored)
                }
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    /** Finish installing an already-verified file under a fresh name, keeping all old paths untouched. */
    private fun promote(relativePath: String): String {
        val from = File(staging, relativePath)
        val dir = File(files, relativePath.substringBeforeLast('/'))
        if (!dir.isDirectory && !dir.mkdirs()) throw BackupException("Couldn't prepare attachment storage")
        val suffix = from.extension.takeIf { it.isNotEmpty() && it.length <= 12 }?.let { ".$it" }.orEmpty()
        val target = File(dir, "restored-${UUID.randomUUID()}$suffix")
        if (target.exists() || !from.renameTo(target)) throw BackupException("Couldn't install a restored file")
        return target.name
    }

    private fun restoreSettings(prefs: Map<String, Map<String, Any>>): Boolean =
        prefs.filterKeys { it in prefsFiles }.map { (name, entries) ->
            val e = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            entries.forEach { (k, v) ->
                @Suppress("UNCHECKED_CAST")
                when (v) {
                    is Boolean -> e.putBoolean(k, v)
                    is Int -> e.putInt(k, v)
                    is Long -> e.putLong(k, v)
                    is Float -> e.putFloat(k, v)
                    is String -> e.putString(k, v)
                    is Set<*> -> e.putStringSet(k, v as Set<String>)
                }
            }
            e.commit()
        }.all { it }

    private fun validateSettings(prefs: Map<String, Map<String, Any>>) {
        val notifications = prefs["notify_settings"].orEmpty()
        val app = prefs["app_settings"].orEmpty()
        val badToggle = listOf("reminders", "morning", "evening").any { it in notifications && notifications[it] !is Boolean }
        val badTime = listOf("morning_min", "evening_min").any { key ->
            notifications[key]?.let { it !is Int || it !in 0..1439 } == true
        }
        val badDefault = notifications["default_reminder"]?.let { it !is Int || it !in -1..1439 } == true
        val badRetention = app["keep_completed_days"]?.let { it !is Int || (it != -1 && it <= 0) } == true
        if (badToggle || badTime || badDefault || badRetention) throw BackupException("The backup contains invalid settings")
    }

    suspend fun clearRestoreStaging() = withContext(Dispatchers.IO) {
        operations.withLock { staging.deleteRecursively() }
    }

    private suspend fun safetyCopy() {
        val dir = File(files, "backups").apply { mkdirs() }
        val draft = File(staging, "before-restore.tmp")
        val manifest = draft.outputStream().use { writeSnapshot(it) }
        if (BackupFormat.verify(draft.inputStream()) != manifest ||
            !draft.renameTo(File(dir, "before-restore-${stamp()}-${UUID.randomUUID()}.zip"))
        ) throw BackupException("Couldn't save and verify the undo backup")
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
        if (tree != null) context.contentResolver.takePersistableUriPermission(tree, flags)
        if (old != null && old != tree) runCatching { context.contentResolver.releasePersistableUriPermission(old, flags) }
        BackupSettings.setFolder(context, tree)
        BackupSettings.setAutoResult(context, BackupSettings.lastAuto(context), null)
        BackupWorker.schedule(context, tree != null)
    }

    /** One automatic backup into the chosen folder, keeping the newest [AUTO_KEEP]. */
    suspend fun autoBackup(): Boolean = withContext(Dispatchers.IO) { operations.withLock { writeAutoBackup() } }

    private suspend fun writeAutoBackup(): Boolean {
        val tree = BackupSettings.folder(context) ?: return true
        return try {
            val resolver = context.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(resolver, parent, "application/zip", "$AUTO_PREFIX${stamp()}.zip")
                ?: throw BackupException("Couldn't write to the backup folder")
            try {
                writeVerified(doc)
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, doc) }
                throw e
            }
            prune(tree)
            BackupSettings.setAutoResult(context, System.currentTimeMillis(), null)
            true
        } catch (e: CancellationException) {
            throw e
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

        private fun stamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss-SSS"))

        /** Suggested name for "Back up now". */
        fun suggestedName(): String = "$AUTO_PREFIX${stamp()}.zip"

        @Volatile private var instance: BackupManager? = null
        fun get(context: Context): BackupManager = instance ?: synchronized(this) {
            instance ?: BackupManager(context.applicationContext).also { instance = it }
        }
    }
}
