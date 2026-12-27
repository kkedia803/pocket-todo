package io.github.kkedia803.pockettodo.ui

import java.util.Locale
import java.time.DayOfWeek
import io.github.kkedia803.pockettodo.data.RepeatUnit
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.ideas.rememberIdeaPlayer
import io.github.kkedia803.pockettodo.media.AttachTile
import io.github.kkedia803.pockettodo.media.AttachmentStrip
import io.github.kkedia803.pockettodo.media.MediaRepository
import io.github.kkedia803.pockettodo.media.StagedMedia
import io.github.kkedia803.pockettodo.media.item
import io.github.kkedia803.pockettodo.media.rememberMediaPicker
import io.github.kkedia803.pockettodo.media.stagedMediaSaver
import io.github.kkedia803.pockettodo.data.QuickParse
import io.github.kkedia803.pockettodo.data.Recurrence
import io.github.kkedia803.pockettodo.data.Reminders
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskLists
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.notify.NotifySettings
import io.github.kkedia803.pockettodo.ui.theme.Calm
import io.github.kkedia803.pockettodo.ui.theme.PriorityRing
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import io.github.kkedia803.pockettodo.ui.theme.priorityColor
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Bottom sheet opened from the widget, notifications and the app:
 *  - without EXTRA_TASK_ID: quick add
 *  - with EXTRA_TASK_ID: task actions + details
 */
class TaskEditorActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L).takeIf { it > 0 }
        val defaultSomeday = intent.getBooleanExtra(EXTRA_DEFAULT_SOMEDAY, false)
        setContent {
            TodoTheme {
                Scrim(onDismiss = ::finish) {
                    if (taskId == null) QuickAddSheet(defaultSomeday, close = ::finish)
                    else TaskSheet(taskId, close = ::finish)
                }
            }
        }
    }

    companion object {
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_DEFAULT_SOMEDAY = "default_someday"
    }
}

private enum class When(val label: String) { TODAY("Today"), TOMORROW("Tomorrow"), PICK("Pick date"), SOMEDAY("Someday") }

// ============================================================================= quick add

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickAddSheet(defaultSomeday: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { TaskRepository.get(context) }
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val use24h = remember { DateFormat.is24HourFormat(context) }
    val defaultReminder = remember { NotifySettings.load(context).defaultReminderMinutes }
    val askNotifications = rememberNotificationPermission()
    val media = remember { MediaRepository.get(context) }
    val player = rememberIdeaPlayer()
    var staged by rememberSaveable(stateSaver = stagedMediaSaver) { mutableStateOf(listOf<StagedMedia>()) }
    val picker = rememberMediaPicker { staged = staged + it }
    // Closing without saving throws away copies made for this sheet. Rotation also disposes the
    // sheet, but the activity isn't finishing then and the copies are still wanted.
    val stagedNow by rememberUpdatedState(staged)
    DisposableEffect(Unit) {
        onDispose { if ((context as? Activity)?.isFinishing != false) media.discard(stagedNow) }
    }

    // Saveable: the draft survives rotation, theme changes and the app being reclaimed.
    var text by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    // Explicit choices override what was parsed from the text.
    var whenOverride by rememberSaveable { mutableStateOf<When?>(if (defaultSomeday) When.SOMEDAY else null) }
    var pickedDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var priorityOverride by rememberSaveable { mutableStateOf<Int?>(null) }
    var timeOverride by rememberSaveable { mutableStateOf<Int?>(null) }
    var timeCleared by rememberSaveable { mutableStateOf(false) }
    var reminder by rememberSaveable { mutableStateOf(defaultReminder) }
    var recurrenceOverride by rememberSaveable { mutableStateOf<Recurrence?>(null) }
    var addedCount by rememberSaveable { mutableIntStateOf(0) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }

    val parsed = QuickParse.parse(text, today)
    val effWhen = whenOverride ?: when {
        parsed.someday -> When.SOMEDAY
        parsed.date == today -> When.TODAY
        parsed.date == today.plusDays(1) -> When.TOMORROW
        parsed.date != null -> When.PICK
        else -> When.TODAY
    }
    val effDate: LocalDate? = when (effWhen) {
        When.TODAY -> today
        When.TOMORROW -> today.plusDays(1)
        When.PICK -> pickedDate ?: parsed.date ?: today
        When.SOMEDAY -> null
    }
    val effPriority = priorityOverride ?: parsed.priority ?: Priority.NONE
    val effTime = if (timeCleared || effDate == null) null else timeOverride ?: parsed.dueMinutes
    val effRecurrence = recurrenceOverride ?: parsed.recurrence ?: Recurrence.NONE

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun reset() {
        text = ""; notes = ""; whenOverride = if (defaultSomeday) When.SOMEDAY else null; pickedDate = null
        priorityOverride = null; timeOverride = null; timeCleared = false; reminder = defaultReminder; recurrenceOverride = null
    }

    fun save(keepOpen: Boolean) {
        if (text.isBlank()) return
        val title = parsed.title
        val d = effDate; val p = effPriority; val t = effTime; val r = reminder; val rec = effRecurrence; val n = notes
        val files = staged
        scope.launch {
            val id = repo.add(title, d, p, rec, n, dueMinutes = t, reminderMinutes = r)
            media.attach(files, OwnerType.TASK, id)
            staged = emptyList()
            if (keepOpen) { reset(); addedCount++; focus.requestFocus() } else close()
        }
    }

    Sheet {
        Text("New task", fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
        if (addedCount > 0) {
            Text("Added $addedCount", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(10.dp))

        // Title input with a live priority ring.
        val accent = MaterialTheme.colorScheme.primary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val y = size.height - 1.dp.toPx()
                    drawLine(accent, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
                }
                .padding(start = 2.dp, end = 2.dp, bottom = 12.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PriorityRing(effPriority, done = false, size = 24.dp)
            Spacer(Modifier.width(14.dp))
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) {
                    Text("e.g. Pay bill tomorrow 6pm !high", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save(keepOpen = false) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        }

        if (parsed.hasAnything) {
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Understood:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically))
                if (parsed.someday) Tag("Someday")
                parsed.date?.let { Tag(TaskLists.dateLabel(it, today)) }
                parsed.dueMinutes?.let { Tag(TaskLists.timeLabel(it, use24h)) }
                parsed.priority?.let { Tag(Priority.labels[it], priorityColor(it)) }
                parsed.recurrence?.let { Tag(it.label) }
            }
        }

        SectionLabel("When")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            When.entries.forEach { w ->
                val label = if (w == When.PICK && effWhen == When.PICK && effDate != null) TaskLists.dateLabel(effDate, today) else w.label
                ChoiceChip(label, selected = effWhen == w) {
                    if (w == When.PICK) showDate = true else whenOverride = w
                }
            }
        }

        if (effDate != null) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(
                    label = "Due time",
                    value = effTime?.let { TaskLists.timeLabel(it, use24h) } ?: "Add time",
                    onClick = { showTime = true },
                    onClear = if (effTime != null) ({ timeCleared = true; timeOverride = null }) else null,
                    glyph = "◷",
                )
                ReminderTile(enabled = effTime != null, value = reminder, onChange = { reminder = it })
            }
        }

        SectionLabel("Priority")
        PrioritySegments(effPriority) { priorityOverride = it }

        SectionLabel("Notes")
        NotesField(notes) { notes = it }

        SectionLabel("Attachments")
        AttachmentStrip(
            items = staged.map { it.item() },
            player = player,
            busy = picker.busy,
            onRemove = { item -> item.staged?.let { media.discard(listOf(it)); staged = staged - it } },
            leading = { AttachTile(picker) },
        )

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (effDate != null) RepeatButton(effRecurrence) { recurrenceOverride = it }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Add another", primary = false, enabled = text.isNotBlank(), modifier = Modifier.weight(1f)) { save(keepOpen = true) }
            PillButton("Add", primary = true, enabled = text.isNotBlank(), modifier = Modifier.weight(1f)) { save(keepOpen = false) }
        }
    }

    if (showDate) {
        DatePickDialog(today, onDismiss = { showDate = false }) { pickedDate = it; whenOverride = When.PICK }
    }
    if (showTime) {
        TimePickDialog(effTime ?: (18 * 60), use24h, onDismiss = { showTime = false }) {
            timeOverride = it; timeCleared = false
            askNotifications()
        }
    }
    // Typing a time also asks for permission once, so the reminder can actually show up.
    LaunchedEffect(parsed.dueMinutes != null) { if (parsed.dueMinutes != null) askNotifications() }
}

// ============================================================================= task sheet

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskSheet(taskId: Long, close: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { TaskRepository.get(context) }
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val use24h = remember { DateFormat.is24HourFormat(context) }
    val defaultReminder = remember { NotifySettings.load(context).defaultReminderMinutes }
    val askNotifications = rememberNotificationPermission()

    var task by remember { mutableStateOf<Task?>(null) }
    // Edits are saveable and filled from the task only once, so recreation doesn't overwrite them.
    var loaded by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var priority by rememberSaveable { mutableIntStateOf(Priority.NONE) }
    var recurrence by rememberSaveable { mutableStateOf(Recurrence.NONE) }
    var dueMinutes by rememberSaveable { mutableStateOf<Int?>(null) }
    var reminder by rememberSaveable { mutableStateOf<Int?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var customRepeat by rememberSaveable { mutableStateOf(false) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    val media = remember { MediaRepository.get(context) }
    val player = rememberIdeaPlayer()
    val attachments by remember(taskId) { media.observeFor(OwnerType.TASK, taskId) }.collectAsState(initial = emptyList())
    val picker = rememberMediaPicker { s -> scope.launch { media.attach(listOf(s), OwnerType.TASK, taskId) } }

    LaunchedEffect(taskId) {
        val t = repo.get(taskId) ?: run { close(); return@LaunchedEffect }
        task = t
        if (!loaded) {
            title = t.title; notes = t.notes; priority = t.priority; recurrence = t.recurrence
            dueMinutes = t.dueMinutes; reminder = t.reminderMinutes
            loaded = true
        }
    }
    val t = task ?: return

    fun act(block: suspend () -> Unit) { scope.launch { block(); close() } }
    fun saveDetails() = act { repo.updateDetails(t.id, title.ifBlank { t.title }, notes, priority, recurrence, dueMinutes, reminder) }

    Sheet {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).taskCheckbox(t.title, priority, t.isDone) { act { repo.toggleDone(t.id) } },
                contentAlignment = Alignment.Center,
            ) { PriorityRing(priority, done = t.isDone, size = 24.dp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { saveDetails() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val status = when (t.status) {
                        TaskStatus.DONE -> "Completed"
                        TaskStatus.INACTIVE -> "Someday"
                        TaskStatus.ACTIVE -> t.localDate?.let { TaskLists.dateLabel(it, today) } ?: "Today"
                    }
                    Tag(status)
                    if (t.rolloverCount > 0 && !t.isDone) {
                        Tag("Carried over ${t.rolloverCount} day" + if (t.rolloverCount == 1) "" else "s", MaterialTheme.colorScheme.error)
                    }
                    if (t.deferCount > 0) Tag("Deferred ${t.deferCount}×")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionTile(if (t.isDone) "Reopen" else "Done", Icons.Filled.Check, primary = true) { act { repo.toggleDone(t.id) } }
            if (!t.isDone) {
                ActionTile("Tomorrow", Icons.Filled.KeyboardArrowRight) { act { repo.deferTo(t.id, today.plusDays(1)) } }
                ActionTile("Pick date", Icons.Filled.DateRange) { showDate = true }
                if (t.status == TaskStatus.INACTIVE) ActionTile("Activate", Icons.Filled.PlayArrow) { act { repo.activate(t.id) } }
                else ActionTile("Someday", Icons.Filled.Star) { act { repo.makeInactive(t.id) } }
            }
        }

        // Not offered for a task planned for later.
        if (!t.isDone && t.localDate?.isAfter(today) != true) {
            TextButton(onClick = { act { repo.markDoneYesterday(t.id) } }) {
                Text("I did this yesterday", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Calm.border(), RoundedCornerShape(16.dp))
        ) {
            val timed = t.status != TaskStatus.INACTIVE
            DetailRow("◷", "Due time", dueMinutes?.let { TaskLists.timeLabel(it, use24h) } ?: "Add time", enabled = timed,
                trailingClear = if (dueMinutes != null) ({ dueMinutes = null; reminder = null }) else null) { showTime = true }
            RowDivider()
            var reminderMenu by remember { mutableStateOf(false) }
            Box {
                DetailRow("🔔", "Reminder", if (dueMinutes == null) "Needs a time" else Reminders.label(reminder),
                    enabled = dueMinutes != null) { reminderMenu = true }
                DropdownMenu(expanded = reminderMenu, onDismissRequest = { reminderMenu = false }) {
                    Reminders.options.forEach { o ->
                        DropdownMenuItem(text = { Text(Reminders.label(o)) }, onClick = { reminder = o; reminderMenu = false })
                    }
                }
            }
            RowDivider()
            var priorityMenu by remember { mutableStateOf(false) }
            Box {
                DetailRow("⚑", "Priority", Priority.labels[priority], valueColor = priorityColor(priority).takeIf { priority > 0 }) { priorityMenu = true }
                DropdownMenu(expanded = priorityMenu, onDismissRequest = { priorityMenu = false }) {
                    Priority.labels.forEachIndexed { i, l ->
                        DropdownMenuItem(
                            text = { Text(l) },
                            leadingIcon = { PriorityRing(i, done = false, size = 16.dp) },
                            onClick = { priority = i; priorityMenu = false },
                        )
                    }
                }
            }
            RowDivider()
            var repeatMenu by remember { mutableStateOf(false) }
            Box {
                DetailRow("⟳", "Repeat", recurrence.label, enabled = timed) { repeatMenu = true }
                DropdownMenu(expanded = repeatMenu, onDismissRequest = { repeatMenu = false }) {
                    Recurrence.presets.forEach { r ->
                        DropdownMenuItem(text = { Text(r.label) }, onClick = { recurrence = r; repeatMenu = false })
                    }
                    DropdownMenuItem(text = { Text("Custom…") }, onClick = { repeatMenu = false; customRepeat = true })
                }
            }
        }

        SectionLabel("Notes")
        NotesField(notes) { notes = it }

        SectionLabel("Attachments")
        AttachmentStrip(
            items = attachments.map { media.item(it) },
            player = player,
            busy = picker.busy,
            onRemove = { item -> item.attachment?.let { a -> scope.launch { media.delete(a) } } },
            leading = { AttachTile(picker) },
        )

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (confirmDelete) act { repo.delete(t.id) } else confirmDelete = true }) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (confirmDelete) "Tap again to delete" else "Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            PillButton("Save", primary = true, enabled = title.isNotBlank(), modifier = Modifier.width(140.dp)) { saveDetails() }
        }
    }

    if (customRepeat) {
        CustomRepeatDialog(recurrence, onDismiss = { customRepeat = false }) { recurrence = it; customRepeat = false }
    }
    if (showDate) {
        DatePickDialog(today, onDismiss = { showDate = false }) { d -> act { repo.deferTo(t.id, d) } }
    }
    if (showTime) {
        TimePickDialog(dueMinutes ?: (18 * 60), use24h, onDismiss = { showTime = false }) {
            if (dueMinutes == null && reminder == null) reminder = defaultReminder
            dueMinutes = it
            askNotifications()
        }
    }
}

// ============================================================================= building blocks

@Composable
internal fun Scrim(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.36f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) { content() }
}

/** Standard modal bottom sheet: solid surface, 28dp top corners, flush with the bottom edge. */
@Composable
internal fun Sheet(content: @Composable () -> Unit) {
    Surface(
        // Swallow taps so touching the sheet doesn't dismiss it.
        modifier = Modifier.fillMaxWidth().imePadding()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.heightIn(max = 760.dp).verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).width(32.dp).height(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outlineVariant)
            )
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
internal fun PillButton(label: String, primary: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val p = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .height(48.dp)
            .clip(shape)
            .then(if (primary) Modifier.background(if (enabled) p else p.copy(alpha = 0.35f)) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                primary -> MaterialTheme.colorScheme.onPrimary
                enabled -> p
                else -> p.copy(alpha = 0.4f)
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Spacer(Modifier.height(16.dp))
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Tag(text: String, color: Color? = null) {
    val c = color ?: MaterialTheme.colorScheme.onSecondaryContainer
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = c,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (color == null) MaterialTheme.colorScheme.secondaryContainer else c.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(shape)
            .then(
                if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                else Modifier.border(1.dp, Calm.border(), shape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RowScope.Tile(
    label: String,
    value: String,
    onClick: () -> Unit,
    onClear: (() -> Unit)? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    glyph: String? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .weight(1f)
            .height(60.dp)
            .clip(shape)
            .border(1.dp, Calm.border(), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        else if (glyph != null) Text(glyph, color = tint, fontSize = 20.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                maxLines = 1,
            )
        }
        if (onClear != null) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClear), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, contentDescription = "Clear $label", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RowScope.ReminderTile(enabled: Boolean, value: Int?, onChange: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.weight(1f)) {
        Row {
            Tile(
                icon = Icons.Filled.Notifications,
                label = "Remind me",
                value = if (enabled) Reminders.label(value) else "Needs a time",
                onClick = { open = true },
                enabled = enabled,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Reminders.options.forEach { o ->
                DropdownMenuItem(text = { Text(Reminders.label(o)) }, onClick = { onChange(o); open = false })
            }
        }
    }
}

@Composable
private fun RowScope.ActionTile(label: String, icon: ImageVector, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    Column(
        modifier = Modifier.weight(1f).height(76.dp).clip(RoundedCornerShape(16.dp)).background(bg).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun DetailRow(
    glyph: String,
    label: String,
    value: String,
    enabled: Boolean = true,
    valueColor: Color? = null,
    trailingClear: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp).clickable(enabled = enabled, onClick = onClick).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(glyph, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 15.sp, modifier = Modifier.weight(1f),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
        Text(value, fontSize = 14.sp, fontWeight = if (valueColor != null) FontWeight.SemiBold else FontWeight.Normal,
            color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant)
        if (trailingClear != null) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = trailingClear), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, contentDescription = "Clear $label", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(Modifier.padding(start = 50.dp), color = Calm.divider())

@Composable
private fun PrioritySegments(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Priority.labels.forEachIndexed { i, label ->
            val sel = i == selected
            Row(
                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(10.dp))
                    .then(if (sel) Modifier.background(Calm.selected()) else Modifier)
                    .clickable { onSelect(i) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (i > 0) { PriorityRing(i, done = false, size = 12.dp); Spacer(Modifier.width(6.dp)) }
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    color = if (sel && i > 0) priorityColor(i) else if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RepeatButton(value: Recurrence, onChange: (Recurrence) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(false) }
    if (custom) CustomRepeatDialog(value, onDismiss = { custom = false }) { onChange(it); custom = false }
    Box {
        TextButton(onClick = { open = true }) {
            Text("⟳  " + value.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Recurrence.presets.forEach { r ->
                DropdownMenuItem(text = { Text(r.label) }, onClick = { onChange(r); open = false })
            }
            DropdownMenuItem(text = { Text("Custom…") }, onClick = { open = false; custom = true })
        }
    }
}

/** "Every N days, weeks or months", or a choice of weekdays. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomRepeatDialog(initial: Recurrence, onDismiss: () -> Unit, onPick: (Recurrence) -> Unit) {
    var byDays by rememberSaveable { mutableStateOf(initial.days.isNotEmpty()) }
    var every by rememberSaveable { mutableIntStateOf(initial.every) }
    var unit by rememberSaveable { mutableStateOf(initial.unit ?: RepeatUnit.WEEK) }
    var dayBits by rememberSaveable { mutableIntStateOf(initial.days.fold(0) { bits, d -> bits or (1 shl d.ordinal) }) }
    val chosen = DayOfWeek.entries.filter { dayBits and (1 shl it.ordinal) != 0 }
    val result = if (byDays) Recurrence.on(chosen) else Recurrence.every(every, unit)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repeat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Every…", selected = !byDays) { byDays = false }
                    ChoiceChip("On days", selected = byDays) { byDays = true }
                }
                if (byDays) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DayOfWeek.entries.forEach { d ->
                            ChoiceChip(d.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH), selected = d in chosen) {
                                dayBits = dayBits xor (1 shl d.ordinal)
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { every-- }, enabled = every > 1) { Text("−", fontSize = 22.sp) }
                        Text("$every", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { every++ }, enabled = every < Recurrence.MAX_EVERY) { Text("+", fontSize = 22.sp) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RepeatUnit.entries.forEach { u ->
                            ChoiceChip(u.plural.replaceFirstChar { it.uppercase() }, selected = unit == u) { unit = u }
                        }
                    }
                }
                Text(result.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onPick(result) }, enabled = !byDays || chosen.isNotEmpty()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NotesField(value: String, onChange: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Calm.border(), RoundedCornerShape(16.dp)).padding(14.dp)
    ) {
        if (value.isEmpty()) Text("Add notes", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            maxLines = 4,
            textStyle = TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickDialog(today: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(today)
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state = state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickDialog(initialMinutes: Int, use24h: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = initialMinutes / 60, initialMinute = initialMinutes % 60, is24Hour = use24h)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Due time") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Returns a function that asks for the notification permission (Android 13+) once, if missing. */
@Composable
fun rememberNotificationPermission(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var asked by remember { mutableStateOf(false) }
    return {
        if (!asked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
