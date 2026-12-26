package io.github.kkedia803.pockettodo.media

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kkedia803.pockettodo.data.MediaKind
import io.github.kkedia803.pockettodo.ideas.IdeaRecorder
import kotlinx.coroutines.launch
import java.io.File

/**
 * The parts of adding media that take time: copying files in and recording audio. A ViewModel
 * outlives rotation and theme changes, so neither is interrupted by them.
 */
class PickerViewModel(context: Context) : ViewModel() {
    // The application context, so holding it leaks no screen.
    @SuppressLint("StaticFieldLeak")
    private val app = context.applicationContext
    private val repo = MediaRepository.get(app)

    /** Copied in and waiting for the screen to take them. */
    val ready = mutableStateListOf<StagedMedia>()
    var busy by mutableIntStateOf(0)
        private set

    val recorder = IdeaRecorder(app)
    var recording by mutableStateOf(false)

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        busy += uris.size
        viewModelScope.launch {
            uris.forEach { uri ->
                runCatching { repo.import(uri) }
                    .onSuccess { ready.add(it) }
                    .onFailure { Toast.makeText(app, "Couldn't add that file", Toast.LENGTH_SHORT).show() }
                busy -= 1
            }
        }
    }

    /** The screen is gone for good: nothing will claim these. */
    override fun onCleared() {
        recorder.cancel()
        repo.discard(ready.toList())
        ready.clear()
    }
}

/** Keeps a draft's not-yet-saved attachments across recreation. */
val stagedMediaSaver = listSaver<List<StagedMedia>, ArrayList<String>>(
    save = { list ->
        list.map {
            arrayListOf(it.file.path, it.kind.name, it.mimeType, it.displayName, it.sizeBytes.toString(), it.durationMs.toString())
        }
    },
    restore = { saved ->
        saved.map { f -> StagedMedia(File(f[0]), MediaKind.valueOf(f[1]), f[2], f[3], f[4].toLong(), f[5].toLong()) }
    },
)
