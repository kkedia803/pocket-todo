package io.github.kkedia803.pockettodo.share

import io.github.kkedia803.pockettodo.data.launchSave
import android.content.Context
import io.github.kkedia803.pockettodo.ui.theme.ThemeChoice
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import io.github.kkedia803.pockettodo.data.IdeaRepository
import io.github.kkedia803.pockettodo.data.OwnerType
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.ideas.rememberIdeaPlayer
import io.github.kkedia803.pockettodo.media.AttachmentStrip
import io.github.kkedia803.pockettodo.media.MediaRepository
import io.github.kkedia803.pockettodo.media.StagedMedia
import io.github.kkedia803.pockettodo.media.item
import io.github.kkedia803.pockettodo.ui.PillButton
import io.github.kkedia803.pockettodo.ui.Scrim
import io.github.kkedia803.pockettodo.ui.Sheet
import io.github.kkedia803.pockettodo.ui.theme.Calm
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class SaveAs { IDEA, TASK }
enum class ShareWhen(val label: String) { TODAY("Today"), TOMORROW("Tomorrow"), SOMEDAY("Someday") }

/** UI state of the share sheet (kept by the activity so the copies survive recomposition). */
class ShareUiState {
    var saveAs by mutableStateOf(SaveAs.IDEA)
    var text by mutableStateOf("")
    var whenChoice by mutableStateOf(ShareWhen.TODAY)
    var staged by mutableStateOf(listOf<StagedMedia>())
    var pending by mutableIntStateOf(0)
    var progress by mutableFloatStateOf(0f)
    var failed by mutableIntStateOf(0)
}

/**
 * "Save to Pocket Todo" in Android's share sheet. Accepts text and any media, one or many.
 * Shared files are copied in at once: the sender's permission to read them ends when this
 * screen closes. Cancelling deletes the copies.
 */
class ShareActivity : ComponentActivity() {
    private val ui = ShareUiState()
    private val media by lazy { MediaRepository.get(this) }
    private var saved = false
    private var saving = false

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(ThemeChoice.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val uris = sharedUris(intent)
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        ui.text = listOf(subject, text).filter { it.isNotEmpty() }.distinct().joinToString("\n")
        // Plain text (a link, a message) is usually something to do; media is usually something to keep.
        ui.saveAs = if (uris.isEmpty()) SaveAs.TASK else SaveAs.IDEA
        if (savedInstanceState == null) importAll(uris)

        setContent {
            TodoTheme {
                Scrim(onDismiss = ::cancel) {
                    ShareSheet(ui, onCancel = ::cancel, onSave = ::save, onRemove = { s ->
                        media.discard(listOf(s)); ui.staged = ui.staged - s
                    })
                }
            }
        }
    }

    private fun importAll(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size > MAX_SHARED_FILES) {
            Toast.makeText(this, "Share up to $MAX_SHARED_FILES files at a time", Toast.LENGTH_LONG).show()
            return
        }
        ui.pending = uris.size
        lifecycleScope.launch {
            var firstError: String? = null
            uris.forEach { uri ->
                ui.progress = 0f
                try {
                    val file = media.import(uri) { ui.progress = it }
                    ui.staged = ui.staged + file
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (firstError == null) firstError = e.message ?: "Couldn't read the shared file"
                    ui.failed += 1
                }
                ui.pending -= 1
            }
            firstError?.let {
                val detail = if (ui.failed == 1) it else "${ui.failed} files couldn't be imported. $it"
                Toast.makeText(this@ShareActivity, detail, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun save() {
        if (saving) return // a second tap would save it twice
        saving = true
        val text = ui.text.trim()
        val staged = ui.staged
        lifecycleScope.launchSave {
            val where = when (ui.saveAs) {
                SaveAs.IDEA -> { IdeaRepository.get(this@ShareActivity).add(text, staged); "Ideas" }
                SaveAs.TASK -> {
                    val lines = text.lines()
                    val title = lines.first().take(140).ifBlank { staged.firstOrNull()?.displayName ?: "Shared item" }
                    val notes = (listOf(lines.first().drop(140)) + lines.drop(1)).joinToString("\n").trim()
                    val date = when (ui.whenChoice) {
                        ShareWhen.TODAY -> LocalDate.now()
                        ShareWhen.TOMORROW -> LocalDate.now().plusDays(1)
                        ShareWhen.SOMEDAY -> null
                    }
                    val id = TaskRepository.get(this@ShareActivity).add(title, date, notes = notes)
                    media.attach(staged, OwnerType.TASK, id)
                    ui.whenChoice.label
                }
            }
            saved = true
            Toast.makeText(this@ShareActivity, "Saved to $where", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun cancel() {
        if (saving) return // it is being saved; closing now would delete its files
        if (!saved) media.discard(ui.staged)
        ui.staged = emptyList()
        finish()
    }

    override fun onDestroy() {
        if (isFinishing && !saved && !saving) media.discard(ui.staged)
        super.onDestroy()
    }

    companion object {
        private const val MAX_SHARED_FILES = 20

        /**
         * Content URIs from EXTRA_STREAM (single or list) and ClipData. file:// is refused: a
         * sender could otherwise point us at our own private files.
         */
        fun sharedUris(intent: Intent): List<Uri> {
            val out = LinkedHashSet<Uri>()
            when (intent.action) {
                Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(out::add)
                Intent.ACTION_SEND_MULTIPLE ->
                    IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(out::addAll)
            }
            intent.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let(out::add) }
            return out.filter { it.scheme == ContentResolver.SCHEME_CONTENT }
        }
    }
}

@Composable
fun ShareSheet(ui: ShareUiState, onCancel: () -> Unit, onSave: () -> Unit, onRemove: (StagedMedia) -> Unit) {
    val player = rememberIdeaPlayer()
    Sheet {
        Text("Save to Pocket Todo", fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
        Spacer(Modifier.height(14.dp))
        // Idea | Task
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(4.dp)) {
            SaveAs.entries.forEach { opt ->
                val sel = ui.saveAs == opt
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                        .then(if (sel) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier)
                        .clickable { ui.saveAs = opt },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (opt == SaveAs.IDEA) "Idea" else "Task", fontSize = 14.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, Calm.border(), RoundedCornerShape(16.dp)).padding(14.dp)) {
            if (ui.text.isEmpty()) {
                Text(if (ui.saveAs == SaveAs.TASK) "What needs doing? (first line = title)" else "Add a note (optional)",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            }
            BasicTextField(
                value = ui.text, onValueChange = { ui.text = it }, maxLines = 8,
                textStyle = TextStyle(fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (ui.saveAs == SaveAs.TASK) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareWhen.entries.forEach { w ->
                    val sel = ui.whenChoice == w
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.height(40.dp).clip(shape)
                            .then(if (sel) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier.border(1.dp, Calm.border(), shape))
                            .clickable { ui.whenChoice = w }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (sel) { Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer); Spacer(Modifier.width(6.dp)) }
                        Text(w.label, fontSize = 14.sp, color = if (sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        if (ui.staged.isNotEmpty() || ui.pending > 0) {
            Spacer(Modifier.height(14.dp))
            AttachmentStrip(ui.staged.map { it.item() }, player, busy = ui.pending, onRemove = { it.staged?.let(onRemove) })
            if (ui.pending > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { ui.progress }, modifier = Modifier.fillMaxWidth())
                Text("Copying ${ui.pending} item(s) into the app…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        val canSave = ui.pending == 0 && when (ui.saveAs) {
            SaveAs.IDEA -> ui.text.isNotBlank() || ui.staged.isNotEmpty()
            SaveAs.TASK -> ui.text.isNotBlank() || ui.staged.isNotEmpty()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Cancel", primary = false, enabled = true, modifier = Modifier.weight(1f), onClick = onCancel)
            PillButton(if (ui.saveAs == SaveAs.IDEA) "Save idea" else "Save task", primary = true, enabled = canSave, modifier = Modifier.weight(1f), onClick = onSave)
        }
    }
}
