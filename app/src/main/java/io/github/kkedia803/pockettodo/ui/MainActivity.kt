package io.github.kkedia803.pockettodo.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.ui.res.painterResource
import io.github.kkedia803.pockettodo.BuildConfig
import io.github.kkedia803.pockettodo.R
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import io.github.kkedia803.pockettodo.backup.BackupManager
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.media.MediaRepository
import io.github.kkedia803.pockettodo.media.item
import io.github.kkedia803.pockettodo.data.IdeaRepository
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Reminders
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskLists
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.ideas.IdeaActions
import io.github.kkedia803.pockettodo.ideas.IdeasContent
import io.github.kkedia803.pockettodo.ideas.RecordIdeaActivity
import io.github.kkedia803.pockettodo.notify.Notifier
import io.github.kkedia803.pockettodo.notify.NotifyPrefs
import io.github.kkedia803.pockettodo.notify.NotifySettings
import io.github.kkedia803.pockettodo.scheduling.DayChangeScheduler
import io.github.kkedia803.pockettodo.ui.theme.AppIcons
import io.github.kkedia803.pockettodo.ui.theme.Calm
import io.github.kkedia803.pockettodo.ui.theme.PriorityRing
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import io.github.kkedia803.pockettodo.widget.TodoWidgetReceiver
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DayChangeScheduler.schedule(this)
        Notifier.createChannels(this)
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

/** Everything the home screen can do, so the UI stays free of database code (and previewable). */
class HomeActions(
    val toggle: (Long) -> Unit = {},
    val tomorrow: (Long) -> Unit = {},
    val open: (Long) -> Unit = {},
    val add: () -> Unit = {},
    val clearCompleted: () -> Unit = {},
    val openNotificationSettings: () -> Unit = {},
)

private val tabTitles = listOf("Today", "Upcoming", "Someday", "Ideas", "Calendar", "Settings")
private const val IDEAS_TAB = 3
private const val CALENDAR_TAB = 4
private const val SETTINGS_TAB = 5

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
            addText = { t -> scope.launch { ideaRepo.addText(t) } },
            add = { t, staged -> scope.launch { ideaRepo.add(t, staged) } },
            attach = { id, s -> scope.launch { media.attach(listOf(s), OwnerType.IDEA, id) } },
            removeAttachment = { a -> scope.launch { media.delete(a) } },
            mediaItem = { a -> media.item(a) },
            discard = { media.discard(it) },
            record = { context.startActivity(Intent(context, RecordIdeaActivity::class.java)) },
            update = { id, t -> scope.launch { ideaRepo.updateText(id, t) } },
            delete = { idea -> scope.launch { ideaRepo.delete(idea) } },
            audioFile = { idea -> ideaRepo.audioFile(idea) },
        )
    }
    val actions = remember {
        HomeActions(
            toggle = { id -> scope.launch { repo.toggleDone(id) } },
            tomorrow = { id -> scope.launch { repo.deferToTomorrow(id) } },
            open = { id -> openTask(context, id) },
            add = { context.startActivity(Intent(context, TaskEditorActivity::class.java)) },
            clearCompleted = { scope.launch { repo.clearCompleted() } },
            openNotificationSettings = { openNotificationSettings(context) },
        )
    }
    CalmHome(
        all, notificationsOff = !Notifier.canPost(context), actions = actions, ideas = ideas, ideaActions = ideaActions,
        ideaMedia = ideaMedia, taskMediaCounts = taskMediaCounts,
        calendar = { HistoryScreen() },
        settings = { SettingsScreen() },
    )
}

private class CompletedHeader(val count: Int, val expanded: Boolean)

@Composable
fun CalmHome(
    all: List<Task>,
    notificationsOff: Boolean,
    actions: HomeActions,
    initialTab: Int = 0,
    ideas: List<Idea> = emptyList(),
    ideaActions: IdeaActions = IdeaActions(),
    ideaMedia: Map<Long, List<Attachment>> = emptyMap(),
    taskMediaCounts: Map<Long, Int> = emptyMap(),
    clock: Clock = Clock.systemDefaultZone(),
    calendar: @Composable () -> Unit = {},
    settings: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val now = clock.millis()
    val today = Instant.ofEpochMilli(now).atZone(clock.zone).toLocalDate()
    val use24h = remember { DateFormat.is24HourFormat(context) }

    val open = remember(all, today) { TaskLists.openToday(all, today) }
    val doneToday = remember(all, today) { TaskLists.doneToday(all, today) }
    val upcoming = remember(all, today) { TaskLists.upcoming(all, today) }
    val someday = remember(all) { TaskLists.someday(all) }
    val anyCompleted = remember(all) { all.any { it.isDone } }
    val rows: List<Any> = remember(all, tab, showDone, today) {
        when (tab) {
            0 -> buildList {
                addAll(open)
                if (doneToday.isNotEmpty() || anyCompleted) add(CompletedHeader(doneToday.size, showDone))
                if (showDone) addAll(doneToday)
            }
            1 -> buildList {
                var last: Long? = null
                upcoming.forEach { t -> if (t.date != last) add(TaskLists.sectionLabel(t.localDate!!, today)); add(t); last = t.date }
            }
            2 -> someday
            else -> emptyList()
        }
    }
    val ideasTab = tab == IDEAS_TAB

    BackHandler(enabled = tab != 0) { tab = 0 }
    // Keeps each destination's saveable state (an unsent idea, the picked day) while another is showing.
    val saved = rememberSaveableStateHolder()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            BottomBar(tab, onTab = { tab = it }, onCentre = if (ideasTab) ideaActions.record else actions.add)
        },
    ) { padding ->
        if (tab == CALENDAR_TAB || tab == SETTINGS_TAB) {
            val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
            Box(Modifier.fillMaxSize().padding(bottom).consumeWindowInsets(bottom)) {
                saved.SaveableStateProvider(tab) { if (tab == CALENDAR_TAB) calendar() else settings() }
            }
            return@Scaffold
        }
        saved.SaveableStateProvider("tasks") {
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "header") {
                Header(
                    tab = tab, today = today, open = open.size, done = doneToday.size, upcoming = upcoming.size, parked = someday.size,
                    firstTimed = open.filter { it.dueMinutes != null }.minByOrNull { it.dueMinutes!! }, use24h = use24h,
                    onTab = { tab = it },
                )
            }
            if (notificationsOff) {
                item(key = "notif") {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Notifications are off, so reminders can't reach you.", Modifier.weight(1f), fontSize = 13.sp)
                        TextButton(onClick = actions.openNotificationSettings) { Text("Turn on", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (ideasTab) {
                item(key = "ideas") {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        IdeasContent(ideas, ideaActions, ideaMedia, today, clock.zone)
                    }
                }
            } else if (rows.isEmpty()) {
                item(key = "empty") { EmptyState(tab, allDone = tab == 0 && doneToday.isNotEmpty()) }
            } else {
                items(rows, key = { r -> when (r) { is Task -> r.id; is CompletedHeader -> "completed"; else -> "s$r" } }) { r ->
                    when (r) {
                        is Task -> Column {
                            Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(1.dp).background(Calm.divider()))
                            SwipeTaskRow(
                                task = r, today = today, now = now, use24h = use24h, attachments = taskMediaCounts[r.id] ?: 0,
                                onToggle = { actions.toggle(r.id) },
                                onTomorrow = { actions.tomorrow(r.id) },
                                onOpen = { actions.open(r.id) },
                            )
                        }
                        is CompletedHeader -> CompletedRow(r, onToggle = { showDone = !showDone }, onAll = { tab = CALENDAR_TAB }, anyCompleted = anyCompleted)
                        is String -> Text(r, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp))
                    }
                }
                if (tab == 0 && open.isNotEmpty()) {
                    item(key = "hint") {
                        Text("Swipe right to complete, left to move to tomorrow",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 12.dp))
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun BottomBar(tab: Int, onTab: (Int) -> Unit, onCentre: () -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        @Composable
        fun RowScope.item(target: Int, label: String, icon: ImageVector, selected: Boolean = tab == target) {
            NavigationBarItem(
                selected = selected,
                onClick = { onTab(target) },
                icon = { Icon(icon, contentDescription = null) },
                label = { Text(label, fontSize = 12.sp) },
            )
        }
        item(0, "Today", Icons.AutoMirrored.Filled.List, selected = tab < IDEAS_TAB)
        item(CALENDAR_TAB, "Calendar", Icons.Filled.DateRange)
        Box(Modifier.weight(1f).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
            val ideas = tab == IDEAS_TAB
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onCentre, onClickLabel = if (ideas) "Record an idea" else "New task"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (ideas) AppIcons.Mic else Icons.Filled.Add, if (ideas) "Record an idea" else "New task",
                    Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
        item(IDEAS_TAB, "Ideas", AppIcons.Lightbulb)
        item(SETTINGS_TAB, "Settings", AppIcons.Tune)
    }
}

@Composable
private fun Header(
    tab: Int, today: LocalDate, open: Int, done: Int, upcoming: Int, parked: Int,
    firstTimed: Task?, use24h: Boolean, onTab: (Int) -> Unit,
) {
    val next = if (tab == 0 && open > 0 && firstTimed != null) "next at " + TaskLists.timeLabel(firstTimed.dueMinutes!!, use24h) else null
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        Text(
            today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
            fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(tabTitles[tab], fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
        if (tab == 0 && open + done > 0) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    Box(Modifier.fillMaxWidth(done.toFloat() / (open + done)).height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                }
                Spacer(Modifier.width(12.dp))
                Text("$done of ${open + done} done", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        val subtitle = when (tab) {
            0 -> next ?: "Nothing planned yet".takeIf { open + done == 0 }
            1 -> "$upcoming planned"
            2 -> "$parked parked"
            else -> null
        }
        if (subtitle != null) Text(subtitle, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        if (tab < IDEAS_TAB) {
            Row(
                Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp).selectableGroup(),
            ) {
                listOf(if (open > 0) "Today · $open" else "Today", "Upcoming", "Someday").forEachIndexed { i, label ->
                    val selected = tab == i
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .selectable(selected = selected, role = Role.Tab, onClick = { onTab(i) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun CompletedRow(header: CompletedHeader, onToggle: () -> Unit, onAll: () -> Unit, anyCompleted: Boolean) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Calm.divider()))
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(onClick = onToggle).padding(horizontal = 20.dp).height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (header.expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null,
                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text("Completed · ${header.count}", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (anyCompleted) TextButton(onClick = onAll) { Text("Calendar", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun EmptyState(tab: Int, allDone: Boolean) {
    val (title, hint) = when (tab) {
        0 -> if (allDone) "All done for today" to "Nice work. Enjoy the rest of the day." else "All clear" to "Tap + to add one"
        1 -> "Nothing planned" to "Tasks you move to later show up here"
        else -> "No someday tasks" to "Park tasks here to get them off today"
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 56.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(hint, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeTaskRow(task: Task, today: LocalDate, now: Long, use24h: Boolean, attachments: Int, onToggle: () -> Unit, onTomorrow: () -> Unit, onOpen: () -> Unit) {
    val canDefer = task.status == TaskStatus.ACTIVE
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> onToggle()
                SwipeToDismissBoxValue.EndToStart -> if (canDefer) onTomorrow()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false // snap back; the list updates from the database
        },
        positionalThreshold = { it * 0.35f },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromEndToStart = canDefer,
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val color by animateColorAsState(
                when (state.dismissDirection) {
                    SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primary
                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.secondary
                    else -> Color.Transparent
                }, label = "swipe",
            )
            Box(Modifier.fillMaxSize().background(color).padding(horizontal = 22.dp),
                contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd) {
                if (state.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    val on = if (toRight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondary
                    Text(if (toRight) (if (task.isDone) "Reopen" else "Done") else "Tomorrow »", color = on, fontWeight = FontWeight.Bold)
                }
            }
        },
    ) {
        // The swipe has no screen-reader equivalent, so offer the same move as a named action.
        TaskRow(task, today, now, use24h, onToggle, onOpen, attachments, onTomorrow = onTomorrow.takeIf { canDefer })
    }
}

/** Flat row: priority ring, title, one line of colour-coded detail. */
@Composable
internal fun TaskRow(
    task: Task, today: LocalDate, now: Long, use24h: Boolean, onToggle: () -> Unit, onOpen: () -> Unit,
    attachments: Int = 0, onTomorrow: (() -> Unit)? = null,
) {
    val due = if (task.isDone) null else TaskLists.dueLine(task, now, use24h)
    val meta = TaskLists.meta(task, today, skipTime = due != null, use24h = use24h)
    val pop by animateFloatAsState(if (task.isDone) 1f else 0f, spring(dampingRatio = 0.4f), label = "pop")
    Row(
        // Solid, so the swipe action colour only shows where the row has moved away.
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable(onClick = onOpen)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).taskCheckbox(task.title, task.priority, task.isDone, onToggle), contentAlignment = Alignment.Center) {
            Box(Modifier.scale(1f + 0.6f * pop * (1f - pop))) { PriorityRing(task.priority, task.isDone, 24.dp) }
        }
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(
                task.title,
                fontSize = 17.sp,
                fontWeight = if (task.priority == Priority.HIGH && !task.isDone) FontWeight.SemiBold else FontWeight.Medium,
                textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
                color = if (task.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (due != null) {
                val color = if (due.second) MaterialTheme.colorScheme.error else Calm.amber()
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Clock, null, Modifier.size(13.dp), tint = color)
                    Spacer(Modifier.width(4.dp))
                    Text(due.first, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color)
                }
            }
            if (meta.isNotEmpty() || attachments > 0) {
                val late = task.rolloverCount > 0 && !task.isDone
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (meta.isNotEmpty()) {
                        Text(meta, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f, fill = false),
                            fontWeight = if (late) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (attachments > 0) {
                        if (meta.isNotEmpty()) Spacer(Modifier.width(8.dp))
                        Icon(AppIcons.Attach, "$attachments attachments", Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("$attachments", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (onTomorrow != null) {
            IconButton(onClick = onTomorrow) {
                Text("»", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = "Move to tomorrow" })
            }
        }
    }
}

/** The priority ring is only drawn, so say what it is and what tapping it does. */
internal fun Modifier.taskCheckbox(title: String, priority: Int, done: Boolean, onToggle: () -> Unit): Modifier =
    toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() }).semantics {
        contentDescription = if (priority == Priority.NONE) title else "$title, ${Priority.labels[priority].lowercase()} priority"
        stateDescription = if (done) "Done" else "Not done"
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

// ============================================================================= settings

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val use24h = remember { DateFormat.is24HourFormat(context) }
    var prefs by remember { mutableStateOf(NotifySettings.load(context)) }
    var editingTime by remember { mutableStateOf<String?>(null) }

    fun update(p: NotifyPrefs) {
        prefs = p
        NotifySettings.save(context, p)
        scope.launch { TaskRepository.get(context).onChanged() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(bottom = 24.dp)) {
        Text("Settings", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp,
            modifier = Modifier.padding(start = 20.dp, top = 16.dp))

        SectionHeader("Widget")
        SettingValue("Add widget to home screen", "Or long-press the home screen → Widgets → Pocket Todo", "") { requestPinWidget(context) }

        SectionHeader("Notifications")
        SettingSwitch("Task reminders", "Before a task is due, and if it's still not done", prefs.remindersEnabled) { update(prefs.copy(remindersEnabled = it)) }
        SettingDivider()
        var menu by remember { mutableStateOf(false) }
        Box {
            SettingValue("Default reminder", null, Reminders.label(prefs.defaultReminderMinutes)) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Reminders.options.forEach { o ->
                    DropdownMenuItem(text = { Text(Reminders.label(o)) }, onClick = { update(prefs.copy(defaultReminderMinutes = o)); menu = false })
                }
            }
        }
        SettingDivider()
        SettingSwitch("Morning plan", TaskLists.timeLabel(prefs.morningMinutes, use24h) + " · tap to change time", prefs.morningEnabled,
            onSubtitleClick = { editingTime = "morning" }) { update(prefs.copy(morningEnabled = it)) }
        SettingDivider()
        SettingSwitch("Evening check-in", TaskLists.timeLabel(prefs.eveningMinutes, use24h) + " · tap to change time", prefs.eveningEnabled,
            onSubtitleClick = { editingTime = "evening" }) { update(prefs.copy(eveningEnabled = it)) }

        HistorySettings()

        BackupSettingsSection()

        SectionHeader("Battery and background")
        SettingValue("Allow background activity", "So reminders and the widget update on time", "") {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
        }
        SettingDivider()
        SettingValue("Reminders arriving late?", "Some phone makers stop background apps. See the fix for yours", "") {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(batteryHelpUrl()))) }
        }

        SectionHeader("Feedback")
        SettingValue("Email feedback", "Opens a draft in your email app", "") { emailFeedback(context) }
        SettingDivider()
        SettingValue("Report on GitHub", "A public issue, in your browser. Needs a GitHub account", "") { sendFeedback(context) }

        AboutFooter()
    }

    editingTime?.let { which ->
        val initial = if (which == "morning") prefs.morningMinutes else prefs.eveningMinutes
        TimeDialog(which, initial, use24h, onDismiss = { editingTime = null }) { m ->
            update(if (which == "morning") prefs.copy(morningMinutes = m) else prefs.copy(eveningMinutes = m))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(which: String, initial: Int, use24h: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initial / 60, initial % 60, use24h)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (which == "morning") "Morning plan time" else "Evening check-in time") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun AboutFooter() {
    Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).background(Color(0xFF0F6B5C), CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, tint = Color.White, modifier = Modifier.size(84.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("Pocket Todo", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Text("Version ${BuildConfig.VERSION_NAME} · works offline, no account", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SectionHeader(text: String) {
    Text(text.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 4.dp))
}

@Composable
internal fun SettingDivider() = Box(Modifier.padding(start = 20.dp).fillMaxWidth().height(1.dp).background(Calm.divider()))

@Composable
internal fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onSubtitleClick: (() -> Unit)? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 13.sp,
                color = if (onSubtitleClick != null && checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (onSubtitleClick != null && checked) Modifier.clickable(onClick = onSubtitleClick).padding(vertical = 2.dp) else Modifier)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
internal fun SettingValue(title: String, subtitle: String?, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (value.isNotEmpty()) Text(value, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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

private fun openNotificationSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
}

private fun requestPinWidget(context: Context) {
    val mgr = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, TodoWidgetReceiver::class.java)
    if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(provider, null, null)
    else Toast.makeText(context, "Long-press the home screen → Widgets → Pocket Todo", Toast.LENGTH_LONG).show()
}
