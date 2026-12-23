package io.github.kkedia803.pockettodo.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.ideas.RecPhase
import io.github.kkedia803.pockettodo.ideas.RecorderSheet
import io.github.kkedia803.pockettodo.ideas.RecorderUiState
import io.github.kkedia803.pockettodo.ui.HomeActions
import io.github.kkedia803.pockettodo.ui.CalmHome
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import org.junit.Rule
import org.junit.Test
import kotlin.math.sin

class IdeasScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    private val now = screenshotClock.millis()
    private val ideas = listOf(
        Idea(id = 1, audioFile = "a.m4a", durationMs = 42_000, createdAt = now - 20 * 60_000),
        Idea(id = 2, text = "Widget that shows the next bus from my stop", createdAt = now - 3 * 3600_000),
        Idea(id = 3, audioFile = "b.m4a", durationMs = 95_000, text = "Pricing idea for the side project", createdAt = now - 26 * 3600_000),
        Idea(id = 4, text = "Ask Priya about the offsite venue", createdAt = now - 30 * 3600_000),
    )

    @Test fun ideasTab() = paparazzi.snapshot {
        WithRegistry { TodoTheme { CalmHome(emptyList(), notificationsOff = false, actions = HomeActions(), initialTab = 3, ideas = ideas, clock = screenshotClock) } }
    }

    @Test fun ideasEmpty() = paparazzi.snapshot {
        WithRegistry { TodoTheme { CalmHome(emptyList(), notificationsOff = false, actions = HomeActions(), initialTab = 3, clock = screenshotClock) } }
    }

    @Test fun recorder() = paparazzi.snapshot {
        val ui = RecorderUiState().apply {
            phase = RecPhase.RECORDING
            elapsedMs = 12_400
            levels = List(RecorderUiState.LEVEL_BARS) { i -> (0.25f + 0.6f * kotlin.math.abs(sin(i * 0.55f))).coerceIn(0f, 1f) }
        }
        TodoTheme {
            Box(
                Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFFF8A50), Color(0xFF5B5BD6), Color(0xFF2B1A5C)))),
                contentAlignment = Alignment.BottomCenter,
            ) { RecorderSheet(ui) }
        }
    }
}
