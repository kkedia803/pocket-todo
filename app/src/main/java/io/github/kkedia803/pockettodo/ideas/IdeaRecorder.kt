package io.github.kkedia803.pockettodo.ideas

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

/** Thin wrapper around MediaRecorder: mono AAC in .m4a, small files (~0.5 MB per minute). */
class IdeaRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var startedAt = 0L
    var file: File? = null
        private set

    val isRecording get() = recorder != null
    val elapsedMs get() = if (recorder != null) SystemClock.elapsedRealtime() - startedAt else 0L

    fun start(output: File) {
        stopQuietly()
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioChannels(1)
        r.setAudioSamplingRate(44_100)
        r.setAudioEncodingBitRate(64_000)
        r.setOutputFile(output.absolutePath)
        r.prepare()
        r.start()
        recorder = r
        file = output
        startedAt = SystemClock.elapsedRealtime()
    }

    /** 0..1 loudness since the last call, for the level meter. */
    fun level(): Float {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (amp / 20_000f).coerceIn(0f, 1f)
    }

    /** Stops and returns the duration, or null if nothing usable was recorded. */
    fun stop(): Long? {
        val r = recorder ?: return null
        val duration = elapsedMs
        recorder = null
        val ok = runCatching { r.stop() }.isSuccess // throws if stopped right after start
        r.release()
        if (!ok || duration < MIN_MS) { file?.delete(); file = null; return null }
        return duration
    }

    /** Stops and throws the recording away. */
    fun cancel() {
        stopQuietly()
        file?.delete()
        file = null
    }

    private fun stopQuietly() {
        recorder?.let { runCatching { it.stop() }; it.release() }
        recorder = null
    }

    companion object {
        const val MIN_MS = 700L
        const val MAX_MS = 10 * 60_000L
    }
}
