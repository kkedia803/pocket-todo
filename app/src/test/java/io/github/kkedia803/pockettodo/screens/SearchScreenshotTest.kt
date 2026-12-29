package io.github.kkedia803.pockettodo.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.ui.HomeActions
import io.github.kkedia803.pockettodo.ui.SearchScreen
import io.github.kkedia803.pockettodo.ui.theme.Look
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

private val day = LocalDate.now(screenshotClock).toEpochDay()
private val tasks = listOf(
    Task(id = 1, title = "Call the bank about card", priority = Priority.HIGH, date = day, dueMinutes = 23 * 60, createdAt = 1),
    Task(id = 2, title = "Pick up the new card", notes = "Bank branch on Main Street", date = day + 1, createdAt = 2),
    Task(id = 3, title = "Compare bank card rewards", status = TaskStatus.INACTIVE, createdAt = 3),
    Task(id = 4, title = "Block the old bank card", status = TaskStatus.DONE, date = day, completedOn = day, completedAt = 4),
    Task(id = 5, title = "Buy groceries", date = day),
)
private val ideas = listOf(
    Idea(id = 1, text = "Ask the bank for a card without yearly fees", createdAt = screenshotClock.millis() - 26 * 3600_000),
)

@Composable
private fun Results(simple: Boolean = false) = TodoTheme {
    WithRegistry {
        Surface(Modifier.fillMaxSize(), color = Look.page()) {
            SearchScreen(tasks, ideas, HomeActions(), onBack = {}, clock = screenshotClock, simple = simple, initialQuery = "bank card")
        }
    }
}

class SearchScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    @Test fun search() = paparazzi.snapshot { Results() }

    @Test fun searchSimpleList() = paparazzi.snapshot { Results(simple = true) }
}

class SearchDarkScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT), maxPercentDifference = 1.0)

    @Test fun searchDark() = paparazzi.snapshot { Results() }
}
