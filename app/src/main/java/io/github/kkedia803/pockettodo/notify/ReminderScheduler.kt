package io.github.kkedia803.pockettodo.notify

import android.net.Uri
import android.provider.Settings
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * "Next alarm" design: only the earliest upcoming event of any kind is ever planned.
 * When it fires we post everything due since the last check, then plan the next one. This keeps
 * the number of alarms to a minimum (OxygenOS limits them) and is easy to keep correct.
 * An exact alarm has an inexact spare behind it: Android drops exact alarms, without a word, when the user
 * takes the permission away.
 */
object ReminderScheduler {
    private const val ACTION_FIRE = "io.github.kkedia803.pockettodo.action.REMINDER_FIRE"
    private const val REQUEST_MAIN = 1
    private const val REQUEST_SPARE = 2
    private const val PREFS = "reminder_state"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_ARMED_AT = "armed_at"
    /** Left out of Android's backup and phone-to-phone copy (res/xml): a new phone must be asked afresh. */
    private const val DEVICE_PREFS = "device_state"
    private const val KEY_LATE_HINT_DISMISSED = "late_hint_dismissed"
    private val lock = Any()

    /**
     * Plan the next alarm after a data or settings change, taking down reminders the change outdated.
     * If the pending alarm is overdue (delayed by the system, or lost when the app was stopped), what it
     * owed is posted first.
     */
    fun reschedule(context: Context, tasks: List<Task>) = synchronized(lock) {
        val now = System.currentTimeMillis()
        Notifier.cancelOutdated(context, tasks)
        ReminderPlanner.missed(tasks, NotifySettings.load(context), lastCheck(context), armedAt(context), now)
            .forEach { Notifier.post(context, it, tasks) }
        setLastCheck(context, now)
        schedule(context, tasks, now)
    }

    /** Alarm fired / device booted: post what is due since the last check, then plan the next alarm. */
    suspend fun catchUp(context: Context) {
        val repo = TaskRepository.get(context)
        repo.rollover()
        val tasks = repo.getAll()
        synchronized(lock) {
            val prefs = NotifySettings.load(context)
            // A little slack so an alarm delivered a few seconds early still counts.
            val now = System.currentTimeMillis()
            val through = now + ReminderPlanner.EARLY_ALARM_TOLERANCE_MILLIS
            val last = ReminderPlanner.catchUpStart(lastCheck(context), now)
            ReminderPlanner.dueBetween(tasks, prefs, last, through).forEach { Notifier.post(context, it, tasks) }
            setLastCheck(context, through)
            schedule(context, tasks, through)
        }
        // Due-soon / overdue styling in the widget changes at these moments too.
        WidgetUpdater.updateAll(context, fresh = true)
    }

    private fun schedule(context: Context, tasks: List<Task>, after: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val main = alarm(context, REQUEST_MAIN)
        val spare = alarm(context, REQUEST_SPARE)
        val next = ReminderPlanner.next(tasks, NotifySettings.load(context), after)
        val state = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (next == null) { am.cancel(main); am.cancel(spare); state.remove(KEY_ARMED_AT).apply(); return }
        state.putLong(KEY_ARMED_AT, next.atMillis).apply()
        if (canExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atMillis, main)
            // Normally replaced, once the exact one has run, before it is ever delivered.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atMillis, spare)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atMillis, main)
            am.cancel(spare)
        }
    }

    private fun alarm(context: Context, request: Int): PendingIntent = PendingIntent.getBroadcast(
        context, request,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun canExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        // No service means no alarms at all, which is not something to ask the user to allow.
        return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() != false
    }

    /** Opens Android's "Alarms and reminders" switch for this app (Android 12+). */
    fun requestExact(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val app = Uri.parse("package:" + context.packageName)
        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app)) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)) } }
    }

    /** The home screen notice about late reminders can be put away; Settings keeps showing it. */
    fun lateHintDismissed(context: Context): Boolean =
        context.getSharedPreferences(DEVICE_PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LATE_HINT_DISMISSED, false)

    fun dismissLateHint(context: Context) {
        context.getSharedPreferences(DEVICE_PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LATE_HINT_DISMISSED, true).apply()
    }

    private fun lastCheck(context: Context): Long? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_CHECK, -1L).takeIf { it > 0 }

    private fun armedAt(context: Context): Long? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_ARMED_AT, -1L).takeIf { it > 0 }

    private fun setLastCheck(context: Context, value: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_LAST_CHECK, value).apply()
    }

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        ReminderScheduler.scope.launch {
            try { ReminderScheduler.catchUp(context) } finally { pending.finish() }
        }
    }
}
