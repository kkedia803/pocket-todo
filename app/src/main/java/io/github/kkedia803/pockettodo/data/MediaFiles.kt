package io.github.kkedia803.pockettodo.data

import java.io.File

/**
 * Deleting saved media goes through here. A saved file never changes, so a backup only needs
 * the files it listed to stay on disk until it has read them: deletes wait until then.
 * (If the app dies first, the orphan sweep removes them later.)
 */
object MediaFiles {
    private var readers = 0
    private val postponed = mutableSetOf<File>()

    /** Returns true when the file is gone or will be once current readers finish. */
    @Synchronized
    fun delete(file: File): Boolean {
        if (readers == 0) return file.delete()
        return postponed.add(file)
    }

    suspend fun <T> keepWhile(block: suspend () -> T): T {
        synchronized(this) { readers++ }
        try {
            return block()
        } finally {
            synchronized(this) {
                if (--readers == 0) {
                    postponed.forEach { it.delete() }
                    postponed.clear()
                }
            }
        }
    }
}
