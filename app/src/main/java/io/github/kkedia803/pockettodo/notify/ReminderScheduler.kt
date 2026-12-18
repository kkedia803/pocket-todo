package io.github.kkedia803.pockettodo.notify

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
 * "Next alarm" design: only ONE alarm is ever pending, for the earliest upcoming event of any kind.
 * When it fires we post everything due since the last check, then plan the next one. This keeps
 * the number of alarms to a minimum (OxygenOS limits them) and is easy to keep correct.
 */
object ReminderScheduler {
    private const val ACTION_FIRE = "io.github.kkedia803.pockettodo.action.REMINDER_FIRE"
    private const val PREFS = "reminder_state"
    private const val KEY_LAST_CHECK = "last_check"

    /** Plan the next alarm after a data or settings change. Past events are not re-sent. */
    fun reschedule(context: Context, tasks: List<Task>) {
        val now = System.currentTimeMillis()
        setLastCheck(context, now)
        schedule(context, tasks, now)
    }

    /** Alarm fired / device booted: post what is due since the last check, then plan the next alarm. */
    suspend fun catchUp(context: Context) {
        val repo = TaskRepository.get(context)
        repo.rollover()
        val tasks = repo.getAll()
        val prefs = NotifySettings.load(context)
        // A little slack so an alarm delivered a few seconds early still counts.
        val now = System.currentTimeMillis() + 30_000L
        // If the clock was set back, the saved time can be in the future: never let it invert the window.
        val last = minOf(lastCheck(context) ?: now, now)
        ReminderPlanner.dueBetween(tasks, prefs, last, now).forEach { Notifier.post(context, it, tasks) }
        setLastCheck(context, now)
        schedule(context, tasks, now)
        // Due-soon / overdue styling in the widget changes at these moments too.
        WidgetUpdater.updateAll(context, fresh = true)
    }

    private fun schedule(context: Context, tasks: List<Task>, after: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val next = ReminderPlanner.next(tasks, NotifySettings.load(context), after)
        if (next == null) { am.cancel(pi); return }
        if (canExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atMillis, pi)
        }
    }

    fun canExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    }

    private fun lastCheck(context: Context): Long? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_CHECK, -1L).takeIf { it > 0 }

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
