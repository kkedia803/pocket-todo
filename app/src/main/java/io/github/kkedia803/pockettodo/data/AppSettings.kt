package io.github.kkedia803.pockettodo.data

import android.content.Context

/** App-wide settings that aren't about notifications. */
object AppSettings {
    private const val PREFS = "app_settings"

    /** How long completed tasks are kept (days); null = forever (the default, for History). */
    val keepOptions: List<Int?> = listOf(null, 365, 90, 30)

    fun keepLabel(days: Int?): String = when (days) {
        null -> "Forever"
        365 -> "1 year"
        else -> "$days days"
    }

    fun keepCompletedDays(context: Context): Int? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("keep_completed_days", -1).takeIf { it > 0 }

    fun setKeepCompletedDays(context: Context, days: Int?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("keep_completed_days", days ?: -1).apply()
    }
}
