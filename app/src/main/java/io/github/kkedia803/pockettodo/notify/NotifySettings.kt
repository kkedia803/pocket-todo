package io.github.kkedia803.pockettodo.notify

import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import android.content.Context

object NotifySettings {
    private const val PREFS = "notify_settings"

    fun load(context: Context): NotifyPrefs {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val d = NotifyPrefs()
        return NotifyPrefs(
            remindersEnabled = p.getBoolean("reminders", d.remindersEnabled),
            morningEnabled = p.getBoolean("morning", d.morningEnabled),
            morningMinutes = p.getInt("morning_min", d.morningMinutes),
            eveningEnabled = p.getBoolean("evening", d.eveningEnabled),
            eveningMinutes = p.getInt("evening_min", d.eveningMinutes),
            defaultReminderMinutes = p.getInt("default_reminder", d.defaultReminderMinutes ?: -1).takeIf { it >= 0 },
        )
    }

    /** The settings now and after every change, whether made in Settings or by a restore. */
    fun changes(context: Context): Flow<NotifyPrefs> = callbackFlow {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Held here until the collector stops: Android keeps only a weak reference.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(load(context)) }
        stored.registerOnSharedPreferenceChangeListener(listener)
        trySend(load(context))
        awaitClose { stored.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun save(context: Context, prefs: NotifyPrefs) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("reminders", prefs.remindersEnabled)
            .putBoolean("morning", prefs.morningEnabled)
            .putInt("morning_min", prefs.morningMinutes)
            .putBoolean("evening", prefs.eveningEnabled)
            .putInt("evening_min", prefs.eveningMinutes)
            .putInt("default_reminder", prefs.defaultReminderMinutes ?: -1)
            .apply()
    }
}
