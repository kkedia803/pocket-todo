package io.github.kkedia803.pockettodo.ui

import android.app.Activity
import io.github.kkedia803.pockettodo.ui.theme.AppIcons
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.work.WorkInfo
import io.github.kkedia803.pockettodo.backup.BackupManager
import io.github.kkedia803.pockettodo.backup.BackupManifest
import io.github.kkedia803.pockettodo.backup.BackupSettings
import io.github.kkedia803.pockettodo.backup.BackupWorker
import io.github.kkedia803.pockettodo.backup.RestoreState
import io.github.kkedia803.pockettodo.data.AppSettings
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.media.MediaRepository
import io.github.kkedia803.pockettodo.media.formatSize
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Settings → History and data: how long completed tasks are kept, and the space files take. */
@Composable
internal fun HistorySettings(knownUsage: Long? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keep by remember { mutableStateOf(AppSettings.keepCompletedDays(context)) }
    var confirm by rememberSaveable { mutableStateOf<Int?>(null) }
    // Screenshot tests pass the size, so the picture doesn't depend on when it finishes loading.
    var usage by remember { mutableStateOf(knownUsage) }
    LaunchedEffect(Unit) { if (knownUsage == null) usage = MediaRepository.get(context).usage().total }

    GroupCard {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
            Text("Keep completed tasks", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("Shown in the Calendar tab", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.selectableGroup()) {
            AppSettings.keepOptions.forEach { o ->
                val choose = {
                    // Shortening deletes old history, so ask first.
                    val current = keep
                    if (o != null && (current == null || o < current)) confirm = o
                    else { keep = o; AppSettings.setKeepCompletedDays(context, o) }
                }
                Row(
                    Modifier.fillMaxWidth().selectable(selected = keep == o, role = Role.RadioButton, onClick = choose)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(AppSettings.keepLabel(o), fontSize = 15.sp, fontWeight = if (keep == o) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.weight(1f))
                    RadioButton(selected = keep == o, onClick = null)
                }
            }
        }
    }
    GroupLabel("Storage")
    GroupCard {
        ActionRow(AppIcons.Attach, "Attachments and voice notes", "Stored inside the app, included in backups", usage?.let(::formatSize) ?: "")
    }
    confirm?.let { days ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Keep ${AppSettings.keepLabel(days)}?") },
            text = { Text("Completed tasks older than ${AppSettings.keepLabel(days).lowercase()} will be deleted, with their attachments. Back up first if you want to keep them.") },
            confirmButton = {
                TextButton(onClick = {
                    keep = days; AppSettings.setKeepCompletedDays(context, days); confirm = null
                    scope.launch { TaskRepository.get(context).rolloverAndRefresh() }
                }) { Text("Delete older") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

/** Settings → Backup: back up now, restore, automatic daily backups, storage used. */
@Composable
internal fun BackupSettingsSection(manualBackups: Flow<List<WorkInfo>>? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backup = remember { BackupManager.get(context) }
    // Both kinds of work run outside this screen; it only watches, so rotating it is harmless.
    val restore by backup.restoreState.collectAsState()
    // Screenshot tests pass their own, as they have no WorkManager.
    val manual by remember { manualBackups ?: BackupWorker.manualBackups(context) }.collectAsState(initial = emptyList())
    var waitingFor by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<Pair<Uri, BackupManifest>?>(null) }
    var folder by remember { mutableStateOf(BackupSettings.folder(context)) }
    var folderMenu by remember { mutableStateOf(false) }

    fun toast(s: String) = Toast.makeText(context, s, Toast.LENGTH_LONG).show()
    fun fail(e: Exception) = toast(BackupManager.failureMessage(e))

    LaunchedEffect(manual, waitingFor) {
        val done = manual.firstOrNull { it.id.toString() == waitingFor && it.state.isFinished } ?: return@LaunchedEffect
        waitingFor = null
        toast(BackupWorker.outcome(done))
    }
    LaunchedEffect(restore) {
        when (val state = restore) {
            is RestoreState.Done -> {
                val r = state.result
                toast(buildString {
                    append("Restored ").append(summary(r.manifest))
                    if (r.missingFiles > 0) append(" (${r.missingFiles} files were missing)")
                    if (!r.settingsRestored) append(". Some settings couldn't be saved.")
                })
                backup.restoreShown()
                (context as? Activity)?.recreate() // settings screens re-read their values
            }
            is RestoreState.Failed -> { toast(state.message); backup.restoreShown() }
            else -> Unit
        }
    }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try { waitingFor = BackupWorker.backupNow(context, uri).toString() } catch (e: Exception) { fail(e) }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try { pendingRestore = uri to backup.inspect(uri) } catch (e: Exception) { fail(e) }
        }
    }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            backup.setAutoFolder(uri)
            folder = uri
            BackupWorker.runNow(context)
            toast("Backing up to ${folderName(uri)} every day")
        } catch (e: Exception) { fail(e) }
    }

    val chooseFolder = { tree.launch(null) }
    if (folder == null) {
        WarningCard("Automatic backup is off", "If this phone is lost or reset, your tasks go with it.", "Choose a folder", chooseFolder)
    }
    GroupCard {
        ActionRow(AppIcons.Backup, "Back up now", "Tasks, history, ideas, files and settings in one file. Choose Drive to keep it off the phone.") {
            create.launch(BackupManager.suggestedName())
        }
        CardDivider()
        Box {
            val last = BackupSettings.lastAuto(context).takeIf { it > 0 }
            val error = BackupSettings.lastError(context)
            val subtitle = when {
                folder == null -> "Keeps the last ${BackupManager.AUTO_KEEP} days in a folder you choose"
                error != null -> error
                last != null -> "Last backup ${whenText(context, last)}"
                else -> "Daily, keeps the last ${BackupManager.AUTO_KEEP}"
            }
            ActionRow(AppIcons.History, "Automatic daily backup", subtitle, folder?.let(::folderName) ?: "Off") {
                if (folder == null) chooseFolder() else folderMenu = true
            }
            DropdownMenu(expanded = folderMenu, onDismissRequest = { folderMenu = false }) {
                DropdownMenuItem(text = { Text("Back up now") }, onClick = { folderMenu = false; BackupWorker.runNow(context); toast("Backing up…") })
                DropdownMenuItem(text = { Text("Change folder") }, onClick = { folderMenu = false; tree.launch(folder) })
                DropdownMenuItem(text = { Text("Turn off") }, onClick = { folderMenu = false; backup.setAutoFolder(null); folder = null })
            }
        }
    }
    GroupLabel("Restore")
    GroupCard {
        ActionRow(AppIcons.File, "Restore from backup", "Replaces what's in the app now") {
            open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        }
        backup.lastSafetyCopy()?.let { copy ->
            CardDivider()
            ActionRow(AppIcons.History, "Undo last restore", "Go back to the data you had before restoring") {
                scope.launch {
                    try { pendingRestore = Uri.fromFile(copy) to backup.inspect(Uri.fromFile(copy)) } catch (e: Exception) { fail(e) }
                }
            }
        }
    }

    pendingRestore?.let { (uri, m) ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "From ${whenText(context, m.createdAt)}: ${summary(m)}.\n\n" +
                        "Everything in the app now is replaced. A copy of your current data is kept, so you can undo this from Settings.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    backup.startRestore(uri)
                }) { Text("Replace and restore") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Cancel") } },
        )
    }

    val restoreRunning = restore == RestoreState.Running
    val backingUp = waitingFor != null && manual.none { it.id.toString() == waitingFor && it.state.isFinished }
    if (restoreRunning || backingUp) {
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            // A backup carries on by itself, so it can be hidden. A restore replaces the data being shown.
            confirmButton = { if (!restoreRunning) TextButton(onClick = { waitingFor = null }) { Text("Hide") } },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Column { Text(if (restoreRunning) "Restoring…" else "Backing up…", style = MaterialTheme.typography.bodyLarge) }
                }
            },
        )
    }
}

private fun plural(n: Int, one: String) = "$n $one" + if (n == 1) "" else "s"

private fun summary(m: BackupManifest) =
    listOf(plural(m.tasks, "task"), plural(m.ideas, "idea"), plural(m.files, "file")).joinToString(", ")

/** "primary:Documents/Todo" → "Documents/Todo". */
private fun folderName(tree: Uri): String = runCatching {
    DocumentsContract.getTreeDocumentId(tree).substringAfter(':').ifEmpty { "Phone storage" }
}.getOrDefault("Chosen folder")

private fun whenText(context: android.content.Context, millis: Long): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "d MMM yyyy, HH:mm" else "d MMM yyyy, h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}
