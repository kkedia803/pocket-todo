package io.github.kkedia803.pockettodo.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.notify.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Schedules a wake-up shortly after the next midnight to roll unfinished tasks over and redraw.
 * Inexact on purpose (no exact-alarm permission needed); the widget also rolls over lazily on
 * every render, so a late or dropped alarm only delays the redraw, never loses data.
 */
object DayChangeScheduler {
    const val ACTION_DAY_CHANGED = "io.github.kkedia803.pockettodo.action.DAY_CHANGED"

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = LocalDate.now().plusDays(1)
            .atStartOfDay(ZoneId.systemDefault())
            .plusMinutes(1)
            .toInstant()
            .toEpochMilli()
        val pi = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, DayChangeReceiver::class.java).setAction(ACTION_DAY_CHANGED),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    }
}

/** Midnight alarm + boot + manual clock/time-zone changes. */
class DayChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            DayChangeScheduler.ACTION_DAY_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> Unit
            else -> return
        }
        val pending = goAsync()
        scope.launch {
            try {
                // Post reminders missed while the phone was off / the app was killed, then redraw.
                ReminderScheduler.catchUp(context)
                TaskRepository.get(context).rolloverAndRefresh()
            } finally {
                DayChangeScheduler.schedule(context)
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
