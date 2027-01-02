package io.github.kkedia803.pockettodo.backup

import io.github.kkedia803.pockettodo.data.AppSettings
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import io.github.kkedia803.pockettodo.BuildConfig
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.MediaFiles
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TodoDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.coroutines.coroutineContext

data class RestoreResult(val manifest: BackupManifest, val missingFiles: Int, val settingsRestored: Boolean)

/** A restore outlives the screen that started it, so its progress is kept here. */
sealed interface RestoreState {
    data object Idle : RestoreState
    data object Running : RestoreState
    data class Done(val result: RestoreResult) : RestoreState
    data class Failed(val message: String) : RestoreState
}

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

    /** The automatic backup being written now; still set on the next run only if the app was killed. */
    internal fun unfinished(c: Context): Uri? = p(c).getString("unfinished", null)?.let(Uri::parse)
    internal fun setUnfinished(c: Context, uri: Uri?) = p(c).edit().putString("unfinished", uri?.toString()).commit()

    /** Notes that Android stopped the backup the user asked for into [uri], so its next attempt can say so. */
    internal fun setStopped(c: Context, uri: Uri) = p(c).edit().putString("stopped", uri.toString()).commit()
    internal fun takeStopped(c: Context, uri: Uri): Boolean {
        if (p(c).getString("stopped", null) != uri.toString()) return false
        p(c).edit().remove("stopped").apply()
        return true
    }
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

    private data class Rows(val tasks: List<Task>, val ideas: List<Idea>, val attachments: List<Attachment>)

    private suspend fun rows() = Rows(db.taskDao().getAll(), db.ideaDao().getAll(), db.attachmentDao().getAll())

    /**
     * Writes [rows] and the files they refer to. Call inside [MediaFiles.keepWhile], started before
     * the rows were read, and outside any transaction so the app stays usable.
     */
    private suspend fun writeSnapshot(out: OutputStream, rows: Rows): BackupManifest {
        val (tasks, ideas, attachments) = rows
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
        val job = coroutineContext
        BackupFormat.write(out, manifest, BackupData(tasks, ideas, attachments, prefs), payload) { job.ensureActive() }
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

    private suspend fun writeVerified(uri: Uri): BackupManifest = MediaFiles.keepWhile {
        val resolver = context.contentResolver
        val out = resolver.openOutputStream(uri, "wt") ?: throw BackupException("Couldn't open that location")
        val manifest = out.use { writeSnapshot(it, db.withTransaction { rows() }) }
        val input = resolver.openInputStream(uri) ?: throw BackupException("Couldn't reopen the backup to verify it")
        val job = coroutineContext
        if (input.use { BackupFormat.verify(it) { job.ensureActive() } } != manifest) {
            throw BackupException("The written backup couldn't be verified")
        }
        manifest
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
                    var oldPaths: List<String>? = null
                    var attempt = 0
                    while (oldPaths == null) {
                        if (++attempt > 3) throw BackupException("Your data kept changing. Try the restore again.")
                        // The undo copy is written without blocking the app; replace only if nothing changed since.
                        val (copied, copy) = safetyCopy()
                        oldPaths = db.withTransaction {
                        if (rows() != copied) {
                            copy.delete()
                            return@withTransaction null
                        }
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
                    }
                    pruneSafetyCopies()
                    oldPaths.orEmpty().filter(BackupFormat::isSafePath).forEach { MediaFiles.delete(File(files, it)) }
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
        val badStyle = app["simple_list"]?.let { it !is Boolean } == true
        val badTheme = app["theme"]?.let { value -> AppSettings.Theme.entries.none { it.key == value } } == true
        if (badToggle || badTime || badDefault || badRetention || badStyle || badTheme) throw BackupException("The backup contains invalid settings")
    }

    suspend fun clearRestoreStaging() = withContext(Dispatchers.IO) {
        operations.withLock { staging.deleteRecursively() }
    }

    private suspend fun safetyCopy(): Pair<Rows, File> = MediaFiles.keepWhile {
        val dir = File(files, "backups").apply { mkdirs() }
        val draft = File(staging, "before-restore.tmp")
        val rows = db.withTransaction { rows() }
        val manifest = draft.outputStream().use { writeSnapshot(it, rows) }
        val copy = File(dir, "before-restore-${stamp()}-${UUID.randomUUID()}.zip")
        if (draft.inputStream().use { BackupFormat.verify(it) } != manifest || !draft.renameTo(copy)) {
            throw BackupException("Couldn't save and verify the undo backup")
        }
        rows to copy
    }

    private fun pruneSafetyCopies() {
        File(files, "backups").listFiles { f -> f.name.startsWith("before-restore-") }
            ?.sortedByDescending { it.name }?.drop(SAFETY_KEEP)?.forEach { it.delete() }
    }

    // ------------------------------------------------------------------ restore in the background

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val restoring = MutableStateFlow<RestoreState>(RestoreState.Idle)
    val restoreState: StateFlow<RestoreState> = restoring

    /** Restores independently of the calling screen, so rotating or leaving it changes nothing. */
    fun startRestore(uri: Uri) {
        if (!restoring.compareAndSet(RestoreState.Idle, RestoreState.Running)) return
        appScope.launch {
            restoring.value = try {
                RestoreState.Done(restore(uri))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RestoreState.Failed(failureMessage(e))
            }
        }
    }

    /** The screen has shown the outcome. */
    fun restoreShown() {
        if (restoring.value != RestoreState.Running) restoring.value = RestoreState.Idle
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

    /**
     * Android may refuse to let a background job run for long, so a large backup can be cut off.
     * Call while the app is on screen: if the daily backup is overdue, it runs now.
     */
    fun catchUpAutoBackup(now: Long = System.currentTimeMillis()) {
        if (BackupSettings.folder(context) != null && now - BackupSettings.lastAuto(context) > OVERDUE_MILLIS) {
            BackupWorker.runNow(context)
        }
    }

    /** One automatic backup into the chosen folder, keeping the newest [AUTO_KEEP]. */
    suspend fun autoBackup(): Boolean = withContext(Dispatchers.IO) { operations.withLock { writeAutoBackup() } }

    private suspend fun writeAutoBackup(): Boolean {
        val tree = BackupSettings.folder(context) ?: return true
        return try {
            val resolver = context.contentResolver
            // Left over from a run that was killed: it is incomplete and must not count towards the kept copies.
            BackupSettings.unfinished(context)?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            BackupSettings.setUnfinished(context, null)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val doc = DocumentsContract.createDocument(resolver, parent, "application/zip", "$AUTO_PREFIX${stamp()}.zip")
                ?: throw BackupException("Couldn't write to the backup folder")
            BackupSettings.setUnfinished(context, doc)
            try {
                writeVerified(doc)
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, doc) }
                BackupSettings.setUnfinished(context, null)
                throw e
            }
            BackupSettings.setUnfinished(context, null)
            prune(tree)
            BackupSettings.setAutoResult(context, System.currentTimeMillis(), null)
            true
        } catch (e: CancellationException) {
            BackupSettings.setAutoResult(context, BackupSettings.lastAuto(context), "Backup was interrupted. It runs again when you open the app.")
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
                ours += name to c.getString(0)
            }
        }
        val old = expired(ours.map { it.first }).toSet()
        ours.filter { it.first in old }.forEach { (_, id) ->
            runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }

    companion object {
        const val AUTO_KEEP = 7
        private const val SAFETY_KEEP = 3
        private const val OVERDUE_MILLIS = 24 * 3600_000L

        fun failureMessage(e: Exception): String =
            (e as? BackupException)?.message ?: "Something went wrong: ${e.message ?: e.javaClass.simpleName}"
        // Different names, so clean-up of automatic backups can never take one the user made.
        private const val AUTO_PREFIX = "pocket-todo-auto-"
        private const val MANUAL_PREFIX = "todo-backup-"

        /** Of the file names in the backup folder, the automatic backups past the newest [AUTO_KEEP]. */
        internal fun expired(names: List<String>): List<String> =
            names.filter { it.startsWith(AUTO_PREFIX) && it.endsWith(".zip") }.sortedDescending().drop(AUTO_KEEP)

        private fun stamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss-SSS"))

        /** Suggested name for "Back up now". */
        fun suggestedName(): String = "$MANUAL_PREFIX${stamp()}.zip"

        @Volatile private var instance: BackupManager? = null
        fun get(context: Context): BackupManager = instance ?: synchronized(this) {
            instance ?: BackupManager(context.applicationContext).also { instance = it }
        }
    }
}
