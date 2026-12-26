package io.github.kkedia803.pockettodo.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kkedia803.pockettodo.data.History
import io.github.kkedia803.pockettodo.data.HistoryPeriod
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.ui.theme.Calm
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** What the History screen can do; kept apart from the database so the UI is previewable. */
class HistoryActions(
    /** Null when this is a destination of its own, with nothing to go back to. */
    val back: (() -> Unit)? = null,
    val reopen: (Long) -> Unit = {},
    val open: (Long) -> Unit = {},
    val clearAll: () -> Unit = {},
)

private val cellDp = 14.dp
private val gapDp = 3.dp
private val headerFmt = DateTimeFormatter.ofPattern("EEE, d MMM")
private val headerFmtYear = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

/**
 * History: what you finished, as a GitHub-style calendar (tap a day to filter) and as a list.
 * Tasks are only listed here, never on the widget.
 */
@Composable
fun HistoryContent(tasks: List<Task>, actions: HistoryActions, today: LocalDate = LocalDate.now()) {
    val context = LocalContext.current
    val use24h = remember { DateFormat.is24HourFormat(context) }
    val counts = remember(tasks) { History.countsByDay(tasks) }
    val periods = remember(counts, today) { History.periods(counts, today) }
    var periodIndex by rememberSaveable { mutableIntStateOf(0) }
    val period = periods[periodIndex.coerceIn(0, periods.lastIndex)]
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val summary = remember(counts, period) { History.summary(counts, period, today) }
    val days = remember(tasks) { History.byDay(tasks) }
    val shown = remember(days, selected, period) {
        if (selected != null) days.filter { it.first.toEpochDay() == selected }
        else days.filter { period.contains(it.first) }
    }
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        item(key = "top") {
            Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                actions.back?.let { back -> IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
                Text("Calendar", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp,
                    modifier = Modifier.weight(1f).padding(start = if (actions.back == null) 16.dp else 0.dp))
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Delete all history", color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; confirmClear = true }, enabled = tasks.any { it.isDone })
                    }
                }
            }
        }
        item(key = "periods") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                periods.forEachIndexed { i, p ->
                    val sel = i == periodIndex
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier.height(36.dp).clip(shape)
                            .then(if (sel) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier.border(1.dp, Calm.border(), shape))
                            .clickable { periodIndex = i; selected = null }.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(p.label, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        item(key = "stats") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("${summary.completed}", "completed", Modifier.weight(1f))
                Stat("${summary.currentStreak}", if (summary.currentStreak == 1) "day streak" else "day streak", Modifier.weight(1f))
                Stat("${summary.bestStreak}", "best streak", Modifier.weight(1f))
                Stat(if (summary.busiestCount > 0) "${summary.busiestCount}" else "–",
                    summary.busiestDay?.format(DateTimeFormatter.ofPattern("d MMM"))?.let { "best day · $it" } ?: "best day", Modifier.weight(1f))
            }
        }
        item(key = "heatmap") {
            Heatmap(counts, period, selected) { day -> selected = if (selected == day) null else day }
        }
        item(key = "filter") {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val label = selected?.let { d ->
                    val n = counts[d] ?: 0
                    LocalDate.ofEpochDay(d).format(headerFmtYear) + " · " + (if (n == 1) "1 task" else "$n tasks")
                } ?: "${period.label} · ${summary.completed} completed on ${summary.activeDays} days"
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (selected != null) TextButton(onClick = { selected = null }) { Text("Show all") }
            }
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                Text(
                    if (tasks.none { it.isDone }) "Nothing completed yet. Finished tasks show up here, and on the calendar above."
                    else "Nothing completed in this period.",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp),
                )
            }
        }
        shown.forEach { (day, list) ->
            item(key = "d${day.toEpochDay()}") {
                Text(
                    (if (day.year == today.year) day.format(headerFmt) else day.format(headerFmtYear)).uppercase() + " · ${list.size}",
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp),
                )
            }
            items(list, key = { it.id }) { t ->
                Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(1.dp).background(Calm.divider()))
                TaskRow(t, today, System.currentTimeMillis(), use24h, onToggle = { actions.reopen(t.id) }, onOpen = { actions.open(t.id) })
            }
        }
        item(key = "end") { Spacer(Modifier.height(32.dp)) }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all history?") },
            text = { Text("Every completed task and its attachments is deleted. Open tasks aren't affected. This can't be undone, unless you have a backup.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; actions.clearAll() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 10.dp, vertical = 10.dp)) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, lineHeight = 13.sp)
    }
}

/**
 * GitHub-style calendar: one column per week (Monday on top), shaded by how many tasks were
 * completed that day. Drawn on one Canvas for smooth scrolling; tap a day to filter the list.
 */
@Composable
private fun Heatmap(counts: Map<Long, Int>, period: HistoryPeriod, selected: Long?, onTap: (Long) -> Unit) {
    val weeks = remember(period) { History.weeks(period) }
    val cut = remember(counts, period) {
        History.thresholds(counts.filter { period.contains(LocalDate.ofEpochDay(it.key)) }.values.filter { it > 0 })
    }
    val density = LocalDensity.current
    val cell = with(density) { cellDp.toPx() }
    val gap = with(density) { gapDp.toPx() }
    val step = cell + gap
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val accent = MaterialTheme.colorScheme.primary
    val ring = MaterialTheme.colorScheme.onSurface
    val shades = listOf(empty, accent.copy(alpha = 0.30f), accent.copy(alpha = 0.52f), accent.copy(alpha = 0.76f), accent)
    // Start at the newest weeks (the value is clamped to the end on first layout), and again when the period changes.
    val scroll = rememberScrollState(Int.MAX_VALUE)
    LaunchedEffect(period) { scroll.scrollTo(Int.MAX_VALUE) }
    val monthFmt = remember { DateTimeFormatter.ofPattern("MMM") }
    val widthDp = (cellDp + gapDp) * weeks.size

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp)) {
        Row {
            // Weekday labels stay put while the weeks scroll.
            Column(Modifier.padding(top = 18.dp, end = 6.dp)) {
                listOf("Mon", "", "Wed", "", "Fri", "", "").forEach { l ->
                    Box(Modifier.height(cellDp + gapDp), contentAlignment = Alignment.CenterStart) {
                        Text(l, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Column(Modifier.horizontalScroll(scroll).padding(end = 16.dp)) {
                // Month labels above the first week of each month.
                Box(Modifier.width(widthDp + 24.dp).height(18.dp)) { // room for the last month name
                    var lastMonth = -1
                    weeks.forEachIndexed { i, w ->
                        val first = w.firstOrNull { it != null } ?: return@forEachIndexed
                        if (first.monthValue != lastMonth && (first.dayOfMonth <= 7 || i == 0)) {
                            lastMonth = first.monthValue
                            Text(first.format(monthFmt), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = (cellDp + gapDp) * i))
                        }
                    }
                }
                Canvas(
                    Modifier.width(widthDp).height((cellDp + gapDp) * 7)
                        .pointerInput(weeks) {
                            detectTapGestures { pos ->
                                val col = (pos.x / step).toInt()
                                val row = (pos.y / step).toInt()
                                weeks.getOrNull(col)?.getOrNull(row)?.let { onTap(it.toEpochDay()) }
                            }
                        }
                ) {
                    weeks.forEachIndexed { c, week ->
                        week.forEachIndexed { r, day ->
                            if (day == null) return@forEachIndexed
                            val n = counts[day.toEpochDay()] ?: 0
                            val topLeft = Offset(c * step, r * step)
                            drawRoundRect(shades[History.level(n, cut)], topLeft, Size(cell, cell), CornerRadius(3.dp.toPx()))
                            if (day.toEpochDay() == selected) {
                                drawRoundRect(ring, topLeft - Offset(1.5f, 1.5f), Size(cell + 3f, cell + 3f), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
                            }
                        }
                    }
                }
            }
        }
        // Legend
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 16.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text("Less", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            shades.forEach { c ->
                Box(Modifier.padding(horizontal = 1.5.dp).size(cellDp).clip(RoundedCornerShape(3.dp)).background(c))
            }
            Spacer(Modifier.width(6.dp))
            Text("More", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

