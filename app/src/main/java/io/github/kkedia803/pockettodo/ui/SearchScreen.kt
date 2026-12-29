package io.github.kkedia803.pockettodo.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.Search
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskLists
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.ideas.IdeaActions
import io.github.kkedia803.pockettodo.ideas.IdeaCard
import io.github.kkedia803.pockettodo.ideas.IdeaEditor
import io.github.kkedia803.pockettodo.ideas.rememberIdeaPlayer
import io.github.kkedia803.pockettodo.ui.theme.Look
import java.time.Clock
import java.time.Instant

/** Finds tasks (open and done) and ideas as you type. */
@Composable
internal fun SearchScreen(
    tasks: List<Task>,
    ideas: List<Idea>,
    actions: HomeActions,
    onBack: () -> Unit,
    ideaActions: IdeaActions = IdeaActions(),
    ideaMedia: Map<Long, List<Attachment>> = emptyMap(),
    taskMediaCounts: Map<Long, Int> = emptyMap(),
    clock: Clock = Clock.systemDefaultZone(),
    simple: Boolean = false,
    initialQuery: String = "",
) {
    val context = LocalContext.current
    val use24h = remember { DateFormat.is24HourFormat(context) }
    val now = clock.millis()
    val today = Instant.ofEpochMilli(now).atZone(clock.zone).toLocalDate()
    // Saveable, cursor included: the search survives rotation and a theme change.
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialQuery, TextRange(initialQuery.length)))
    }
    val results = remember(query.text, tasks, ideas, today) { Search.find(query.text, tasks, ideas, today) }
    val list = rememberLazyListState()
    val player = rememberIdeaPlayer()
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }

    Column(Modifier.fillMaxSize().imePadding()) {
        HeaderCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeaderButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                Spacer(Modifier.width(10.dp))
                SearchField(query, Modifier.weight(1f)) {
                    if (it.text != query.text) list.requestScrollToItem(0)
                    query = it
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
            fun tasks(heading: String, rows: List<Task>) {
                if (rows.isEmpty()) return
                item(key = heading) { GroupLabel(heading); Spacer(Modifier.height(6.dp)) }
                itemsIndexed(rows, key = { _, t -> t.id }) { i, t ->
                    SwipeTaskRow(
                        task = t, today = today, now = now, use24h = use24h, attachments = taskMediaCounts[t.id] ?: 0,
                        simple = simple, first = i == 0, last = i == rows.lastIndex,
                        onToggle = { actions.toggle(t.id) },
                        onTomorrow = { actions.tomorrow(t.id) },
                        onOpen = { actions.open(t.id) },
                        // Results mix lists, and a parked task would otherwise look like one for today.
                        label = "Someday".takeIf { t.status == TaskStatus.INACTIVE },
                    )
                }
            }
            tasks("Open", results.open)
            tasks("Done", results.done)
            if (results.ideas.isNotEmpty()) {
                item(key = "Ideas") {
                    GroupLabel("Ideas")
                    IdeaCard(
                        results.ideas, player, ideaActions, ideaMedia, onEdit = { editingId = it.id },
                        day = { TaskLists.dateLabel(Instant.ofEpochMilli(it.createdAt).atZone(clock.zone).toLocalDate(), today) },
                    )
                }
            }
            if (Search.words(query.text).isEmpty()) {
                item(key = "hint") { Message("Search tasks and ideas", "Looks in task titles, notes and your ideas") }
            } else if (results.isEmpty) {
                item(key = "none") { Message("Nothing found", "Try another word") }
            }
        }
    }
    // Looked up among all ideas, so an edit that stops it matching doesn't pull the dialog away.
    ideas.firstOrNull { it.id == editingId }?.let { idea ->
        IdeaEditor(idea, player, ideaActions, ideaMedia[idea.id].orEmpty()) { editingId = null }
    }
}

@Composable
private fun SearchField(value: TextFieldValue, modifier: Modifier, onChange: (TextFieldValue) -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    Row(
        modifier.heightIn(min = 48.dp).clip(CircleShape).background(Look.card()).padding(start = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = LocalTextStyle.current.copy(fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.weight(1f).focusRequester(focus),
            // The placeholder is part of the field, so a screen reader names an empty one by it.
            decorationBox = { field ->
                Box(Modifier.padding(vertical = 12.dp)) {
                    if (value.text.isEmpty()) {
                        Text("Search", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    field()
                }
            },
        )
        if (value.text.isNotEmpty()) {
            IconButton(onClick = { onChange(TextFieldValue()); focus.requestFocus(); keyboard?.show() }) {
                Icon(Icons.Filled.Close, "Clear search", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Spacer(Modifier.width(18.dp))
        }
    }
}

@Composable
private fun Message(title: String, hint: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(hint, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
