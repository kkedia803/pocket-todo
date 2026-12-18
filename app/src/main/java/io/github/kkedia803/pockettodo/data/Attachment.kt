package io.github.kkedia803.pockettodo.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** What an attachment belongs to. */
enum class OwnerType { TASK, IDEA }

/** Kind of media; also the sub-folder it lives in under files/media/. */
enum class MediaKind(val folder: String, val label: String) {
    IMAGE("images", "Photo"),
    VIDEO("videos", "Video"),
    AUDIO("audio", "Audio"),
    FILE("files", "File");

    companion object {
        fun fromMime(mime: String?): MediaKind = when {
            mime == null -> FILE
            mime.startsWith("image/") -> IMAGE
            mime.startsWith("video/") -> VIDEO
            mime.startsWith("audio/") -> AUDIO
            else -> FILE
        }
    }
}

/**
 * A photo, video, audio clip or file attached to a task or an idea.
 * The file itself is a private copy in files/media/<kind>/<fileName>.
 */
@Entity(tableName = "attachments", indices = [Index(value = ["ownerType", "ownerId"])])
data class Attachment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerType: OwnerType,
    val ownerId: Long,
    val kind: MediaKind,
    /** File name inside files/media/<kind.folder>/. */
    val fileName: String,
    val mimeType: String,
    /** Original name, shown to the user. */
    val displayName: String,
    val sizeBytes: Long,
    /** For audio and video; 0 otherwise. */
    val durationMs: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
) {
    /** Path relative to the app's files dir; also the path inside a backup zip. */
    val relativePath get() = "media/${kind.folder}/$fileName"
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments ORDER BY createdAt")
    fun observeAll(): Flow<List<Attachment>>

    @Query("SELECT * FROM attachments ORDER BY createdAt")
    suspend fun getAll(): List<Attachment>

    @Query("SELECT * FROM attachments WHERE ownerType = :type AND ownerId = :ownerId ORDER BY createdAt")
    fun observeFor(type: OwnerType, ownerId: Long): Flow<List<Attachment>>

    @Query("SELECT * FROM attachments WHERE ownerType = :type AND ownerId = :ownerId ORDER BY createdAt")
    suspend fun getFor(type: OwnerType, ownerId: Long): List<Attachment>

    @Insert
    suspend fun insert(attachment: Attachment): Long

    @Delete
    suspend fun delete(attachment: Attachment)

    /** Recurring tasks: attachments follow the task to its next occurrence (and back on undo). */
    @Query("UPDATE attachments SET ownerId = :to WHERE ownerType = :type AND ownerId = :from")
    suspend fun reassign(type: OwnerType, from: Long, to: Long)

    @Query("DELETE FROM attachments")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(attachments: List<Attachment>)
}
