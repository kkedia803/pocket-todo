package io.github.kkedia803.pockettodo.screens

import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.widget.LinearLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Recurrence
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.widget.WidgetRenderer
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

private val today = LocalDate.now(screenshotClock).toEpochDay()

private fun sampleTasks(d: Long = today) = listOf(
    Task(id = 1, title = "Submit quarterly report", priority = Priority.HIGH, date = d, dueMinutes = 23 * 60 + 59, createdAt = 1),
    Task(id = 2, title = "Call the bank about card", priority = Priority.MEDIUM, date = d, rolloverCount = 2, createdAt = 2),
    Task(id = 3, title = "Buy groceries", priority = Priority.LOW, date = d, dueMinutes = 18 * 60, recurrence = Recurrence.WEEKLY, createdAt = 3),
    Task(id = 4, title = "Read 20 pages", date = d, recurrence = Recurrence.DAILY, createdAt = 4),
    Task(id = 5, title = "Reply to the offsite email", date = d, createdAt = 5),
    Task(id = 6, title = "Morning walk", status = TaskStatus.DONE, date = d, completedOn = d, completedAt = 6),
    Task(id = 7, title = "Dentist appointment", priority = Priority.MEDIUM, date = d + 1, dueMinutes = 9 * 60 + 30),
)

/** Renders the real RemoteViews on top of a busy sample wallpaper, without a device. */
private fun Paparazzi.widgets(
    name: String,
    wall: IntArray,
    tasks: List<Task>,
    sizes: List<Pair<Int, Int>> = listOf(358 to 380, 358 to 72, 170 to 170),
) {
    val ctx = context
    val dp = ctx.resources.displayMetrics.density
    val column = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, wall)
        setPadding((16 * dp).toInt(), (24 * dp).toInt(), (16 * dp).toInt(), (24 * dp).toInt())
    }
    fun add(w: Int, h: Int) {
        val holder = FrameLayout(ctx)
        holder.addView(WidgetRenderer.render(ctx, 1, tasks, WidgetRenderer.Size(w, h), screenshotClock).apply(ctx, holder))
        column.addView(holder, LinearLayout.LayoutParams((w * dp).toInt(), (h * dp).toInt()).apply { bottomMargin = (14 * dp).toInt() })
    }
    sizes.forEach { (w, h) -> add(w, h) }
    snapshot(column, name)
}

class WidgetScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    @Test fun light() = paparazzi.widgets("light", intArrayOf(0xFFFF9A62.toInt(), 0xFF4F7BFF.toInt(), 0xFFC04FD8.toInt()), sampleTasks())

    /** Narrow: Done and the page arrows move above the tabs. */
    @Test fun narrow() = paparazzi.widgets("narrow", intArrayOf(0xFF2E5A4A.toInt(), 0xFF1F3F6B.toInt()), sampleTasks(), listOf(290 to 300))
}

class WidgetDarkScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT), maxPercentDifference = 1.0)

    @Test fun dark() = paparazzi.widgets("dark", intArrayOf(0xFF2E5A4A.toInt(), 0xFF1F3F6B.toInt(), 0xFF0D0F12.toInt()), sampleTasks())
}
