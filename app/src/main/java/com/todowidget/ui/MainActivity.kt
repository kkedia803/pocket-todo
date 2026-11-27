package com.todowidget.ui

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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.todowidget.data.Idea
import com.todowidget.data.IdeaRepository
import com.todowidget.data.Priority
import com.todowidget.ideas.IdeaActions
import com.todowidget.ideas.IdeasContent
import com.todowidget.ideas.RecordIdeaActivity
import com.todowidget.ui.theme.AppIcons
import com.todowidget.data.Reminders
import com.todowidget.data.Task
import com.todowidget.data.TaskLists
import com.todowidget.data.TaskRepository
import com.todowidget.data.TaskStatus
import com.todowidget.notify.Notifier
import com.todowidget.notify.NotifyPrefs
import com.todowidget.notify.NotifySettings
import com.todowidget.scheduling.DayChangeScheduler
import com.todowidget.ui.theme.Glass
import com.todowidget.ui.theme.GlassBackground
import com.todowidget.ui.theme.LiquidIconButton
import com.todowidget.ui.theme.LiquidTab
import com.todowidget.ui.theme.LiquidTabBar
import com.todowidget.ui.theme.LocalLiquidBackdrop
import com.todowidget.ui.theme.PriorityRing
import com.todowidget.ui.theme.TodoTheme
import com.todowidget.ui.theme.contentCard
import com.todowidget.ui.theme.liquidBackdropSource
import com.todowidget.ui.theme.rememberLiquidBackdrop
import com.todowidget.widget.TodoWidgetReceiver
import com.todowidget.widget.WidgetState
import com.todowidget.widget.WidgetStyle
import com.todowidget.widget.WidgetUpdater
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DayChangeScheduler.schedule(this)
        Notifier.createChannels(this)
        setContent { TodoTheme { AppRoot() } }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { TaskRepository.get(this@MainActivity).rolloverAndRefresh() }
    }
}

@Composable
private fun AppRoot() {
    var settings by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = settings) { settings = false }
    AnimatedContent(
        targetState = settings,
        transitionSpec = {
            if (targetState) (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 6 } + fadeOut())
            else (slideInHorizontally { -it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
        },
        label = "screen",
    ) { s ->
        if (s) SettingsScreen(onBack = { settings = false }) else HomeScreen(onSettings = { settings = true })
    }
}

/**
 * Two layers, Liquid Glass style: [content] is recorded as the backdrop; [controls] float on top
 * and refract it. Controls are siblings of the content, never inside it.
 */
@Composable
fun LiquidScaffold(content: @Composable () -> Unit, controls: @Composable () -> Unit) {
    val backdrop = rememberLiquidBackdrop()
    CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().liquidBackdropSource(backdrop)) {
                GlassBackground { content() }
            }
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) { controls() }
        }
    }
}

/** Everything the home screen can do, so the UI stays free of database code (and previewable). */
class HomeActions(
    val toggle: (Long) -> Unit = {},
    val tomorrow: (Long) -> Unit = {},
    val open: (Long) -> Unit = {},
    val add: () -> Unit = {},
    val clearCompleted: () -> Unit = {},
    val pinWidget: () -> Unit = {},
    val openNotificationSettings: () -> Unit = {},
    val settings: () -> Unit = {},
)

private val tabTitles = listOf("Today", "Upcoming", "Someday", "Done", "Ideas")
private const val IDEAS_TAB = 4

// ============================================================================= home

@Composable
private fun HomeScreen(onSettings: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { TaskRepository.get(context) }
    val scope = rememberCoroutineScope()
    val all by remember { repo.observeAll() }.collectAsState(initial = emptyList())
    val ideaRepo = remember { IdeaRepository.get(context) }
    val ideas by remember { ideaRepo.observeAll() }.collectAsState(initial = emptyList())
    val ideaActions = remember {
        IdeaActions(
            addText = { t -> scope.launch { ideaRepo.addText(t) } },
            record = { context.startActivity(Intent(context, RecordIdeaActivity::class.java)) },
            update = { id, t -> scope.launch { ideaRepo.updateText(id, t) } },
            delete = { idea -> scope.launch { ideaRepo.delete(idea) } },
            audioFile = { idea -> ideaRepo.audioFile(idea) },
        )
    }
    val askNotifications = rememberNotificationPermission()
    LaunchedEffect(Unit) { askNotifications() }
    val actions = remember {
        HomeActions(
            toggle = { id -> scope.launch { repo.toggleDone(id) } },
            tomorrow = { id -> scope.launch { repo.deferToTomorrow(id) } },
            open = { id -> openTask(context, id) },
            add = { context.startActivity(Intent(context, TaskEditorActivity::class.java)) },
            clearCompleted = { scope.launch { repo.clearCompleted() } },
            pinWidget = { requestPinWidget(context) },
            openNotificationSettings = { openNotificationSettings(context) },
            settings = onSettings,
        )
    }
    LiquidHome(all, notificationsOff = !Notifier.canPost(context), actions = actions, ideas = ideas, ideaActions = ideaActions)
}

@Composable
fun LiquidHome(
    all: List<Task>,
    notificationsOff: Boolean,
    actions: HomeActions,
    initialTab: Int = 0,
    ideas: List<Idea> = emptyList(),
    ideaActions: IdeaActions = IdeaActions(),
) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    val today = LocalDate.now()
    val open = remember(all, today) { TaskLists.openToday(all, today) }
    LiquidScaffold(
        content = { HomeContent(all, tab, notificationsOff, actions, ideas, ideaActions) },
        controls = {
            // Top-right floating buttons
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp, end = 16.dp), horizontalArrangement = Arrangement.End) {
                LiquidIconButton(Icons.Filled.Home, "Add widget to home screen", onClick = actions.pinWidget)
                Spacer(Modifier.width(10.dp))
                LiquidIconButton(Icons.Filled.Settings, "Settings", onClick = actions.settings)
            }
            // Bottom: tab bar + new-task button
            Box(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.BottomCenter) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidTabBar(
                        tabs = listOf(
                            LiquidTab("Today", Icons.AutoMirrored.Filled.List, badge = open.size),
                            LiquidTab("Upcoming", Icons.Filled.DateRange),
                            LiquidTab("Someday", Icons.Filled.Star),
                            LiquidTab("Done", Icons.Filled.Done),
                            LiquidTab("Ideas", AppIcons.Lightbulb),
                        ),
                        selected = tab,
                        onSelect = { tab = it },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    // On the Ideas tab the floating button records a voice idea; elsewhere it adds a task.
                    val ideasTab = tab == IDEAS_TAB
                    LiquidIconButton(
                        if (ideasTab) AppIcons.Mic else Icons.Filled.Add,
                        if (ideasTab) "Record an idea" else "New task",
                        size = 64.dp,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                        iconTint = MaterialTheme.colorScheme.onPrimary,
                        onClick = if (ideasTab) ideaActions.record else actions.add,
                    )
                }
            }
        },
    )
}

@Composable
private fun HomeContent(all: List<Task>, tab: Int, notificationsOff: Boolean, actions: HomeActions, ideas: List<Idea>, ideaActions: IdeaActions) {
    val context = LocalContext.current
    var showDone by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val now = System.currentTimeMillis()
    val use24h = remember { DateFormat.is24HourFormat(context) }

    val open = remember(all, today) { TaskLists.openToday(all, today) }
    val doneToday = remember(all, today) { TaskLists.doneToday(all, today) }
    val upcoming = remember(all, today) { TaskLists.upcoming(all, today) }
    val rows: List<Any> = remember(all, tab, showDone, today) {
        when (tab) {
            0 -> open + if (showDone) doneToday else emptyList()
            1 -> buildList {
                var last: Long? = null
                upcoming.forEach { t -> if (t.date != last) add(TaskLists.sectionLabel(t.localDate!!, today)); add(t); last = t.date }
            }
            2 -> TaskLists.someday(all)
            else -> TaskLists.done(all)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            // Room at the bottom so the last row can scroll out from under the floating tab bar.
            .padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.padding(start = 4.dp, end = 120.dp)) {
            Text(
                today.format(DateTimeFormatter.ofPattern("EEEE, d MMM")).uppercase(),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(tabTitles[tab], fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp)
        }

        if (tab == IDEAS_TAB) {
            IdeasContent(ideas, ideaActions)
            return@Column
        }

        if (tab == 0) {
            ProgressCard(done = doneToday.size, total = doneToday.size + open.size, open = open, upcomingCount = upcoming.size, now = now, use24h = use24h)
        }

        if (notificationsOff) {
            Row(
                Modifier.fillMaxWidth().contentCard(RoundedCornerShape(20.dp)).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Notifications are off, so reminders can't reach you.", Modifier.weight(1f), fontSize = 13.sp)
                TextButton(onClick = actions.openNotificationSettings) { Text("Turn on", fontWeight = FontWeight.Bold) }
            }
        }

        if (tab == 3 && rows.isNotEmpty()) {
            TextButton(onClick = actions.clearCompleted, modifier = Modifier.align(Alignment.End)) { Text("Clear completed") }
        }

        if (rows.isEmpty()) {
            EmptyCard(tab, allDone = tab == 0 && doneToday.isNotEmpty())
        } else {
            Column(Modifier.fillMaxWidth().contentCard().animateContentSize().padding(vertical = 4.dp)) {
                var prevWasRow = false
                rows.forEach { r ->
                    when (r) {
                        is Task -> key(r.id) {
                            if (prevWasRow) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(1.dp).background(Glass.divider()))
                            SwipeTaskRow(
                                task = r, today = today, now = now, use24h = use24h,
                                onToggle = { actions.toggle(r.id) },
                                onTomorrow = { actions.tomorrow(r.id) },
                                onOpen = { actions.open(r.id) },
                            )
                            prevWasRow = true
                        }
                        is String -> {
                            Text(r, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp))
                            prevWasRow = false
                        }
                    }
                }
            }
            if (tab == 0 && doneToday.isNotEmpty()) {
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable { showDone = !showDone }.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text((if (showDone) "Hide completed" else "Show completed") + " · ${doneToday.size}",
                        fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (tab == 0 && open.isNotEmpty()) {
                Text("Swipe right to complete, left to move to tomorrow",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun ProgressCard(done: Int, total: Int, open: List<Task>, upcomingCount: Int, now: Long, use24h: Boolean) {
    val fraction by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, spring(dampingRatio = 0.9f), label = "progress")
    val soon = open.count { TaskLists.minutesUntilDue(it, now) != null || TaskLists.isOverdue(it, now) }
    val carried = open.count { it.rolloverCount > 0 }
    val firstTimed = open.filter { it.dueMinutes != null }.minByOrNull { it.dueMinutes!! }
    Column(Modifier.fillMaxWidth().contentCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(if (total == 0) "Nothing planned yet" else "$done of $total done", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (firstTimed != null) {
                Text("first at " + TaskLists.timeLabel(firstTimed.dueMinutes!!, use24h), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Glass.divider())) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("$soon", "due soon", Modifier.weight(1f))
            Stat("$carried", "carried over", Modifier.weight(1f), warn = carried > 0)
            Stat("$upcomingCount", "upcoming", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier, warn: Boolean = false) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Glass.divider()).padding(10.dp)) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyCard(tab: Int, allDone: Boolean) {
    val (title, hint) = when (tab) {
        0 -> if (allDone) "All done for today" to "Nice work. Enjoy the rest of the day." else "All clear" to "Tap + to add a task"
        1 -> "Nothing planned" to "Tasks you defer show up here"
        2 -> "No someday ideas" to "Park tasks here to get them off today"
        else -> "Nothing completed yet" to "Finished tasks are kept for 30 days"
    }
    Column(Modifier.fillMaxWidth().contentCard().padding(vertical = 36.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(hint, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeTaskRow(task: Task, today: LocalDate, now: Long, use24h: Boolean, onToggle: () -> Unit, onTomorrow: () -> Unit, onOpen: () -> Unit) {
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
                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.tertiary
                    else -> Color.Transparent
                }, label = "swipe",
            )
            Box(Modifier.fillMaxSize().background(color).padding(horizontal = 22.dp),
                contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd) {
                if (state.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    Text(if (toRight) (if (task.isDone) "Reopen" else "Done") else "Tomorrow »", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
    ) {
        TaskRow(task, today, now, use24h, onToggle, onOpen)
    }
}

@Composable
private fun TaskRow(task: Task, today: LocalDate, now: Long, use24h: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val overdue = TaskLists.isOverdue(task, now)
    val soon = TaskLists.minutesUntilDue(task, now) != null
    val meta = TaskLists.meta(task, today, skipTime = overdue || soon, use24h = use24h)
    val pop by animateFloatAsState(if (task.isDone) 1f else 0f, spring(dampingRatio = 0.4f), label = "pop")
    Row(
        // Solid (card colour) so the swipe action colour only shows where the row has moved away.
        Modifier.fillMaxWidth().background(Glass.card()).clickable(onClick = onOpen).padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
            Box(Modifier.scale(1f + 0.6f * pop * (1f - pop))) { PriorityRing(task.priority, task.isDone, 22.dp) }
        }
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(
                task.title,
                fontSize = 16.sp,
                fontWeight = if (task.priority == Priority.HIGH && !task.isDone) FontWeight.SemiBold else FontWeight.Medium,
                textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
                color = if (task.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (((overdue || soon) && task.dueMinutes != null) || meta.isNotEmpty()) {
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    if ((overdue || soon) && task.dueMinutes != null) {
                        val bg = if (overdue) MaterialTheme.colorScheme.error.copy(alpha = 0.14f) else Color(0xFFFFB45A).copy(alpha = 0.32f)
                        val fg = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        Text((if (overdue) "Overdue · " else "Due soon · ") + TaskLists.timeLabel(task.dueMinutes, use24h),
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp))
                        if (meta.isNotEmpty()) Spacer(Modifier.width(6.dp))
                    }
                    if (meta.isNotEmpty()) {
                        Text(meta, fontSize = 12.sp, maxLines = 1,
                            color = if (task.rolloverCount > 0 && !task.isDone) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ============================================================================= settings

@Composable
private fun SettingsScreen(onBack: () -> Unit) {
    LiquidScaffold(
        content = { SettingsContent() },
        controls = {
            Row(Modifier.statusBarsPadding().padding(start = 16.dp, top = 10.dp)) {
                LiquidIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = onBack)
            }
        },
    )
}

@Composable
private fun SettingsContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val use24h = remember { DateFormat.is24HourFormat(context) }
    var prefs by remember { mutableStateOf(NotifySettings.load(context)) }
    var style by remember { mutableStateOf(WidgetState.style(context)) }
    var editingTime by remember { mutableStateOf<String?>(null) }

    fun update(p: NotifyPrefs) {
        prefs = p
        NotifySettings.save(context, p)
        scope.launch { TaskRepository.get(context).onChanged() }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp).padding(top = 70.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Settings", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp, modifier = Modifier.padding(start = 4.dp))

        SectionHeader("Widget style")
        Row(Modifier.fillMaxWidth().contentCard().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WidgetStyle.entries.forEach { s ->
                StyleOption(s, selected = s == style, modifier = Modifier.weight(1f)) {
                    style = s
                    WidgetState.setStyle(context, s)
                    scope.launch { WidgetUpdater.updateAll(context, fresh = false) }
                }
            }
        }
        Text("Liquid adapts its text colour to your wallpaper. Pick Frosted if your wallpaper is very busy.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))

        SectionHeader("Notifications")
        Column(Modifier.fillMaxWidth().contentCard()) {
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
        }

        SectionHeader("OnePlus")
        Column(Modifier.fillMaxWidth().contentCard()) {
            SettingValue("Allow background activity", "So reminders and the widget update on time", "") {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
            }
        }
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
private fun StyleOption(style: WidgetStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val (fill, rim) = when (style) {
        WidgetStyle.GLASS -> Color.White.copy(0.14f) to 0.95f
        WidgetStyle.FROSTED -> Color.White.copy(0.62f) to 0.9f
        WidgetStyle.SOLID -> MaterialTheme.colorScheme.surfaceContainerHigh to 0f
    }
    Column(modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFFF9A62), Color(0xFF5B8CFF), Color(0xFFC04FD8))))
                .then(if (selected) Modifier.border(3.dp, primary, RoundedCornerShape(18.dp)) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.fillMaxWidth(0.7f).height(54.dp).clip(RoundedCornerShape(16.dp)).background(fill)
                    .border(1.2.dp, Brush.linearGradient(listOf(Color.White.copy(rim), Color.White.copy(rim * 0.15f), Color.White.copy(rim * 0.5f))), RoundedCornerShape(16.dp))
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(style.label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(text.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
}

@Composable
private fun SettingDivider() = Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(1.dp).background(Glass.divider()))

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onSubtitleClick: (() -> Unit)? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, fontSize = 12.sp,
                color = if (onSubtitleClick != null && checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (onSubtitleClick != null && checked) Modifier.clickable(onClick = onSubtitleClick).padding(vertical = 2.dp) else Modifier)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingValue(title: String, subtitle: String?, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (value.isNotEmpty()) Text(value, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ============================================================================= helpers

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
    else Toast.makeText(context, "Long-press the home screen → Widgets → Todo", Toast.LENGTH_LONG).show()
}
