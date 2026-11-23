package com.todowidget.screens

import android.widget.FrameLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.todowidget.data.Priority
import com.todowidget.data.Recurrence
import com.todowidget.data.Task
import com.todowidget.data.TaskStatus
import com.todowidget.widget.WidgetRenderer
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class WidgetScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    private val d = LocalDate.now().toEpochDay()
    private val tasks = listOf(
        Task(id = 1, title = "Submit quarterly report", priority = Priority.HIGH, date = d, dueMinutes = 23 * 60 + 59, createdAt = 1),
        Task(id = 2, title = "Call the bank about card", priority = Priority.MEDIUM, date = d, rolloverCount = 2, createdAt = 2),
        Task(id = 3, title = "Buy groceries", priority = Priority.LOW, date = d, dueMinutes = 18 * 60, recurrence = Recurrence.WEEKLY, createdAt = 3),
        Task(id = 4, title = "Read 20 pages", date = d, recurrence = Recurrence.DAILY, createdAt = 4),
        Task(id = 5, title = "Reply to Priya's email about the offsite", date = d, createdAt = 5),
        Task(id = 6, title = "Morning walk", status = TaskStatus.DONE, date = d, completedOn = d, completedAt = 6),
        Task(id = 7, title = "Dentist appointment", priority = Priority.MEDIUM, date = d + 1, dueMinutes = 9 * 60 + 30),
    )

    private fun shot(name: String, wDp: Int, hDp: Int) {
        val ctx = paparazzi.context
        val rv = WidgetRenderer.render(ctx, 1, tasks, WidgetRenderer.Size(wDp, hDp))
        val density = ctx.resources.displayMetrics.density
        val frame = FrameLayout(ctx).apply {
            setBackgroundColor(0xFFD9C8EE.toInt())
            setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
        }
        val view = rv.apply(ctx, frame)
        frame.addView(view, FrameLayout.LayoutParams((wDp * density).toInt(), (hDp * density).toInt()))
        paparazzi.snapshot(frame, name)
    }

    @Test fun full() = shot("full", 360, 400)
    @Test fun compact() = shot("compact", 170, 170)
    @Test fun nextUp() = shot("nextup", 360, 80)
}

class WidgetDarkScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT), maxPercentDifference = 1.0)

    @Test fun fullDark() {
        val d = LocalDate.now().toEpochDay()
        val tasks = listOf(
            Task(id = 1, title = "Submit quarterly report", priority = Priority.HIGH, date = d, dueMinutes = 23 * 60 + 59),
            Task(id = 2, title = "Call the bank about card", priority = Priority.MEDIUM, date = d, rolloverCount = 2),
            Task(id = 3, title = "Buy groceries", priority = Priority.LOW, date = d, dueMinutes = 18 * 60),
        )
        val ctx = paparazzi.context
        val rv = WidgetRenderer.render(ctx, 2, tasks, WidgetRenderer.Size(360, 330))
        val density = ctx.resources.displayMetrics.density
        val frame = FrameLayout(ctx).apply { setBackgroundColor(0xFF2A1F45.toInt()) }
        frame.addView(rv.apply(ctx, frame), FrameLayout.LayoutParams((360 * density).toInt(), (330 * density).toInt()))
        paparazzi.snapshot(frame, "full_dark")
    }
}
