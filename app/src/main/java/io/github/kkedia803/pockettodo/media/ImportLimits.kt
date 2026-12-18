package io.github.kkedia803.pockettodo.media

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

enum class ImportProblem { TOO_LARGE, NO_SPACE, UNREADABLE }

/** Why a file couldn't be added. The numbers let the UI word the message ([userMessage] in MediaUi). */
class ImportException(
    val problem: ImportProblem,
    val displayName: String? = null,
    val sizeBytes: Long = -1,
    val limitBytes: Long = -1,
) : Exception("$problem ${displayName.orEmpty()} size=$sizeBytes limit=$limitBytes")

/**
 * Limits for copying outside files into the app, kept free of Android types so they can be unit-tested.
 * Without them a huge share could fill the phone, or an endless stream could never finish.
 */
object ImportLimits {
    /** Largest single file we'll copy in (a minute or two of 4K video fits). */
    const val MAX_FILE_BYTES = 500L * 1024 * 1024

    /** Most files accepted from one share or one picker result. */
    const val MAX_FILES_PER_BATCH = 20

    /** Free space that must remain on the phone after the copy. */
    const val SPACE_HEADROOM = 100L * 1024 * 1024

    /**
     * Checks the size the sender declares (-1 if unknown) before any bytes are copied.
     * @throws ImportException TOO_LARGE or NO_SPACE
     */
    fun checkBeforeCopy(
        name: String?,
        declaredSize: Long,
        usableSpace: Long,
        maxBytes: Long = MAX_FILE_BYTES,
        headroom: Long = SPACE_HEADROOM,
    ) {
        if (declaredSize > maxBytes) throw ImportException(ImportProblem.TOO_LARGE, name, declaredSize, maxBytes)
        val needed = maxOf(declaredSize, 0L) + headroom
        if (usableSpace < needed) throw ImportException(ImportProblem.NO_SPACE, name, declaredSize, needed)
    }

    /**
     * Copies [input] to [output], giving up once more than [maxBytes] have been read (a sender's declared size
     * can be missing or wrong). [onCopied] gets the running total and may throw to cancel.
     * @return bytes copied
     * @throws ImportException TOO_LARGE
     */
    fun copy(
        input: InputStream,
        output: OutputStream,
        name: String? = null,
        maxBytes: Long = MAX_FILE_BYTES,
        onCopied: (Long) -> Unit = {},
    ): Long {
        val buf = ByteArray(64 * 1024)
        var copied = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            copied += n
            if (copied > maxBytes) throw ImportException(ImportProblem.TOO_LARGE, name, copied, maxBytes)
            output.write(buf, 0, n)
            onCopied(copied)
        }
        return copied
    }

    /** True when a write failed because the disk is full. */
    fun isOutOfSpace(e: IOException): Boolean {
        val m = e.message ?: return false
        return m.contains("ENOSPC") || m.contains("No space left", ignoreCase = true)
    }
}
