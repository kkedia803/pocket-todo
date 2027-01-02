package io.github.kkedia803.pockettodo.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoBackupCleanupTest {
    private fun auto(day: Int) = "pocket-todo-auto-2027-01-%02d-030000-000.zip".format(day)

    @Test fun onlyAutomaticBackupsPastTheNewestSevenExpire() {
        val names = (1..9).map(::auto).shuffled()
        assertEquals(listOf(auto(2), auto(1)), BackupManager.expired(names))
    }

    @Test fun manualBackupsAndOtherFilesNeverExpire() {
        val manual = (1..20).map { "todo-backup-2026-12-%02d-120000-000.zip".format(it) }
        val others = listOf(BackupManager.suggestedName(), "photos.zip", "pocket-todo-auto-notes.txt")
        assertEquals(emptyList<String>(), BackupManager.expired(manual + others + (1..7).map(::auto)))
    }
}
