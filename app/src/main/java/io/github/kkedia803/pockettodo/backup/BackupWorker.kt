package io.github.kkedia803.pockettodo.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Writes a backup: the daily one into the chosen folder, or (with [KEY_URI]) the one the user
 * just asked for. Running here rather than in a screen means rotating or leaving doesn't stop it.
 * It is an ordinary job: when the phone is busy, Android may stop it after 10 minutes. A daily one is tried
 * again when the app is opened.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val manager = BackupManager.get(applicationContext)
        val target = inputData.getString(KEY_URI)?.let(Uri::parse)
        if (target == null && inputData.getBoolean(KEY_PERIODIC, false) && backedUpRecently()) return Result.success()
        if (target == null) {
            return when {
                manager.autoBackup() -> Result.success()
                runAttemptCount < MAX_RETRIES -> Result.retry()
                else -> Result.failure()
            }
        }
        // Starting over would only be stopped again, and the unfinished file is already gone.
        val result = if (BackupSettings.takeStopped(applicationContext, target)) {
            Result.failure(workDataOf(KEY_ERROR to STOPPED))
        } else try {
            val m = manager.backupTo(target)
            Result.success(workDataOf(KEY_TASKS to m.tasks, KEY_IDEAS to m.ideas, KEY_FILES to m.files))
        } catch (e: CancellationException) {
            BackupSettings.setStopped(applicationContext, target)
            throw e // stopped, not finished: keep the access for the next attempt
        } catch (e: Exception) {
            Result.failure(workDataOf(KEY_ERROR to BackupManager.failureMessage(e)))
        }
        // Android limits how many of these an app may hold.
        runCatching { applicationContext.contentResolver.releasePersistableUriPermission(target, ACCESS) }
        return result
    }

    private fun backedUpRecently() =
        System.currentTimeMillis() - BackupSettings.lastAuto(applicationContext) < TimeUnit.HOURS.toMillis(12)

    companion object {
        private const val DAILY = "auto-backup"
        private const val ON_DEMAND = "auto-backup-now"
        private const val MANUAL = "manual-backup"
        private const val MAX_RETRIES = 3
        private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        private const val KEY_URI = "uri"
        private const val KEY_PERIODIC = "periodic"
        private const val KEY_TASKS = "tasks"
        private const val KEY_IDEAS = "ideas"
        private const val KEY_FILES = "files"
        private const val KEY_ERROR = "error"
        private const val STOPPED =
            "Android stopped the backup before it finished. Try again. If it happens again, save it to a folder on this phone."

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
