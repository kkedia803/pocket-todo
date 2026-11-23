package com.todowidget.screens

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.todowidget.data.Priority
import com.todowidget.data.Recurrence
import com.todowidget.data.Task
import com.todowidget.data.TaskStatus
import com.todowidget.ui.HomeActions
import com.todowidget.ui.HomeContent
import com.todowidget.ui.theme.GlassBackground
import com.todowidget.ui.theme.TodoTheme
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

private val d = LocalDate.now().toEpochDay()
private val sample = listOf(
    Task(id = 1, title = "Submit quarterly report", priority = Priority.HIGH, date = d, dueMinutes = 23 * 60 + 59, createdAt = 1),
    Task(id = 2, title = "Call the bank about card", priority = Priority.MEDIUM, date = d, rolloverCount = 2, createdAt = 2),
    Task(id = 3, title = "Buy groceries", priority = Priority.LOW, date = d, dueMinutes = 18 * 60, recurrence = Recurrence.WEEKLY, createdAt = 3),
    Task(id = 4, title = "Read 20 pages", date = d, recurrence = Recurrence.DAILY, createdAt = 4),
    Task(id = 6, title = "Morning walk", status = TaskStatus.DONE, date = d, completedOn = d, completedAt = 6),
    Task(id = 7, title = "Dentist appointment", priority = Priority.MEDIUM, date = d + 1, dueMinutes = 9 * 60 + 30),
)

class AppScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    @Test fun home() = paparazzi.snapshot {
        TodoTheme { GlassBackground { HomeContent(sample, notificationsOff = false, actions = HomeActions()) } }
    }
}

class AppDarkScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT), maxPercentDifference = 1.0)

    @Test fun homeDark() = paparazzi.snapshot {
        TodoTheme { GlassBackground { HomeContent(sample, notificationsOff = true, actions = HomeActions()) } }
    }
}
