package io.github.kkedia803.pockettodo.data

import android.content.Context
import io.github.kkedia803.pockettodo.media.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Ideas + their audio files. Ideas are never shown on the widget, so no widget refresh here. */
class IdeaRepository private constructor(private val context: Context) {

    private val dao = TodoDatabase.get(context).ideaDao()

    fun observeAll(): Flow<List<Idea>> = dao.observeAll()

    /** Where voice notes are kept: private app storage, removed with the app. */
    fun audioDir(): File = File(context.filesDir, "ideas").apply { mkdirs() }

    fun audioFile(idea: Idea): File? = idea.audioFile?.let { File(audioDir(), it) }

    /** A fresh file for a new recording. */
    fun newRecordingFile(): File = File(audioDir(), "idea-${UUID.randomUUID()}.m4a")

    /** A text idea, a media-only idea, or both. Returns null when there is nothing to save. */
    suspend fun add(text: String, staged: List<io.github.kkedia803.pockettodo.media.StagedMedia>): Long? {
        if (text.isBlank() && staged.isEmpty()) return null
        val id = dao.insert(Idea(text = text.trim()))
        MediaRepository.get(context).attach(staged, OwnerType.IDEA, id)
        return id
    }

    suspend fun addText(text: String): Long? {
        val t = text.trim()
        if (t.isEmpty()) return null
        return dao.insert(Idea(text = t))
    }

    suspend fun addVoice(file: File, durationMs: Long, note: String = ""): Long =
        dao.insert(Idea(text = note.trim(), audioFile = file.name, durationMs = durationMs))

    suspend fun updateText(id: Long, text: String) {
        val idea = dao.getById(id) ?: return
        // A text-only idea with its text removed (and nothing attached) would be empty: delete it instead.
        val hasMedia = TodoDatabase.get(context).attachmentDao().getFor(OwnerType.IDEA, id).isNotEmpty()
        if (text.isBlank() && !idea.isVoice && !hasMedia) delete(idea) else dao.update(idea.copy(text = text.trim()))
    }

    suspend fun delete(idea: Idea) {
        MediaRepository.get(context).deleteFor(OwnerType.IDEA, idea.id)
        dao.delete(idea)
        withContext(Dispatchers.IO) { audioFile(idea)?.let(MediaFiles::delete) }
    }

    companion object {
        @Volatile private var instance: IdeaRepository? = null

        fun get(context: Context): IdeaRepository = instance ?: synchronized(this) {
            instance ?: IdeaRepository(context.applicationContext).also { instance = it }
        }
    }
}
