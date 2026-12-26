package io.github.kkedia803.pockettodo.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.kkedia803.pockettodo.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Writes a backup: the daily one into the chosen folder, or (with [KEY_URI]) the one the user
 * just asked for. Running here rather than in a screen means rotating or leaving doesn't stop it.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val manager = BackupManager.get(applicationContext)
        val target = inputData.getString(KEY_URI)?.let(Uri::parse)
        if (target == null && inputData.getBoolean(KEY_PERIODIC, false) && backedUpRecently()) return Result.success()
        goForeground()
        if (target == null) {
            return when {
                manager.autoBackup() -> Result.success()
                runAttemptCount < MAX_RETRIES -> Result.retry()
                else -> Result.failure()
            }
        }
        val result = try {
            val m = manager.backupTo(target)
            Result.success(workDataOf(KEY_TASKS to m.tasks, KEY_IDEAS to m.ideas, KEY_FILES to m.files))
        } catch (e: CancellationException) {
            throw e // stopped, not finished: keep the access so it can run again
        } catch (e: Exception) {
            Result.failure(workDataOf(KEY_ERROR to BackupManager.failureMessage(e)))
        }
        // Android limits how many of these an app may hold.
        runCatching { applicationContext.contentResolver.releasePersistableUriPermission(target, ACCESS) }
        return result
    }

    private fun backedUpRecently() =
        System.currentTimeMillis() - BackupSettings.lastAuto(applicationContext) < TimeUnit.HOURS.toMillis(12)

    /**
     * Removes the usual 10 minute limit. Android 12+ may refuse when the app is not on screen;
     * the backup then runs as an ordinary job.
     */
    private suspend fun goForeground() {
        try {
            setForeground(foregroundInfo())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun foregroundInfo(): ForegroundInfo {
        applicationContext.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Backups", NotificationManager.IMPORTANCE_LOW))
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_todo)
            .setContentTitle("Backing up Pocket Todo")
            .setOngoing(true)
            .setProgress(0, 0, true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val DAILY = "auto-backup"
        private const val ON_DEMAND = "auto-backup-now"
        private const val MANUAL = "manual-backup"
        private const val CHANNEL = "backup"
        private const val NOTIFICATION_ID = 3
        private const val MAX_RETRIES = 3
        private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        private const val KEY_URI = "uri"
        private const val KEY_PERIODIC = "periodic"
        private const val KEY_TASKS = "tasks"
        private const val KEY_IDEAS = "ideas"
        private const val KEY_FILES = "files"
        private const val KEY_ERROR = "error"

        fun schedule(context: Context, on: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!on) {
                wm.cancelUniqueWork(DAILY)
                wm.cancelUniqueWork(ON_DEMAND)
                return
            }
            val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .setInputData(workDataOf(KEY_PERIODIC to true))
                .build()
            wm.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** Backs up into the chosen folder right away. Does nothing if that is already queued. */
        fun runNow(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(ON_DEMAND, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<BackupWorker>().build())
        }

        /** Backs up into a document the user just created. */
        fun backupNow(context: Context, uri: Uri): UUID {
            // Keep access even if the app is closed before the job runs; not every provider allows it.
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, ACCESS)
            }
            val request = OneTimeWorkRequestBuilder<BackupWorker>()
                .setInputData(Data.Builder().putString(KEY_URI, uri.toString()).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(MANUAL, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
            return request.id
        }

        fun manualBackups(context: Context): Flow<List<WorkInfo>> =
            WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(MANUAL)

        /** What to tell the user about a finished manual backup. */
        fun outcome(info: WorkInfo): String {
            if (info.state != WorkInfo.State.SUCCEEDED) return info.outputData.getString(KEY_ERROR) ?: "Backup didn't finish"
            fun count(key: String, noun: String) = info.outputData.getInt(key, 0).let { "$it $noun" + if (it == 1) "" else "s" }
            return "Backed up " + listOf(count(KEY_TASKS, "task"), count(KEY_IDEAS, "idea"), count(KEY_FILES, "file")).joinToString(", ")
        }
    }
}
