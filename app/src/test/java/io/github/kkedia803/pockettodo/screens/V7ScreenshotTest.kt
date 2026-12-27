package io.github.kkedia803.pockettodo.screens

import io.github.kkedia803.pockettodo.ui.SettingsScreen
import io.github.kkedia803.pockettodo.ui.Page
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.MediaKind
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.media.StagedMedia
import io.github.kkedia803.pockettodo.media.MediaItem
import io.github.kkedia803.pockettodo.ideas.IdeaActions
import io.github.kkedia803.pockettodo.share.SaveAs
import io.github.kkedia803.pockettodo.share.ShareSheet
import io.github.kkedia803.pockettodo.share.ShareUiState
import io.github.kkedia803.pockettodo.ui.AboutFooter
import io.github.kkedia803.pockettodo.ui.Appearance
import io.github.kkedia803.pockettodo.ui.BackupSettingsSection
import io.github.kkedia803.pockettodo.ui.CalmHome
import io.github.kkedia803.pockettodo.ui.HistoryActions
import io.github.kkedia803.pockettodo.ui.HistoryContent
import io.github.kkedia803.pockettodo.ui.HistorySettings
import io.github.kkedia803.pockettodo.ui.HomeActions
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/** Screens added in v7: History, attachments on ideas, the share sheet, backup settings. */
class V7ScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, maxPercentDifference = 1.0)

    private val today = LocalDate.of(2026, 12, 8)
    private val now = screenshotClock.millis()

    /** A year of plausible activity: busier on weekdays, a quiet stretch in August. */
    private val history: List<Task> = run {
        val rnd = Random(7)
        var id = 1L
        val titles = listOf("Reply to Ana", "Gym", "Pay electricity bill", "Review PR", "Groceries", "Call mum", "Plan sprint", "Read 20 pages", "Water plants", "Book dentist")
        (0..400).flatMap { back ->
            val day = today.minusDays(back.toLong())
            val weekend = day.dayOfWeek.value >= 6
            val quiet = day.monthValue == 8 && day.dayOfMonth in 5..24
            val n = when {
                quiet -> 0
                rnd.nextFloat() < (if (weekend) 0.45f else 0.12f) -> 0
                else -> rnd.nextInt(1, if (weekend) 4 else 9)
            }
            List(n) {
                val t = titles[rnd.nextInt(titles.size)]
                Task(id = id++, title = t, status = TaskStatus.DONE, date = day.toEpochDay(), completedOn = day.toEpochDay(),
                    completedAt = id, priority = if (rnd.nextInt(6) == 0) Priority.HIGH else Priority.NONE)
            }
        }
    }

    @Test fun history() = paparazzi.snapshot {
        TodoTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { HistoryContent(history, HistoryActions(), today) } }
    }

    @Test fun historyDark() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT))
        paparazzi.snapshot {
            TodoTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { HistoryContent(history, HistoryActions(), today) } }
        }
    }

    @Test fun historyEmpty() = paparazzi.snapshot {
        TodoTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { HistoryContent(emptyList(), HistoryActions(), today) } }
    }

    @Test fun ideasWithMedia() = paparazzi.snapshot {
        val ideas = listOf(
            Idea(id = 1, text = "Shelf layout for the study — like this one", createdAt = now - 15 * 60_000),
            Idea(id = 2, audioFile = "a.m4a", durationMs = 42_000, createdAt = now - 3 * 3600_000),
            Idea(id = 3, text = "Logo directions", createdAt = now - 26 * 3600_000),
        )
        fun a(id: Long, owner: Long, kind: MediaKind, name: String, mime: String, size: Long, dur: Long = 0) =
            Attachment(id = id, ownerType = OwnerType.IDEA, ownerId = owner, kind = kind, fileName = "missing-$id", mimeType = mime,
                displayName = name, sizeBytes = size, durationMs = dur, createdAt = id)
        val media = mapOf(
            1L to listOf(a(1, 1, MediaKind.IMAGE, "IMG_2041.jpg", "image/jpeg", 2_400_000), a(2, 1, MediaKind.VIDEO, "walkthrough.mp4", "video/mp4", 18_000_000, 31_000)),
            3L to listOf(a(3, 3, MediaKind.FILE, "brief.pdf", "application/pdf", 380_000), a(4, 3, MediaKind.AUDIO, "voice memo.m4a", "audio/mp4", 900_000, 64_000)),
        )
        WithRegistry { TodoTheme { CalmHome(emptyList(), notificationsOff = false, actions = HomeActions(), initialTab = 3, ideas = ideas, ideaMedia = media, clock = screenshotClock,
            ideaActions = IdeaActions(mediaItem = { at -> MediaItem(-at.id, File(at.fileName), at.kind, at.mimeType, at.displayName, at.sizeBytes, at.durationMs, attachment = at) })) } }
    }

    @Test fun shareSheet() = paparazzi.snapshot {
        val ui = ShareUiState().apply {
            saveAs = SaveAs.TASK
            text = "Return the jacket\nOrder #A-2231, before Friday"
            staged = listOf(
                StagedMedia(File("missing.jpg"), MediaKind.IMAGE, "image/jpeg", "Screenshot_2026-12-08.png", 640_000, 0),
                StagedMedia(File("missing.pdf"), MediaKind.FILE, "application/pdf", "invoice.pdf", 120_000, 0),
            )
        }
        TodoTheme {
            Box(Modifier.fillMaxSize().background(Color(0xFF6B6870)), contentAlignment = Alignment.BottomCenter) {
                ShareSheet(ui, onCancel = {}, onSave = {}, onRemove = {})
            }
        }
    }

    @Test fun backupSettings() = paparazzi.snapshot {
        WithRegistry { TodoTheme { Page("Backup and restore", onBack = {}) { BackupSettingsSection(manualBackups = flowOf(emptyList())) } } }
    }

    @Test fun settingsOverview() = paparazzi.snapshot {
        TodoTheme { SettingsScreen(onBack = {}, simple = false, onSimple = {}) }
    }

    @Test fun historySettings() = paparazzi.snapshot {
        TodoTheme { Page("History and data", onBack = {}) { HistorySettings(knownUsage = 0); AboutFooter() } }
    }

    @Test fun appearance() = paparazzi.snapshot {
        TodoTheme { Page("Appearance", onBack = {}) { Appearance(simple = false, onSimple = {}) } }
    }
}
