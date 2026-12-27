package io.github.kkedia803.pockettodo.device

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.kkedia803.pockettodo.backup.BackupManager
import io.github.kkedia803.pockettodo.data.IdeaRepository
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TodoDatabase
import io.github.kkedia803.pockettodo.media.MediaRepository
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf

val app: Application get() = ApplicationProvider.getApplicationContext()

/**
 * Each Robolectric test gets a fresh app, but the singletons would keep the previous one's
 * database. Put this first in the rule chain.
 */
class FreshApp : ExternalResource() {
    override fun before() {
        listOf(TodoDatabase::class.java, TaskRepository::class.java, IdeaRepository::class.java,
            MediaRepository::class.java, BackupManager::class.java).forEach { type ->
            type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
    }
}
