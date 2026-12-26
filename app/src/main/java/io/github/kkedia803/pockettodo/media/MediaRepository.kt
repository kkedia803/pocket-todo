package io.github.kkedia803.pockettodo.media

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.MediaFiles
import io.github.kkedia803.pockettodo.data.MediaKind
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.data.TodoDatabase
import io.github.kkedia803.pockettodo.data.StorageLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * A file copied into private storage but not yet linked to a task or idea (e.g. while the
 * quick-add or share sheet is still open). [MediaRepository.discard] removes it on cancel.
 */
data class StagedMedia(
    val file: File,
    val kind: MediaKind,
    val mimeType: String,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
)

/** Per-kind storage use, for the settings page. */
data class MediaUsage(val bytes: Map<MediaKind, Long>, val voiceIdeasBytes: Long) {
    val total get() = bytes.values.sum() + voiceIdeasBytes
}

/**
 * Attachments: private copies under files/media/{images,videos,audio,files}.
 * Copy-in (never link) so files keep working after the original moves or a share grant expires.
 */
class MediaRepository private constructor(private val context: Context) {

    private val dao = TodoDatabase.get(context).attachmentDao()

    val mediaRoot: File get() = File(context.filesDir, MEDIA_DIR)
    fun dir(kind: MediaKind): File = File(mediaRoot, kind.folder).apply { mkdirs() }
    fun file(a: Attachment): File = File(context.filesDir, a.relativePath)

    fun observeFor(type: OwnerType, id: Long): Flow<List<Attachment>> = dao.observeFor(type, id)
    fun observeAll(): Flow<List<Attachment>> = dao.observeAll()

    // ---------------------------------------------------------------- import

    /** Copies a content:// or file:// item into private storage. Runs on IO. */
    suspend fun import(uri: Uri, onProgress: (Float) -> Unit = {}): StagedMedia {
        var partial: File? = null
        try {
            return withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: guessMime(uri.lastPathSegment) ?: "application/octet-stream"
                val (name, declaredSize) = queryNameAndSize(resolver, uri)
                val kind = MediaKind.fromMime(mime)
                val directory = dir(kind)
                val sizeMessage = "Attachments are limited to ${StorageLimits.MAX_FILE_MIB} MiB each"
                val spaceMessage = "Not enough free space to import this file"
                check(declaredSize <= StorageLimits.MAX_FILE_BYTES) { sizeMessage }
                check(StorageLimits.hasSpace(directory, declaredSize.coerceAtLeast(0))) { spaceMessage }
                val target = newFile(kind, extensionFor(mime, name)).also { partial = it }
                val input = resolver.openInputStream(uri) ?: error("Couldn't open the shared file")
                input.use { inp ->
                    target.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        while (true) {
                            ensureActive()
                            val count = inp.read(buffer)
                            if (count < 0) break
                            copied += count
                            check(copied <= StorageLimits.MAX_FILE_BYTES) { sizeMessage }
                            check(StorageLimits.hasSpace(directory, count.toLong())) { spaceMessage }
                            out.write(buffer, 0, count)
                            if (declaredSize > 0) onProgress((copied.toFloat() / declaredSize).coerceAtMost(1f))
                        }
                    }
                }
                StagedMedia(target, kind, mime, name ?: target.name, target.length(), durationOf(target, kind))
            }
        } catch (e: Exception) {
            withContext(NonCancellable + Dispatchers.IO) { partial?.delete() }
            throw e
        }
    }

    /** For things we create ourselves (camera photo, recorded audio): a fresh empty target file. */
    fun newFile(kind: MediaKind, ext: String): File = File(dir(kind), "${kind.name.lowercase()}-${UUID.randomUUID()}$ext")

    /** Wraps a file we wrote ourselves (camera, recorder) as a staged item. */
    fun stage(file: File, kind: MediaKind, mime: String, displayName: String): StagedMedia =
        StagedMedia(file, kind, mime, displayName, file.length(), durationOf(file, kind))

    suspend fun attach(staged: List<StagedMedia>, type: OwnerType, ownerId: Long) {
        staged.forEach { s ->
            dao.insert(
                Attachment(
                    ownerType = type, ownerId = ownerId, kind = s.kind, fileName = s.file.name,
                    mimeType = s.mimeType, displayName = s.displayName, sizeBytes = s.sizeBytes, durationMs = s.durationMs,
                )
            )
        }
    }

    /** Throw away copies that never got attached (sheet cancelled). */
    fun discard(staged: List<StagedMedia>) = staged.forEach { it.file.delete() }

    // ---------------------------------------------------------------- delete / move

    suspend fun delete(a: Attachment) {
        dao.delete(a)
        withContext(Dispatchers.IO) { MediaFiles.delete(file(a)) }
    }

    suspend fun deleteFor(type: OwnerType, ownerId: Long) {
        dao.getFor(type, ownerId).forEach { delete(it) }
    }

    suspend fun reassign(type: OwnerType, from: Long, to: Long) = dao.reassign(type, from, to)

    /**
     * Deletes media files that no attachment points to and that are older than a day
     * (left behind if the app was killed while a sheet was open). Never touches fresh files.
     */
    suspend fun sweepOrphans(now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val known = dao.getAll().map { it.relativePath }.toHashSet()
        val recordings = TodoDatabase.get(context).ideaDao().getAll().mapNotNull { it.audioFile }.toHashSet()
        var removed = 0
        MediaKind.entries.forEach { kind ->
            dir(kind).listFiles()?.forEach { f ->
                val rel = "$MEDIA_DIR/${kind.folder}/${f.name}"
                if (rel !in known && now - f.lastModified() > 24 * 3600_000L) { if (MediaFiles.delete(f)) removed++ }
            }
        }
        File(context.filesDir, "ideas").listFiles()?.forEach { file ->
            if (file.isFile && file.name !in recordings && now - file.lastModified() > 24 * 3600_000L && MediaFiles.delete(file)) {
                removed++
            }
        }
        removed
    }

    suspend fun usage(): MediaUsage = withContext(Dispatchers.IO) {
        val byKind = MediaKind.entries.associateWith { k -> dir(k).listFiles()?.sumOf { it.length() } ?: 0L }
        val voice = File(context.filesDir, "ideas").listFiles()?.sumOf { it.length() } ?: 0L
        MediaUsage(byKind, voice)
    }

    // ---------------------------------------------------------------- helpers

    private fun queryNameAndSize(resolver: ContentResolver, uri: Uri): Pair<String?, Long> {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri.lastPathSegment to (uri.path?.let { File(it).length() } ?: -1L)
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null to -1L
                val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { c.getString(it) }
                val s = c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getLong(it) } ?: -1L
                n to s
            }
        }.getOrNull() ?: (null to -1L)
    }

    private fun durationOf(file: File, kind: MediaKind): Long {
        if (kind != MediaKind.AUDIO && kind != MediaKind.VIDEO) return 0
        return runCatching {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally { r.release() }
        }.getOrDefault(0L)
    }

    companion object {
        const val MEDIA_DIR = "media"

        fun guessMime(name: String?): String? =
            name?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.isNotEmpty() }
                ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }

        /** Keeps a sensible extension so other apps can open the copy. */
        fun extensionFor(mime: String, name: String?): String {
            val fromName = name?.substringAfterLast('.', "")?.lowercase()?.takeIf {
                it.length in 1..5 && it.all { c -> c in 'a'..'z' || c in '0'..'9' }
            }
            val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            return (fromName ?: fromMime)?.let { ".$it" } ?: ""
        }

        @Volatile private var instance: MediaRepository? = null

        fun get(context: Context): MediaRepository = instance ?: synchronized(this) {
            instance ?: MediaRepository(context.applicationContext).also { instance = it }
        }
    }
}
