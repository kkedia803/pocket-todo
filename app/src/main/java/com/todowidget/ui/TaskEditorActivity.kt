package com.todowidget.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.todowidget.data.Priority
import com.todowidget.data.Recurrence
import com.todowidget.data.Task
import com.todowidget.data.TaskLists
import com.todowidget.data.TaskRepository
import com.todowidget.data.TaskStatus
import com.todowidget.ui.theme.PriorityColors
import com.todowidget.ui.theme.TodoTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Small dialog-style screen opened from the widget:
 *  - without EXTRA_TASK_ID: quick add
 *  - with EXTRA_TASK_ID: edit + complete / defer / someday / delete
 */
class TaskEditorActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L).takeIf { it > 0 }
        val defaultSomeday = intent.getBooleanExtra(EXTRA_DEFAULT_SOMEDAY, false)
        setContent {
            TodoTheme {
                EditorScreen(taskId = taskId, defaultSomeday = defaultSomeday, close = ::finish)
            }
        }
    }

    companion object {
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_DEFAULT_SOMEDAY = "default_someday"
    }
}

private enum class When(val label: String) { TODAY("Today"), TOMORROW("Tomorrow"), PICK("Pick date"), SOMEDAY("Someday") }

private enum class Picker { NONE, ADD_DATE, DEFER_DATE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(taskId: Long?, defaultSomeday: Boolean, close: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { TaskRepository.get(context) }
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }

    var task by remember { mutableStateOf<Task?>(null) }
    var loaded by remember { mutableStateOf(taskId == null) }

    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var priority by remember { mutableIntStateOf(Priority.NONE) }
    var recurrence by remember { mutableStateOf(Recurrence.NONE) }
    var whenChoice by remember { mutableStateOf(if (defaultSomeday) When.SOMEDAY else When.TODAY) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    var picker by remember { mutableStateOf(Picker.NONE) }
    var confirmDelete by remember { mutableStateOf(false) }
    var addedCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(taskId) {
        if (taskId != null) {
            val t = repo.get(taskId)
            if (t == null) { close(); return@LaunchedEffect }
            task = t
            title = t.title
            notes = t.notes
            priority = t.priority
            recurrence = t.recurrence
            loaded = true
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(loaded) { if (loaded && taskId == null) focus.requestFocus() }

    fun act(block: suspend () -> Unit) {
        scope.launch { block(); close() }
    }

    fun saveNew(keepOpen: Boolean) {
        if (title.isBlank()) return
        val date = when (whenChoice) {
            When.TODAY -> today
            When.TOMORROW -> today.plusDays(1)
            When.PICK -> pickedDate ?: today
            When.SOMEDAY -> null
        }
        val t = title; val n = notes; val p = priority; val r = recurrence
        scope.launch {
            repo.add(t, date, p, if (date == null) Recurrence.NONE else r, n)
            if (keepOpen) {
                title = ""; notes = ""; addedCount++
                focus.requestFocus()
            } else close()
        }
    }

    // Scrim: tap outside the card to dismiss.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (!loaded) return@Box
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(12.dp),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = if (task == null) "New task" else "Edit task",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                task?.let { t ->
                    val status = when (t.status) {
                        TaskStatus.DONE -> "Completed"
                        TaskStatus.INACTIVE -> "Someday (inactive)"
                        TaskStatus.ACTIVE -> t.localDate?.let { TaskLists.dateLabel(it, today) } ?: "Today"
                    }
                    val meta = TaskLists.meta(t, today)
                    Text(
                        text = if (meta.isEmpty()) status else "$status · $meta",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (addedCount > 0) {
                    Text("Added $addedCount ✓", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("What needs doing?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (task == null) saveNew(keepOpen = false)
                        else act { repo.updateDetails(task!!.id, title, notes, priority, recurrence) }
                    }),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    placeholder = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )

                if (task == null) {
                    Label("When")
                    ChipRow {
                        When.entries.forEach { w ->
                            val text = if (w == When.PICK && pickedDate != null && whenChoice == When.PICK)
                                TaskLists.dateLabel(pickedDate!!, today) else w.label
                            FilterChip(
                                selected = whenChoice == w,
                                onClick = { if (w == When.PICK) picker = Picker.ADD_DATE else whenChoice = w },
                                label = { Text(text) },
                            )
                        }
                    }
                }

                Label("Priority")
                ChipRow {
                    Priority.labels.forEachIndexed { index, label ->
                        FilterChip(
                            selected = priority == index,
                            onClick = { priority = index },
                            label = { Text(label) },
                            leadingIcon = if (index == Priority.NONE) null else {
                                { Box(Modifier.size(10.dp).background(PriorityColors[index], CircleShape)) }
                            },
                        )
                    }
                }

                if (whenChoice != When.SOMEDAY || task != null) {
                    Label("Repeat")
                    ChipRow {
                        Recurrence.entries.forEach { r ->
                            FilterChip(selected = recurrence == r, onClick = { recurrence = r }, label = { Text(r.label) })
                        }
                    }
                }

                // ---- quick actions for an existing task
                task?.let { t ->
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    Label("Actions")
                    ChipRow {
                        OutlinedButton(onClick = { act { repo.toggleDone(t.id) } }) {
                            Text(if (t.isDone) "↺ Reopen" else "✓ Complete")
                        }
                        if (!t.isDone) {
                            OutlinedButton(onClick = { act { repo.deferTo(t.id, today.plusDays(1)) } }) { Text("⏭ Tomorrow") }
                            OutlinedButton(onClick = { act { repo.deferTo(t.id, today.plusWeeks(1)) } }) { Text("+1 week") }
                            OutlinedButton(onClick = { picker = Picker.DEFER_DATE }) { Text("📅 Defer to…") }
                        }
                        if (t.status == TaskStatus.INACTIVE) {
                            OutlinedButton(onClick = { act { repo.activate(t.id) } }) { Text("▶ Activate") }
                        } else if (!t.isDone) {
                            OutlinedButton(onClick = { act { repo.makeInactive(t.id) } }) { Text("💤 Someday") }
                        }
                        OutlinedButton(onClick = {
                            if (confirmDelete) act { repo.delete(t.id) } else confirmDelete = true
                        }) {
                            Text(if (confirmDelete) "Tap again to delete" else "🗑 Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = close) { Text("Cancel") }
                    if (task == null) {
                        TextButton(onClick = { saveNew(keepOpen = true) }, enabled = title.isNotBlank()) { Text("Add another") }
                        Spacer(Modifier.width(4.dp))
                        Button(onClick = { saveNew(keepOpen = false) }, enabled = title.isNotBlank()) { Text("Add") }
                    } else {
                        Spacer(Modifier.width(4.dp))
                        Button(
                            onClick = { act { repo.updateDetails(task!!.id, title, notes, priority, recurrence) } },
                            enabled = title.isNotBlank(),
                        ) { Text("Save") }
                    }
                }
            }
        }
    }

    if (picker != Picker.NONE) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(today)
            },
        )
        DatePickerDialog(
            onDismissRequest = { picker = Picker.NONE },
            confirmButton = {
                TextButton(onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        if (picker == Picker.DEFER_DATE) {
                            task?.let { t -> act { repo.deferTo(t.id, date) } }
                        } else {
                            pickedDate = date
                            whenChoice = When.PICK
                        }
                    }
                    picker = Picker.NONE
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picker = Picker.NONE }) { Text("Cancel") } },
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun Label(text: String) {
    Spacer(Modifier.height(12.dp))
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
