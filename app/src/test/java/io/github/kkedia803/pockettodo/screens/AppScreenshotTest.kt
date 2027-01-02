package io.github.kkedia803.pockettodo.screens

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Recurrence
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.ui.HomeActions
import io.github.kkedia803.pockettodo.ui.CalmHome
import io.github.kkedia803.pockettodo.ui.WelcomeScreen
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

private val d = LocalDate.now(screenshotClock).toEpochDay()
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
        TodoTheme { CalmHome(sample, notificationsOff = false, actions = HomeActions(), clock = screenshotClock) }
    }
}

class SimpleListScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    @Test fun simpleList() = paparazzi.snapshot {
        TodoTheme { CalmHome(sample, notificationsOff = false, actions = HomeActions(), clock = screenshotClock, simple = true) }
    }
}

class WelcomeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    @Test fun welcome() = paparazzi.snapshot { TodoTheme { WithRegistry { WelcomeScreen(onDone = {}) } } }
}

class AppDarkScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT), maxPercentDifference = 1.0)

    @Test fun homeDark() = paparazzi.snapshot {
        TodoTheme { CalmHome(sample, notificationsOff = true, actions = HomeActions(), clock = screenshotClock) }
    }
}

class LateReminderNoticeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    @Test fun lateReminders() = paparazzi.snapshot {
        TodoTheme { CalmHome(sample, notificationsOff = false, actions = HomeActions(), clock = screenshotClock, remindersMayBeLate = true) }
    }
}
