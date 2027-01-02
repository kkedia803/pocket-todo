package io.github.kkedia803.pockettodo.ui

import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import io.github.kkedia803.pockettodo.R
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.toggleable
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.TaskLists
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.ideas.IdeaActions
import io.github.kkedia803.pockettodo.ideas.IdeasContent
import io.github.kkedia803.pockettodo.ui.theme.AppIcons
import io.github.kkedia803.pockettodo.ui.theme.Look
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Everything the home screen can do, so the UI stays free of database code (and previewable). */
class HomeActions(
    val toggle: (Long) -> Unit = {},
    val tomorrow: (Long) -> Unit = {},
    val open: (Long) -> Unit = {},
    val add: () -> Unit = {},
    val clearCompleted: () -> Unit = {},
    val openNotificationSettings: () -> Unit = {},
    val allowExactAlarms: () -> Unit = {},
    val dismissLateHint: () -> Unit = {},
)

private const val TODAY_TAB = 0
private const val UPCOMING_TAB = 1
private const val SOMEDAY_TAB = 2
private const val IDEAS_TAB = 3
private const val CALENDAR_TAB = 4
private const val SETTINGS_TAB = 5
private const val SEARCH_TAB = 6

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
    simple: Boolean = false,
    remindersMayBeLate: Boolean = false,
    calendar: @Composable () -> Unit = {},
    settings: @Composable (onBack: () -> Unit) -> Unit = {},
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    // A day picked in the week strip, other than today.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val now = clock.millis()
    val today = Instant.ofEpochMilli(now).atZone(clock.zone).toLocalDate()
    val use24h = remember { DateFormat.is24HourFormat(context) }
    val day = picked?.takeIf { it != today.toEpochDay() && tab < IDEAS_TAB }?.let(LocalDate::ofEpochDay)

    val open = remember(all, today) { TaskLists.openToday(all, today) }
    val doneToday = remember(all, today) { TaskLists.doneToday(all, today) }
    val upcoming = remember(all, today) { TaskLists.upcoming(all, today) }
    val someday = remember(all) { TaskLists.someday(all) }

    // The list is made of tasks and section labels.
    val rows: List<Any> = remember(all, tab, day, today) {
        when {
            day != null && day < today -> TaskLists.doneToday(all, day)
            day != null -> upcoming.filter { it.date == day.toEpochDay() }
            tab == TODAY_TAB -> open
            tab == UPCOMING_TAB -> buildList {
                var last: Long? = null
                upcoming.forEach { t -> if (t.date != last) add(TaskLists.sectionLabel(t.localDate!!, today)); add(t); last = t.date }
            }
            tab == SOMEDAY_TAB -> someday
            else -> emptyList()
        }
    }

    val headline = when {
        day != null && day < today -> day.format(weekdayName) + ",\n" + if (rows.isEmpty()) "nothing done." else "${rows.size} done."
        day != null -> day.format(weekdayName) + ",\n" + if (rows.isEmpty()) "nothing yet." else "${rows.size} planned."
        tab == UPCOMING_TAB -> "Coming up,\n${upcoming.size} planned."
        tab == SOMEDAY_TAB -> "Someday,\n${someday.size} parked."
        else -> today.format(weekdayName) + ",\n" + when {
            open.isNotEmpty() -> "let's clear ${open.size}."
            doneToday.isNotEmpty() -> "all done."
            else -> "nothing yet."
        }
    }

    BackHandler(enabled = tab != TODAY_TAB || picked != null) { tab = TODAY_TAB; picked = null }
    // Keeps each destination's saveable state (an unsent idea, the picked period) while another is showing.
    val saved = rememberSaveableStateHolder()
    val select: (Int) -> Unit = { tab = it; picked = null }

    Scaffold(
        containerColor = Look.page(),
        bottomBar = {
            if (tab != SETTINGS_TAB && tab != SEARCH_TAB) BottomBar(tab, onTab = select, onAdd = actions.add, onRecord = ideaActions.record)
        },
    ) { padding ->
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        Box(Modifier.fillMaxSize().padding(bottom).consumeWindowInsets(bottom)) {
            when (tab) {
                CALENDAR_TAB -> saved.SaveableStateProvider("calendar") { calendar() }
                SETTINGS_TAB -> saved.SaveableStateProvider("settings") { settings { select(TODAY_TAB) } }
                // Not kept by the state holder: each visit starts with an empty search.
                SEARCH_TAB -> SearchScreen(
                    all, ideas, actions, onBack = { select(TODAY_TAB) }, ideaActions = ideaActions, ideaMedia = ideaMedia,
                    taskMediaCounts = taskMediaCounts, clock = clock, simple = simple,
                )
                IDEAS_TAB -> saved.SaveableStateProvider("ideas") {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                        item { IdeasContent(ideas, ideaActions, ideaMedia, today, clock.zone) }
                    }
                }
                else -> saved.SaveableStateProvider("tasks") {
                    val list = rememberLazyListState()
                    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
                    val selectedTab = if (day == null) tab else -1
                    val count = if (open.isEmpty()) "Today" else "Today · ${open.size}"
                    val strip: @Composable () -> Unit = {
                        WeekStrip(all, today, day ?: today) { d -> picked = d.toEpochDay().takeIf { d != today }; if (tab != TODAY_TAB) tab = TODAY_TAB }
                    }
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
                        item(key = "header") {
                            HeaderCard {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Brand()
                                    Spacer(Modifier.weight(1f))
                                    HeaderButton(Icons.Filled.Search, "Search") { select(SEARCH_TAB) }
                                    Spacer(Modifier.width(8.dp))
                                    HeaderButton(AppIcons.Tune, "Settings") { select(SETTINGS_TAB) }
                                }
                                Headline(headline, Modifier.padding(top = 8.dp, start = 4.dp, bottom = 14.dp))
                                strip()
                                Row(Modifier.padding(top = 16.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(count, "Upcoming", "Someday").forEachIndexed { i, label ->
                                        Box(
                                            Modifier.heightIn(min = 46.dp).clip(CircleShape)
                                                .background(if (selectedTab == i) Look.Coral else Look.Deep)
                                                .selectable(selected = selectedTab == i, role = Role.Tab, onClick = { select(i) })
                                                .padding(horizontal = 18.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                                color = if (selectedTab == i) Look.OnCoral else Look.Mist)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        if (notificationsOff) {
                            item(key = "notif") {
                                Row(
                                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                        .background(Look.warning()).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Notifications are off, so reminders can't reach you.", Modifier.weight(1f), fontSize = 13.sp, color = Look.onWarning())
                                    TextButton(onClick = actions.openNotificationSettings) { Text("Turn on", fontWeight = FontWeight.Bold, color = Look.onWarning()) }
                                }
                            }
                        }
                        if (remindersMayBeLate && !notificationsOff) {
                            item(key = "late") {
                                Row(
                                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                        .background(Look.warning()).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Reminders may arrive late.", Modifier.weight(1f), fontSize = 13.sp, color = Look.onWarning())
                                    TextButton(onClick = actions.allowExactAlarms) { Text("Allow on time", fontWeight = FontWeight.Bold, color = Look.onWarning()) }
                                    IconButton(onClick = actions.dismissLateHint) { Icon(Icons.Filled.Close, "Dismiss", Modifier.size(18.dp), tint = Look.onWarning()) }
                                }
                            }
                        }
                        if (rows.isEmpty()) {
                            item(key = "empty") { EmptyState(tab, day, today, allDone = doneToday.isNotEmpty()) }
                        }
                        itemsIndexed(rows, key = { _, r -> if (r is Task) r.id else "s$r" }) { i, r ->
                            if (r is Task) {
                                // In the plain list, neighbouring rows join into one card.
                                val first = rows.getOrNull(i - 1) !is Task
                                val last = rows.getOrNull(i + 1) !is Task
                                SwipeTaskRow(
                                    task = r, today = today, now = now, use24h = use24h, attachments = taskMediaCounts[r.id] ?: 0,
                                    simple = simple, first = first, last = last,
                                    onToggle = { actions.toggle(r.id) },
                                    onTomorrow = { actions.tomorrow(r.id) },
                                    onOpen = { actions.open(r.id) },
                                )
                            } else {
                                Text(r.toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
                                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 6.dp))
                            }
                        }
                        if (day == null && tab == TODAY_TAB && doneToday.isNotEmpty()) {
                            item(key = "completed") { DoneHeader(doneToday.size, showDone) { showDone = !showDone } }
                            if (showDone) {
                                itemsIndexed(doneToday, key = { _, t -> t.id }) { i, t ->
                                    SwipeTaskRow(
                                        task = t, today = today, now = now, use24h = use24h, attachments = taskMediaCounts[t.id] ?: 0,
                                        simple = simple, first = i == 0, last = i == doneToday.lastIndex,
                                        onToggle = { actions.toggle(t.id) }, onTomorrow = {}, onOpen = { actions.open(t.id) },
                                    )
                                }
                            }
                        }
                    }
                    // Once the big header has scrolled away, a small one keeps the date bar in reach.
                    if (scrolled) {
                        HeaderCard {
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    day?.format(shortDay) ?: listOf(count, "Upcoming", "Someday")[tab],
                                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White,
                                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                                )
                                HeaderButton(Icons.Filled.Search, "Search") { select(SEARCH_TAB) }
                                Spacer(Modifier.width(8.dp))
                                HeaderButton(AppIcons.Tune, "Settings") { select(SETTINGS_TAB) }
                            }
                            strip()
                        }
                    }
                }
            }
        }
    }
}

private val weekdayName = DateTimeFormatter.ofPattern("EEEE")
private val shortDay = DateTimeFormatter.ofPattern("EEE, d MMM")

@Composable
private fun Brand() {
    Row(
        Modifier.rotate(-4f).clip(CircleShape).background(Color.White).padding(start = 8.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.logo_mark_light), contentDescription = null, Modifier.size(26.dp))
        Spacer(Modifier.width(8.dp))
        Text("Pocket Todo", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Look.Ink)
    }
}

/** Monday to Sunday of this week. A dot marks a day with tasks. */
@Composable
private fun WeekStrip(all: List<Task>, today: LocalDate, shown: LocalDate, onPick: (LocalDate) -> Unit) {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val busy = remember(all) {
        all.mapNotNullTo(HashSet()) { t -> if (t.status == TaskStatus.DONE) t.completedOn else t.date }
    }
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(7) { i ->
            val d = monday.plusDays(i.toLong())
            val on = d == shown
            val spoken = d.format(shortDay) + if (d == today) ", today" else ""
            Column(
                Modifier.width(44.dp).height(68.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent)
                    .selectable(selected = on, onClick = { onPick(d) })
                    .semantics { contentDescription = spoken },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val color = if (on) Look.Ink else Look.Mist
                Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = color, modifier = Modifier.clearAndSetSemantics {})
                Text("${d.dayOfMonth}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.clearAndSetSemantics {})
                Box(
                    Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape)
                        .background(if (d.toEpochDay() !in busy) Color.Transparent else if (d == today) Look.Coral else Look.Sea)
                )
            }
        }
    }
}

@Composable
private fun BottomBar(tab: Int, onTab: (Int) -> Unit, onAdd: () -> Unit, onRecord: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Look.page()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
            .clip(CircleShape).background(Look.header()).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(Icons.Filled.Home, "Today", tab < IDEAS_TAB) { onTab(TODAY_TAB) }
        BarButton(Icons.Filled.DateRange, "Calendar", tab == CALENDAR_TAB) { onTab(CALENDAR_TAB) }
        Box(Modifier.size(56.dp).clip(CircleShape).background(Look.Coral).clickable(onClick = onAdd), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, "New task", Modifier.size(28.dp), tint = Look.OnCoral)
        }
        BarButton(AppIcons.Lightbulb, "Ideas", tab == IDEAS_TAB) { onTab(IDEAS_TAB) }
        BarButton(AppIcons.Mic, "Record an idea", false, onRecord)
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(if (selected) Color.White else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(24.dp), tint = if (selected) Look.Ink else Color.White) }
}

@Composable
private fun DoneHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 24.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Done · $count", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f))
        Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null,
            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyState(tab: Int, day: LocalDate?, today: LocalDate, allDone: Boolean) {
    val (title, hint) = when {
        day != null && day < today -> "Nothing finished" to "No tasks were ticked off that day"
        day != null -> "Nothing planned" to "Tasks for that day show up here"
        tab == TODAY_TAB -> if (allDone) "All done for today" to "Nice work. Enjoy the rest of the day." else "All clear" to "Tap + to add one"
        tab == UPCOMING_TAB -> "Nothing planned" to "Tasks you move to later show up here"
        else -> "No someday tasks" to "Park tasks here to get them off today"
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(hint, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeTaskRow(
    task: Task, today: LocalDate, now: Long, use24h: Boolean, attachments: Int, simple: Boolean, first: Boolean, last: Boolean,
    onToggle: () -> Unit, onTomorrow: () -> Unit, onOpen: () -> Unit, label: String? = null,
) {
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
    val shape: Shape = if (!simple) RoundedCornerShape(22.dp) else RoundedCornerShape(
        topStart = if (first) 24.dp else 0.dp, topEnd = if (first) 24.dp else 0.dp,
        bottomStart = if (last) 24.dp else 0.dp, bottomEnd = if (last) 24.dp else 0.dp,
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromEndToStart = canDefer,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = if (simple) 0.dp else 8.dp).clip(shape),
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
        Column {
            TaskRow(task, today, now, use24h, onToggle, onOpen, attachments, onTomorrow = onTomorrow.takeIf { canDefer }, simple = simple, label = label)
            if (simple && !last) Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        }
    }
}

/** The row's fill and the colour drawn on it: orange is high priority, yellow is carried over, mint the rest. */
@Composable
internal fun rowColors(task: Task): Pair<Color, Color> = when {
    task.isDone -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    task.priority == Priority.HIGH -> Look.Coral to Look.OnCoral
    task.rolloverCount > 0 -> Look.Sun to Look.OnSun
    else -> Look.Mint to Look.OnMint
}

/**
 * One task: its circle, title, one line of detail and a button to move it to tomorrow.
 * [simple] is the plain list, where only the circle and the detail carry colour.
 * [label] is an extra word for the detail line, where the list around the row doesn't say it.
 */
@Composable
internal fun TaskRow(
    task: Task, today: LocalDate, now: Long, use24h: Boolean, onToggle: () -> Unit, onOpen: () -> Unit,
    attachments: Int = 0, onTomorrow: (() -> Unit)? = null, simple: Boolean = true, label: String? = null,
) {
    val due = if (task.isDone) null else TaskLists.dueLine(task, now, use24h)
    val meta = TaskLists.meta(task, today, skipTime = due != null, use24h = use24h)
    // The priority is written out too, so it never rests on colour alone.
    val priority = if (!task.isDone && task.priority >= Priority.MEDIUM) Priority.labels[task.priority] else null
    val detail = listOfNotNull(due?.first, label, meta.ifEmpty { null }, priority).joinToString(" · ")

    val (fill, onFill) = if (simple) Look.card() to MaterialTheme.colorScheme.onSurface else rowColors(task)
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val accent = when {
        !simple -> onFill
        task.isDone -> MaterialTheme.colorScheme.onSurfaceVariant
        task.priority == Priority.HIGH -> if (dark) Look.Coral else Color(0xFFC2410C)
        task.rolloverCount > 0 || task.priority == Priority.MEDIUM -> if (dark) Look.Sun else Color(0xFF8A5A00)
        else -> MaterialTheme.colorScheme.primary
    }
    val detailColor = when {
        !simple -> onFill.copy(alpha = 0.85f)
        due?.second == true -> MaterialTheme.colorScheme.error
        !task.isDone && (task.priority >= Priority.MEDIUM || task.rolloverCount > 0) -> accent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        Modifier.fillMaxWidth().background(fill).clickable(onClick = onOpen).heightIn(min = 66.dp).padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).taskCheckbox(task.title, task.priority, task.isDone, onToggle), contentAlignment = Alignment.Center) {
            if (task.isDone) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
            } else {
                Box(Modifier.size(28.dp).border(if (task.priority == Priority.HIGH) 3.dp else 2.dp, accent, CircleShape))
            }
        }
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(
                task.title, fontSize = 17.sp, fontWeight = if (simple) FontWeight.SemiBold else FontWeight.Bold,
                textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
                color = onFill, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty() || attachments > 0) {
                Row(Modifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (detail.isNotEmpty()) {
                        Text(detail, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = detailColor, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    }
                    if (attachments > 0) {
                        if (detail.isNotEmpty()) Spacer(Modifier.width(8.dp))
                        Icon(AppIcons.Attach, "$attachments attachments", Modifier.size(14.dp), tint = detailColor)
                        Text("$attachments", fontSize = 13.sp, color = detailColor)
                    }
                }
            }
        }
        if (onTomorrow != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onTomorrow), contentAlignment = Alignment.Center) {
                Text("»", fontSize = 24.sp, color = if (simple) MaterialTheme.colorScheme.onSurfaceVariant else onFill,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = "Move to tomorrow" })
            }
        }
    }
}

/** The circle is only drawn, so say what it is and what tapping it does. */
internal fun Modifier.taskCheckbox(title: String, priority: Int, done: Boolean, onToggle: () -> Unit): Modifier =
    toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() }).semantics {
        contentDescription = if (priority == Priority.NONE) title else "$title, ${Priority.labels[priority].lowercase()} priority"
        stateDescription = if (done) "Done" else "Not done"
    }
