package io.github.kkedia803.pockettodo.ideas

import androidx.compose.material3.LocalTextStyle
import io.github.kkedia803.pockettodo.ui.theme.Look
import io.github.kkedia803.pockettodo.ui.GroupLabel
import io.github.kkedia803.pockettodo.ui.GroupCard
import io.github.kkedia803.pockettodo.ui.Headline
import io.github.kkedia803.pockettodo.ui.HeaderCard
import android.media.MediaPlayer
import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.Idea
import io.github.kkedia803.pockettodo.media.AttachMenu
import io.github.kkedia803.pockettodo.media.AttachTile
import io.github.kkedia803.pockettodo.media.AttachmentStrip
import io.github.kkedia803.pockettodo.media.MediaItem
import io.github.kkedia803.pockettodo.media.StagedMedia
import io.github.kkedia803.pockettodo.media.item
import io.github.kkedia803.pockettodo.media.rememberMediaPicker
import io.github.kkedia803.pockettodo.media.stagedMediaSaver
import androidx.compose.material3.IconButton
import io.github.kkedia803.pockettodo.data.IdeaLists
import io.github.kkedia803.pockettodo.ui.theme.AppIcons
import io.github.kkedia803.pockettodo.ui.theme.Calm
import kotlinx.coroutines.delay
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What the Ideas section can do (kept separate from the database so the UI is previewable). */
class IdeaActions(
    val addText: (String) -> Unit = {},
    /** Text and/or media; media-only ideas are fine. */
    val add: (String, List<StagedMedia>) -> Unit = { _, _ -> },
    val attach: (Long, StagedMedia) -> Unit = { _, _ -> },
    val removeAttachment: (Attachment) -> Unit = {},
    val mediaItem: (Attachment) -> MediaItem? = { null },
    /** Throw away media picked in the composer but never saved. */
    val discard: (List<StagedMedia>) -> Unit = {},
    val record: () -> Unit = {},
    val update: (Long, String) -> Unit = { _, _ -> },
    val delete: (Idea) -> Unit = {},
    val audioFile: (Idea) -> File? = { null },
)

/** The Ideas section: write box, then ideas grouped by day, newest first. Content layer (solid cards). */
@Composable
fun IdeasContent(
    ideas: List<Idea>,
    actions: IdeaActions,
    attachments: Map<Long, List<Attachment>> = emptyMap(),
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val player = rememberIdeaPlayer()
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editing = ideas.firstOrNull { it.id == editingId }
    Column(Modifier.fillMaxWidth()) {
        HeaderCard {
            Text("Ideas", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Look.Mist, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
            Headline("Get it out\nof your head.", Modifier.padding(start = 4.dp, top = 8.dp, bottom = 16.dp))
            Composer(player, actions)
        }
        Spacer(Modifier.height(6.dp))
        if (ideas.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(AppIcons.Lightbulb, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(8.dp))
                Text("No ideas yet", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tap the mic to say it, or write it above. The widget's mic records straight from your home screen.",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            IdeaLists.byDay(ideas, today, zone).forEach { (label, dayIdeas) ->
                GroupLabel(label.lowercase().replaceFirstChar { it.uppercase() })
                IdeaCard(dayIdeas, player, actions, attachments, onEdit = { editingId = it.id })
            }
            Text("${ideas.size} idea" + (if (ideas.size == 1) "" else "s") + " · only on this phone",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 26.dp, top = 8.dp))
        }
    }
    editing?.let { idea -> IdeaEditor(idea, player, actions, attachments[idea.id].orEmpty()) { editingId = null } }
}

/** Ideas in one card. [day] adds a date to each row's time, for where no heading says it. */
@Composable
internal fun IdeaCard(
    ideas: List<Idea>,
    player: IdeaPlayer,
    actions: IdeaActions,
    attachments: Map<Long, List<Attachment>>,
    onEdit: (Idea) -> Unit,
    day: (Idea) -> String? = { null },
) {
    GroupCard(Modifier.animateContentSize()) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            ideas.forEachIndexed { i, idea ->
                key(idea.id) {
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    IdeaRow(idea, player, actions, attachments[idea.id].orEmpty(), day(idea)) { onEdit(idea) }
                }
            }
        }
    }
}

@Composable
private fun Composer(player: IdeaPlayer, actions: IdeaActions) {
    // The draft stays until saved or removed. Copies left by a draft that is never restored are
    // cleared by the orphan sweep, so nothing is deleted just because the composer left the screen.
    var text by rememberSaveable { mutableStateOf("") }
    var staged by rememberSaveable(stateSaver = stagedMediaSaver) { mutableStateOf(listOf<StagedMedia>()) }
    var menu by remember { mutableStateOf(false) }
    val picker = rememberMediaPicker { staged = staged + it }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Look.card())) {
        if (staged.isNotEmpty() || picker.busy > 0) {
            AttachmentStrip(
                items = staged.map { it.item() }, player = player, busy = picker.busy,
                onRemove = { item -> item.staged?.let { actions.discard(listOf(it)); staged = staged - it } },
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                if (text.isEmpty()) Text("Write an idea…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                BasicTextField(
                    value = text, onValueChange = { text = it }, maxLines = 6,
                    textStyle = LocalTextStyle.current.copy(fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(AppIcons.Attach, "Attach photo, video, audio or file", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AttachMenu(menu, onDismiss = { menu = false }, picker)
            }
            val enabled = text.isNotBlank() || staged.isNotEmpty()
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(if (enabled) Look.Coral else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(enabled = enabled) { actions.add(text, staged); text = ""; staged = emptyList() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, "Save idea", modifier = Modifier.size(20.dp),
                    tint = if (enabled) Look.OnCoral else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun IdeaRow(idea: Idea, player: IdeaPlayer, actions: IdeaActions, media: List<Attachment>, day: String?, onEdit: () -> Unit) {
    val context = LocalContext.current
    val time = remember(idea.createdAt) {
        Instant.ofEpochMilli(idea.createdAt).atZone(ZoneId.systemDefault()).toLocalTime()
            .format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"))
    }
    val stamp = listOfNotNull(day, time).joinToString(" · ")
    Row(Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(horizontal = 4.dp, vertical = 14.dp), verticalAlignment = Alignment.Top) {
        if (idea.isVoice) {
            val playing = player.playingId == idea.id
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                    .clickable { actions.audioFile(idea)?.let { player.toggle(idea, it) } },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) AppIcons.Pause else AppIcons.Play, if (playing) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val progress = if (playing && idea.durationMs > 0) (player.positionMs.toFloat() / idea.durationMs).coerceIn(0f, 1f) else 0f
                Waveform(idea.id, progress)
                Row(Modifier.padding(top = 6.dp)) {
                    Text(
                        if (playing) "${IdeaLists.duration(player.positionMs)} / ${IdeaLists.duration(idea.durationMs)}"
                        else "Voice · ${IdeaLists.duration(idea.durationMs)}",
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(stamp, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (idea.text.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(idea.text, fontSize = 15.sp)
                }
                IdeaMedia(media, player, actions)
            }
        } else {
            Column(Modifier.weight(1f)) {
                if (idea.text.isNotBlank()) {
                    Text(idea.text, fontSize = 16.sp)
                    Spacer(Modifier.height(4.dp))
                }
                IdeaMedia(media, player, actions, bottom = 6.dp)
                Text(stamp, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun IdeaMedia(media: List<Attachment>, player: IdeaPlayer, actions: IdeaActions, bottom: androidx.compose.ui.unit.Dp = 0.dp) {
    val items = media.mapNotNull(actions.mediaItem)
    if (items.isEmpty()) return
    AttachmentStrip(items, player, Modifier.padding(top = 8.dp, bottom = bottom))
}

/** A static, decorative waveform (shape derived from the idea's id); the played part takes the accent colour. */
@Composable
private fun Waveform(seed: Long, progress: Float) {
    val bars = remember(seed) {
        val r = java.util.Random(seed * 7919 + 13)
        List(30) { 6 + (r.nextFloat() * r.nextFloat() * 22).toInt() }
    }
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        bars.forEachIndexed { i, h ->
            Box(Modifier.weight(1f).height(h.dp).clip(RoundedCornerShape(2.dp)).background(if (i < progress * bars.size) on else off))
        }
    }
}

/** The dialog for one idea: change its text and attachments, or delete it. */
@Composable
internal fun IdeaEditor(idea: Idea, player: IdeaPlayer, actions: IdeaActions, media: List<Attachment>, onClose: () -> Unit) {
    val picker = rememberMediaPicker { actions.attach(idea.id, it) }
    var text by rememberSaveable(idea.id) { mutableStateOf(idea.text) }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (idea.isVoice) "Voice idea · ${IdeaLists.duration(idea.durationMs)}" else "Idea") },
        text = {
            Column {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, minLines = 3, maxLines = 8,
                    label = { Text(if (idea.isVoice) "Add a note (optional)" else "Idea") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                AttachmentStrip(
                    items = media.mapNotNull(actions.mediaItem), player = player, busy = picker.busy,
                    onRemove = { item -> item.attachment?.let(actions.removeAttachment) },
                    leading = { AttachTile(picker) },
                )
            }
        },
        confirmButton = { TextButton(onClick = { actions.update(idea.id, text); onClose() }) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    if (!confirmDelete) { confirmDelete = true; return@TextButton }
                    if (player.playingId == idea.id) player.stop()
                    actions.delete(idea)
                    onClose()
                }) {
                    Text(if (confirmDelete) "Tap again to delete" else "Delete", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onClose) { Text("Cancel") }
            }
        },
    )
}

// ============================================================================= playback

/** One MediaPlayer for the whole list: starting a note stops the previous one. */
@Stable
class IdeaPlayer {
    var playingId by mutableStateOf<Long?>(null)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    private var player: MediaPlayer? = null

    fun toggle(idea: Idea, file: File) = toggle(idea.id, file)

    /** Plays [file] under [key] (idea ids are positive; attachments use negative keys). Tapping again stops. */
    fun toggle(key: Long, file: File) {
        if (playingId == key) { stop(); return }
        stop()
        if (!file.exists()) return
        player = runCatching {
            MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { stop() }
                prepare()
                start()
            }
        }.getOrNull()
        if (player != null) { playingId = key; positionMs = 0 }
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        playingId = null
        positionMs = 0
    }

    internal fun tick() { player?.let { p -> runCatching { positionMs = p.currentPosition.toLong() } } }
}

@Composable
fun rememberIdeaPlayer(): IdeaPlayer {
    val player = remember { IdeaPlayer() }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    LaunchedEffect(player.playingId) {
        while (player.playingId != null) { player.tick(); delay(100) }
    }
    return player
}
