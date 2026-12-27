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

    /** False: tasks are rows filled with colour (the default). True: a plain list. */
    fun simpleList(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("simple_list", false)

    fun setSimpleList(context: Context, simple: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("simple_list", simple).apply()
    }

    /** Light, dark, or whatever the phone is set to (the default). */
    enum class Theme(val key: String, val label: String) { SYSTEM("system", "System"), LIGHT("light", "Light"), DARK("dark", "Dark") }

    fun theme(context: Context): Theme {
        val key = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("theme", null)
        return Theme.entries.firstOrNull { it.key == key } ?: Theme.SYSTEM
    }

    fun setTheme(context: Context, theme: Theme) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("theme", theme.key).apply()
    }

    fun setKeepCompletedDays(context: Context, days: Int?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("keep_completed_days", days ?: -1).apply()
    }
}
