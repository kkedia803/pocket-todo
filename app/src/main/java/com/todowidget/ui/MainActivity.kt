package com.todowidget.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.todowidget.data.Priority
import com.todowidget.data.Task
import com.todowidget.data.TaskLists
import com.todowidget.data.TaskRepository
import com.todowidget.scheduling.DayChangeScheduler
import com.todowidget.ui.theme.PriorityColors
import com.todowidget.ui.theme.TodoTheme
import com.todowidget.widget.TodoWidgetReceiver
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DayChangeScheduler.schedule(this)
        setContent { TodoTheme { MainScreen() } }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { TaskRepository.get(this@MainActivity).rolloverAndRefresh() }
    }
}

private val tabs = listOf("Today", "Upcoming", "Someday", "Done")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen() {
    val context = LocalContext.current
    val repo = remember { TaskRepository.get(context) }
    val scope = rememberCoroutineScope()
    val all by remember { repo.observeAll() }.collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val today = LocalDate.now()

    val list = when (tab) {
        0 -> TaskLists.today(all, today)
        1 -> TaskLists.upcoming(all, today)
        2 -> TaskLists.someday(all)
        else -> TaskLists.done(all)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Todo")
                        val (done, total) = TaskLists.progress(all, today)
                        Text(
                            "${TaskLists.headerDate(today)} · $done/$total done today",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { requestPinWidget(context) }) {
                        Icon(Icons.Filled.Home, contentDescription = "Add widget to home screen")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { context.startActivity(Intent(context, TaskEditorActivity::class.java)) }) {
                Icon(Icons.Filled.Add, contentDescription = "Add task")
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                }
            }
            if (tab == 3 && list.isNotEmpty()) {
                TextButton(onClick = { scope.launch { repo.clearCompleted() } }, modifier = Modifier.align(Alignment.End)) {
                    Text("Clear completed")
                }
            }
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (tab == 0) "All clear 🎉\nTip: long-press your home screen → Widgets → Todo"
                        else "Nothing here",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(32.dp),
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                    items(list, key = { it.id }) { task ->
                        TaskItem(
                            task = task,
                            today = today,
                            onToggle = { scope.launch { repo.toggleDone(task.id) } },
                            onOpen = {
                                context.startActivity(
                                    Intent(context, TaskEditorActivity::class.java)
                                        .putExtra(TaskEditorActivity.EXTRA_TASK_ID, task.id)
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskItem(task: Task, today: LocalDate, onToggle: () -> Unit, onOpen: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(32.dp)
                .background(PriorityColors[task.priority.coerceIn(0, 3)], RoundedCornerShape(2.dp))
        )
        Checkbox(checked = task.isDone, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(
                task.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (task.priority == Priority.HIGH && !task.isDone) FontWeight.SemiBold else FontWeight.Normal,
                textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
                color = if (task.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            val meta = TaskLists.meta(task, today)
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (task.rolloverCount > 0 && !task.isDone) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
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
