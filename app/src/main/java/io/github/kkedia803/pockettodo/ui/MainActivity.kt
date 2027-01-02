package io.github.kkedia803.pockettodo.ui

import io.github.kkedia803.pockettodo.data.launchSave
import androidx.compose.ui.platform.LocalWindowInfo
import io.github.kkedia803.pockettodo.notify.ReminderScheduler
import io.github.kkedia803.pockettodo.notify.NotifySettings
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.ui.theme.ThemeChoice
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import io.github.kkedia803.pockettodo.data.AppSettings
import io.github.kkedia803.pockettodo.backup.BackupManager
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.media.MediaRepository
import io.github.kkedia803.pockettodo.media.item
import io.github.kkedia803.pockettodo.data.IdeaRepository
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.ideas.IdeaActions
import io.github.kkedia803.pockettodo.ideas.RecordIdeaActivity
import io.github.kkedia803.pockettodo.notify.Notifier
import io.github.kkedia803.pockettodo.scheduling.DayChangeScheduler
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import io.github.kkedia803.pockettodo.widget.TodoWidgetReceiver
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(ThemeChoice.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DayChangeScheduler.schedule(this)
        Notifier.createChannels(this)
        ThemeChoice.tellSystem(this) // also catches a choice brought in by restoring a backup
        // Remove media copies left behind if the app was killed while a sheet was open (older than a day).
        lifecycleScope.launch {
            BackupManager.get(this@MainActivity).clearRestoreStaging()
            MediaRepository.get(this@MainActivity).sweepOrphans()
        }
        setContent { TodoTheme { AppRoot() } }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { TaskRepository.get(this@MainActivity).rolloverAndRefresh() }
        BackupManager.get(this).catchUpAutoBackup()
    }
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    var welcomed by rememberSaveable { mutableStateOf(Welcome.seen(context)) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        if (welcomed) HomeScreen() else WelcomeScreen(onDone = { Welcome.markSeen(context); welcomed = true })
    }
}

// ============================================================================= home

@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    val repo = remember { TaskRepository.get(context) }
    val scope = rememberCoroutineScope()
    val all by remember { repo.observeAll() }.collectAsState(initial = emptyList())
    val ideaRepo = remember { IdeaRepository.get(context) }
    val ideas by remember { ideaRepo.observeAll() }.collectAsState(initial = emptyList())
    val media = remember { MediaRepository.get(context) }
    val allMedia by remember { media.observeAll() }.collectAsState(initial = emptyList())
    val ideaMedia = remember(allMedia) { allMedia.filter { it.ownerType == OwnerType.IDEA }.groupBy { it.ownerId } }
    val taskMediaCounts = remember(allMedia) { allMedia.filter { it.ownerType == OwnerType.TASK }.groupingBy { it.ownerId }.eachCount() }
    val ideaActions = remember {
        IdeaActions(
            addText = { t -> scope.launchSave { ideaRepo.addText(t) } },
            add = { t, staged -> scope.launchSave { ideaRepo.add(t, staged) } },
            attach = { id, s -> scope.launchSave { media.attach(listOf(s), OwnerType.IDEA, id) } },
            removeAttachment = { a -> scope.launch { media.delete(a) } },
            mediaItem = { a -> media.item(a) },
            discard = { media.discard(it) },
            record = { context.startActivity(Intent(context, RecordIdeaActivity::class.java)) },
            update = { id, t -> scope.launch { ideaRepo.updateText(id, t) } },
            delete = { idea -> scope.launch { ideaRepo.delete(idea) } },
            audioFile = { idea -> ideaRepo.audioFile(idea) },
        )
    }
    var lateHintDismissed by remember { mutableStateOf(ReminderScheduler.lateHintDismissed(context)) }
    val actions = remember {
        HomeActions(
            toggle = { id -> scope.launch { repo.toggleDone(id) } },
            tomorrow = { id -> scope.launch { repo.deferToTomorrow(id) } },
            open = { id -> openTask(context, id) },
            add = { context.startActivity(Intent(context, TaskEditorActivity::class.java)) },
            clearCompleted = { scope.launch { repo.clearCompleted() } },
            openNotificationSettings = { openNotificationSettings(context) },
            allowExactAlarms = { ReminderScheduler.requestExact(context) },
            dismissLateHint = { ReminderScheduler.dismissLateHint(context); lateHintDismissed = true },
        )
    }
    // Both permissions are changed in Android's settings, so look again when the window is back.
    val focused = LocalWindowInfo.current.isWindowFocused
    val notificationsOff = remember(focused) { !Notifier.canPost(context) }
    val exact = remember(focused) { ReminderScheduler.canExact(context) }
    val notify by remember { NotifySettings.changes(context) }.collectAsState(initial = NotifySettings.load(context))
    val remindersMayBeLate = !exact && !lateHintDismissed && notify.remindersEnabled &&
        all.any { it.status == TaskStatus.ACTIVE && it.dueMinutes != null }
    var simple by remember { mutableStateOf(AppSettings.simpleList(context)) }
    CalmHome(
        all, notificationsOff = notificationsOff, actions = actions, ideas = ideas, ideaActions = ideaActions,
        ideaMedia = ideaMedia, taskMediaCounts = taskMediaCounts, simple = simple, remindersMayBeLate = remindersMayBeLate,
        calendar = { HistoryScreen() },
        settings = { back ->
            SettingsScreen(back, simple = simple, onSimple = { simple = it; AppSettings.setSimpleList(context, it) })
        },
    )
}

// ============================================================================= history

@Composable
private fun HistoryScreen() {
    val context = LocalContext.current
    val repo = remember { TaskRepository.get(context) }
    val scope = rememberCoroutineScope()
    val all by remember { repo.observeAll() }.collectAsState(initial = emptyList())
    HistoryContent(
        all,
        HistoryActions(
            reopen = { id -> scope.launch { repo.toggleDone(id) } },
            open = { id -> openTask(context, id) },
            clearAll = { scope.launch { repo.clearCompleted() } },
        ),
    )
}

// ============================================================================= helpers

/** The dontkillmyapp.com page for this phone's maker (it lists the exact settings), or the front page. */
internal fun batteryHelpUrl(manufacturer: String = android.os.Build.MANUFACTURER): String {
    val known = setOf("oneplus", "samsung", "xiaomi", "huawei", "oppo", "vivo", "realme", "honor", "nokia", "sony", "asus", "motorola")
    val slug = manufacturer.lowercase().filter { it.isLetterOrDigit() }
    return if (slug in known) "https://dontkillmyapp.com/$slug" else "https://dontkillmyapp.com/"
}

private fun openTask(context: Context, id: Long) {
    context.startActivity(Intent(context, TaskEditorActivity::class.java).putExtra(TaskEditorActivity.EXTRA_TASK_ID, id))
}

internal fun openNotificationSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
}

internal fun requestPinWidget(context: Context) {
    val mgr = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, TodoWidgetReceiver::class.java)
    if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(provider, null, null)
    else Toast.makeText(context, "Long-press the home screen → Widgets → Pocket Todo", Toast.LENGTH_LONG).show()
}
