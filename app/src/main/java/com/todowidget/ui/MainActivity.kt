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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.todowidget.data.Priority
import com.todowidget.data.Reminders
import com.todowidget.data.Task
import com.todowidget.data.TaskLists
import com.todowidget.data.TaskRepository
import com.todowidget.notify.Notifier
import com.todowidget.notify.NotifyPrefs
import com.todowidget.notify.NotifySettings
import com.todowidget.scheduling.DayChangeScheduler
import com.todowidget.ui.theme.PriorityRing
import com.todowidget.ui.theme.TodoTheme
import com.todowidget.widget.TodoWidgetReceiver
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DayChangeScheduler.schedule(this)
        Notifier.createChannels(this)
        setContent { TodoTheme { MainScreen() } }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { TaskRepository.get(this@MainActivity).rolloverAndRefresh() }
    }
}

private val tabs = listOf("Today", "Upcoming", "Someday", "Done")

@Composable
private fun MainScreen() {
    val context = LocalContext.current
    val repo = remember { TaskRepository.get(context) }
    val scope = rememberCoroutineScope()
    val all by remember { repo.observeAll() }.collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val now = System.currentTimeMillis()
    val use24h = remember { DateFormat.is24HourFormat(context) }
    val askNotifications = rememberNotificationPermission()
    LaunchedEffect(Unit) { askNotifications() }

    val (done, total) = TaskLists.progress(all, today)
    val open = TaskLists.openToday(all, today)
    val rows: List<Any> = when (tab) {
        0 -> buildList {
            addAll(open)
            val d = TaskLists.doneToday(all, today)
            if (d.isNotEmpty()) { add(CompletedHeader(d.size)); if (showDone) addAll(d) }
        }
        1 -> buildList {
            var last: Long? = null
            TaskLists.upcoming(all, today).forEach { t ->
                if (t.date != last) add(TaskLists.sectionLabel(t.localDate!!, today))
                add(t); last = t.date
            }
        }
        2 -> TaskLists.someday(all)
        else -> TaskLists.done(all)
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Header, mirrors the widget.
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(today.dayOfMonth.toString(), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(TaskLists.weekdayName(today), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (total == 0) "Nothing planned" else "$done of $total done",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (total > 0) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { done.toFloat() / total },
                            modifier = Modifier.size(44.dp),
                            strokeWidth = 5.dp,
                            trackColor = MaterialTheme.colorScheme.secondaryContainer,
                        )
                        Text("${done * 100 / total}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = { requestPinWidget(context) }) {
                    Icon(Icons.Filled.Home, contentDescription = "Add widget to home screen")
                }
                IconButton(onClick = { settingsOpen = true }) {
                    Icon(Icons.Filled.Settings, contentDescription = "Notification settings")
                }
            }

            // Pill tabs.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEachIndexed { i, label ->
                    val sel = tab == i
                    Row(
                        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                            .then(if (sel) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                            .clickable { tab = i }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (i == 0 && open.isNotEmpty()) {
                            Spacer(Modifier.width(6.dp))
                            Text(open.size.toString(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 1.dp))
                        }
                    }
                }
            }

            if (!Notifier.canPost(context)) {
                Banner("Notifications are off — reminders can't reach you.", "Turn on") { openNotificationSettings(context) }
            }

            if (rows.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (tab == 0) "All clear" else "Nothing here", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        if (tab == 0) Text("Tap + to add a task", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                if (tab == 3) {
                    TextButton(onClick = { scope.launch { repo.clearCompleted() } }, modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) {
                        Text("Clear completed")
                    }
                }
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(bottom = 112.dp),
                ) {
                    item {
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(MaterialTheme.colorScheme.surface))
                    }
                    items(rows, key = { r -> when (r) { is Task -> r.id; is CompletedHeader -> -1L; else -> "s$r" } }) { r ->
                        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                            when (r) {
                                is Task -> TaskItem(r, today, now, use24h,
                                    onToggle = { scope.launch { repo.toggleDone(r.id) } },
                                    onOpen = { openTask(context, r.id) })
                                is CompletedHeader -> Row(
                                    Modifier.fillMaxWidth().clickable { showDone = !showDone }.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text((if (showDone) "▴  " else "▾  ") + "Completed · ${r.count}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
                                }
                                is String -> Text(r, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp))
                            }
                        }
                    }
                    item {
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)).background(MaterialTheme.colorScheme.surface))
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { context.startActivity(Intent(context, TaskEditorActivity::class.java)) },
            shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "Add task") }
    }

    if (settingsOpen) NotificationSettingsSheet(onClose = { settingsOpen = false })
}

private data class CompletedHeader(val count: Int)

@Composable
private fun TaskItem(task: Task, today: LocalDate, now: Long, use24h: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val overdue = TaskLists.isOverdue(task, now)
    val soon = TaskLists.minutesUntilDue(task, now) != null
    val meta = TaskLists.meta(task, today, skipTime = overdue || soon, use24h = use24h)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
            PriorityRing(task.priority, task.isDone, 22.dp)
        }
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(
                task.title,
                fontSize = 16.sp,
                fontWeight = if (task.priority == Priority.HIGH && !task.isDone) FontWeight.SemiBold else FontWeight.Medium,
                textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
                color = if (task.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if ((overdue || soon) && task.dueMinutes != null) {
                    val bg = if (overdue) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
                    val fg = if (overdue) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
                    Text((if (overdue) "Overdue · " else "Due soon · ") + TaskLists.timeLabel(task.dueMinutes, use24h),
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg,
                        modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp))
                    if (meta.isNotEmpty()) Spacer(Modifier.width(6.dp))
                }
                if (meta.isNotEmpty()) {
                    Text(meta, fontSize = 12.sp,
                        color = if (task.rolloverCount > 0 && !task.isDone) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.surfaceVariant)
}

@Composable
private fun Banner(text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, modifier = Modifier.weight(1f), fontSize = 13.sp, color = MaterialTheme.colorScheme.onErrorContainer)
        TextButton(onClick = onClick) { Text(action, fontWeight = FontWeight.Bold) }
    }
}

// ============================================================================= settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationSettingsSheet(onClose: () -> Unit) {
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

    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text("Notifications", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            SettingSwitch("Task reminders", "Before a task is due, and if it's still not done at its due time",
                prefs.remindersEnabled) { update(prefs.copy(remindersEnabled = it)) }
            var menu by remember { mutableStateOf(false) }
            Box {
                SettingValue("Default reminder", "For new tasks with a due time", Reminders.label(prefs.defaultReminderMinutes)) { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    Reminders.options.forEach { o ->
                        DropdownMenuItem(text = { Text(Reminders.label(o)) }, onClick = { update(prefs.copy(defaultReminderMinutes = o)); menu = false })
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SettingSwitch("Morning plan", "What's on today, and what carried over", prefs.morningEnabled) { update(prefs.copy(morningEnabled = it)) }
            if (prefs.morningEnabled) SettingValue("Time", null, TaskLists.timeLabel(prefs.morningMinutes, use24h)) { editingTime = "morning" }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SettingSwitch("Evening check-in", "Tasks still open, with \"Move all to tomorrow\"", prefs.eveningEnabled) { update(prefs.copy(eveningEnabled = it)) }
            if (prefs.eveningEnabled) SettingValue("Time", null, TaskLists.timeLabel(prefs.eveningMinutes, use24h)) { editingTime = "evening" }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SettingValue("Battery (OnePlus)", "Allow background activity so reminders arrive on time", "Open") {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
            }
        }
    }

    editingTime?.let { which ->
        val initial = if (which == "morning") prefs.morningMinutes else prefs.eveningMinutes
        val state = rememberTimePickerState(initial / 60, initial % 60, use24h)
        AlertDialog(
            onDismissRequest = { editingTime = null },
            title = { Text(if (which == "morning") "Morning plan time" else "Evening check-in time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val m = state.hour * 60 + state.minute
                    update(if (which == "morning") prefs.copy(morningMinutes = m) else prefs.copy(eveningMinutes = m))
                    editingTime = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editingTime = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingValue(title: String, subtitle: String?, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun openTask(context: Context, id: Long) {
    context.startActivity(Intent(context, TaskEditorActivity::class.java).putExtra(TaskEditorActivity.EXTRA_TASK_ID, id))
}

private fun openNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    )
}

private fun requestPinWidget(context: Context) {
    val mgr = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, TodoWidgetReceiver::class.java)
    if (mgr.isRequestPinAppWidgetSupported) {
        mgr.requestPinAppWidget(provider, null, null)
    } else {
        Toast.makeText(context, "Long-press the home screen → Widgets → Todo", Toast.LENGTH_LONG).show()
    }
}
