package com.todowidget.widget

import android.content.Context
import com.todowidget.R
import com.todowidget.data.TaskFilter

/** How the widget background looks. Chosen in the app's settings, applies to every widget. */
enum class WidgetStyle(val label: String, val background: Int) {
    GLASS("Glass", R.drawable.wg_bg_glass),
    FROSTED("Frosted", R.drawable.wg_bg_frosted),
    SOLID("Solid", R.drawable.wg_bg_solid),
}

/**
 * Per-widget UI state (selected tab, page, completed section open) plus the global style.
 * Plain SharedPreferences: synchronous, a few microseconds per read, no extra libraries.
 */
object WidgetState {
    private const val PREFS = "widget_state"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun filter(context: Context, id: Int): TaskFilter =
        TaskFilter.entries.getOrElse(prefs(context).getInt("filter_$id", 0)) { TaskFilter.TODAY }

    fun setFilter(context: Context, id: Int, filter: TaskFilter) {
        prefs(context).edit().putInt("filter_$id", filter.ordinal).putInt("page_$id", 0).apply()
    }

    fun page(context: Context, id: Int): Int = prefs(context).getInt("page_$id", 0)

    fun setPage(context: Context, id: Int, page: Int) {
        prefs(context).edit().putInt("page_$id", page.coerceAtLeast(0)).apply()
    }

    fun showDone(context: Context, id: Int): Boolean = prefs(context).getBoolean("done_$id", false)

    fun toggleShowDone(context: Context, id: Int) {
        val p = prefs(context)
        p.edit().putBoolean("done_$id", !p.getBoolean("done_$id", false)).apply()
    }

    fun style(context: Context): WidgetStyle =
        WidgetStyle.entries.getOrElse(prefs(context).getInt("style", 0)) { WidgetStyle.GLASS }

    fun setStyle(context: Context, style: WidgetStyle) {
        prefs(context).edit().putInt("style", style.ordinal).apply()
    }

    fun remove(context: Context, id: Int) {
        prefs(context).edit().remove("filter_$id").remove("page_$id").remove("done_$id").apply()
    }
}
