package io.github.kkedia803.pockettodo.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

class ImportLimitsTest {
    private val mb = 1024L * 1024

    private fun problem(block: () -> Unit): ImportProblem? =
        try { block(); null } catch (e: ImportException) { e.problem }

    @Test fun declaredSizeOverTheCapIsRefusedBeforeCopying() {
        assertEquals(ImportProblem.TOO_LARGE, problem { ImportLimits.checkBeforeCopy("a.mp4", 600 * mb, usableSpace = 10_000 * mb) })
    }

    @Test fun notEnoughFreeSpaceIsRefused() {
        // 300 MB file + 100 MB headroom needs 400 MB free.
        assertEquals(ImportProblem.NO_SPACE, problem { ImportLimits.checkBeforeCopy("a.mp4", 300 * mb, usableSpace = 399 * mb) })
        assertEquals(null, problem { ImportLimits.checkBeforeCopy("a.mp4", 300 * mb, usableSpace = 400 * mb) })
    }

    @Test fun unknownSizeStillNeedsHeadroom() {
        assertEquals(ImportProblem.NO_SPACE, problem { ImportLimits.checkBeforeCopy(null, -1, usableSpace = 50 * mb) })
        assertEquals(null, problem { ImportLimits.checkBeforeCopy(null, -1, usableSpace = 150 * mb) })
    }

    @Test fun copyReportsProgressAndReturnsTheSize() {
        val data = ByteArray(200_000) { it.toByte() }
        val out = ByteArrayOutputStream()
        val seen = mutableListOf<Long>()
        val n = ImportLimits.copy(ByteArrayInputStream(data), out, "x") { seen += it }
        assertEquals(200_000L, n)
        assertTrue(out.toByteArray().contentEquals(data))
        assertEquals(200_000L, seen.last())
    }

    /** A sender can omit or understate the size: an endless stream must still be cut off. */
    @Test fun endlessStreamStopsAtTheCap() {
        val endless = object : InputStream() {
            override fun read() = 1
            override fun read(b: ByteArray, off: Int, len: Int): Int { java.util.Arrays.fill(b, off, off + len, 1); return len }
        }
        val out = ByteArrayOutputStream()
        try {
            ImportLimits.copy(endless, out, "x", maxBytes = 1 * mb)
            fail("should have stopped")
        } catch (e: ImportException) {
            assertEquals(ImportProblem.TOO_LARGE, e.problem)
            assertTrue(out.size() <= 1 * mb) // never wrote past the cap
        }
    }

    @Test fun diskFullIsRecognised() {
        assertTrue(ImportLimits.isOutOfSpace(IOException("write failed: ENOSPC (No space left on device)")))
        assertTrue(ImportLimits.isOutOfSpace(IOException("No space left on device")))
        assertFalse(ImportLimits.isOutOfSpace(IOException("Connection reset")))
        assertFalse(ImportLimits.isOutOfSpace(IOException()))
    }
}
