package io.github.kkedia803.pockettodo.media

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.github.kkedia803.pockettodo.data.Attachment
import io.github.kkedia803.pockettodo.data.IdeaLists
import io.github.kkedia803.pockettodo.data.MediaKind
import io.github.kkedia803.pockettodo.ideas.IdeaPlayer
import io.github.kkedia803.pockettodo.ideas.IdeaRecorder
import io.github.kkedia803.pockettodo.ui.theme.AppIcons
import io.github.kkedia803.pockettodo.ui.theme.Calm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** One thing to show in an attachment strip: a saved [Attachment] or a not-yet-saved [StagedMedia]. */
data class MediaItem(
    val key: Long,
    val file: File,
    val kind: MediaKind,
    val mimeType: String,
    val name: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val attachment: Attachment? = null,
    val staged: StagedMedia? = null,
)

/** Attachments use negative player keys so they never clash with idea ids. */
fun MediaRepository.item(a: Attachment) =
    MediaItem(-a.id, file(a), a.kind, a.mimeType, a.displayName, a.sizeBytes, a.durationMs, attachment = a)

fun StagedMedia.item() =
    MediaItem(-(2_000_000_000L + abs(file.name.hashCode().toLong())), file, kind, mimeType, displayName, sizeBytes, durationMs, staged = this)

/** A short, plain explanation for the person who tried to add the file. */
fun Throwable.importMessage(): String {
    val e = this as? ImportException ?: return "Couldn't add that file"
    val name = e.displayName?.let { "\"$it\"" } ?: "That file"
    return when (e.problem) {
        ImportProblem.TOO_LARGE ->
            if (e.sizeBytes > 0) "$name is ${formatSize(e.sizeBytes)}. The limit is ${formatSize(e.limitBytes)}."
            else "$name is too large. The limit is ${formatSize(e.limitBytes)}."
        ImportProblem.NO_SPACE -> "Not enough free space on the phone to add $name"
        ImportProblem.UNREADABLE -> "Couldn't read $name"
    }
}

fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.0f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
}

// ============================================================================= thumbnails

/** Small, cached, downsampled thumbnails, decoded off the main thread. No image library needed. */
object Thumbnails {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun cached(file: File, px: Int): Bitmap? = cache.get(key(file, px))

    fun load(file: File, kind: MediaKind, px: Int): Bitmap? {
        cache.get(key(file, px))?.let { return it }
        val bmp = when (kind) {
            MediaKind.IMAGE -> decodeImage(file, px)
            MediaKind.VIDEO -> videoFrame(file, px)
            else -> null
        } ?: return null
        cache.put(key(file, px), bmp)
        return bmp
    }

    private fun key(file: File, px: Int) = "${file.path}@$px"

    private fun decodeImage(file: File, px: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val rotation = runCatching {
            when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        return if (rotation == 0f) bmp
        else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
    }

    private fun videoFrame(file: File, px: Int): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { ThumbnailUtils.createVideoThumbnail(file, Size(px, px), null) }.getOrNull()
        } else {
            runCatching {
                val r = MediaMetadataRetriever()
                try { r.setDataSource(file.path); r.frameAtTime } finally { r.release() }
            }.getOrNull()
        }
}

@Composable
fun rememberThumbnail(file: File, kind: MediaKind, px: Int): ImageBitmap? {
    var bitmap by remember(file, px) { mutableStateOf(Thumbnails.cached(file, px)?.asImageBitmap()) }
    LaunchedEffect(file, px) {
        if (bitmap == null) bitmap = withContext(Dispatchers.IO) { runCatching { Thumbnails.load(file, kind, px) }.getOrNull() }?.asImageBitmap()
    }
    return bitmap
}

// ============================================================================= open / share

private fun uriFor(context: Context, file: File) = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

/** Opens a private file in the user's app of choice (video player, PDF viewer...) with a read-only link. */
fun openExternally(context: Context, file: File, mime: String) {
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(context, file), mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this phone can open this file", Toast.LENGTH_SHORT).show()
    }
}

/** Sends a copy to another app (WhatsApp, Gmail, Files...). */
fun shareFile(context: Context, file: File, mime: String) {
    val intent = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

// ============================================================================= strip

/**
 * Horizontal strip of attachments. Photos and videos show thumbnails; audio plays inline;
 * files show their name. Tap opens; long-press offers Open with / Share / Remove.
 * [leading] is typically the "Attach" tile.
 */
@Composable
fun AttachmentStrip(
    items: List<MediaItem>,
    player: IdeaPlayer,
    modifier: Modifier = Modifier,
    onRemove: ((MediaItem) -> Unit)? = null,
    busy: Int = 0,
    leading: (@Composable () -> Unit)? = null,
) {
    var viewing by remember { mutableStateOf<MediaItem?>(null) }
    if (items.isEmpty() && leading == null && busy == 0) return
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (leading != null) item(key = "add") { leading() }
        items(items, key = { it.key }) { item -> MediaTile(item, player, onRemove) { viewing = item } }
        if (busy > 0) item(key = "busy") {
            Box(Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
            }
        }
    }
    viewing?.let { ImageViewerDialog(it, onDismiss = { viewing = null }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaTile(item: MediaItem, player: IdeaPlayer, onRemove: ((MediaItem) -> Unit)?, onView: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val open: () -> Unit = {
        when (item.kind) {
            MediaKind.IMAGE -> onView()
            MediaKind.AUDIO -> player.toggle(item.key, item.file)
            else -> openExternally(context, item.file, item.mimeType)
        }
    }
    Box {
        when (item.kind) {
            MediaKind.IMAGE, MediaKind.VIDEO -> {
                val px = with(LocalDensity.current) { 76.dp.roundToPx() }
                val thumb = rememberThumbnail(item.file, item.kind, px)
                Box(
                    Modifier.size(76.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .combinedClickable(onClick = open, onLongClick = { menu = true }),
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumb != null) Image(thumb, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(if (item.kind == MediaKind.IMAGE) AppIcons.Image else AppIcons.Play, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (item.kind == MediaKind.VIDEO) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Play, "Play video", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        if (item.durationMs > 0) {
                            Text(IdeaLists.duration(item.durationMs), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 4.dp, vertical = 1.dp))
                        }
                    }
                }
            }
            MediaKind.AUDIO -> {
                val playing = player.playingId == item.key
                Row(
                    Modifier.height(76.dp).width(176.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .combinedClickable(onClick = open, onLongClick = { menu = true }).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Icon(if (playing) AppIcons.Pause else AppIcons.Play, if (playing) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Text(
                            if (playing) "${IdeaLists.duration(player.positionMs)} / ${IdeaLists.duration(item.durationMs)}" else IdeaLists.duration(item.durationMs),
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            MediaKind.FILE -> Row(
                Modifier.height(76.dp).width(176.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .combinedClickable(onClick = open, onLongClick = { menu = true }).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.File, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(formatSize(item.sizeBytes), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (onRemove != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)).clickable { if (item.attachment != null) confirm = true else onRemove(item) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, "Remove ${item.name}", tint = Color.White, modifier = Modifier.size(14.dp)) }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Open with…") }, onClick = { menu = false; openExternally(context, item.file, item.mimeType) })
            DropdownMenuItem(text = { Text("Share…") }, onClick = { menu = false; shareFile(context, item.file, item.mimeType) })
            if (onRemove != null) DropdownMenuItem(text = { Text("Remove", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; confirm = true })
        }
    }
    if (confirm && onRemove != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Remove this ${item.kind.label.lowercase()}?") },
            text = { Text("It's deleted from the app. Copies you shared elsewhere aren't affected.") },
            confirmButton = { TextButton(onClick = { confirm = false; onRemove(item) }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

/** Full-screen photo with pinch-zoom and pan. */
@Composable
fun ImageViewerDialog(item: MediaItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val full = rememberThumbnail(item.file, item.kind, 2048)
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (full != null) {
                Image(
                    full, item.name,
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 6f)
                                offset = if (scale == 1f) Offset.Zero else offset + pan
                            }
                        }
                        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                    contentScale = ContentScale.Fit,
                )
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { shareFile(context, item.file, item.mimeType) }) { Icon(Icons.Filled.Share, "Share", tint = Color.White) }
            }
        }
    }
}

// ============================================================================= adding media

/** Launchers for every way of adding media; results arrive as [StagedMedia] via [onAdded]. */
class MediaPicker internal constructor(
    val busy: Int,
    val gallery: () -> Unit,
    val camera: () -> Unit,
    val record: () -> Unit,
    val file: () -> Unit,
)

@Composable
fun rememberMediaPicker(onAdded: (StagedMedia) -> Unit): MediaPicker {
    val context = LocalContext.current
    val repo = remember { MediaRepository.get(context) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableIntStateOf(0) }
    var recording by remember { mutableStateOf(false) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun importAll(all: List<android.net.Uri>) {
        if (all.isEmpty()) return
        val uris = all.take(ImportLimits.MAX_FILES_PER_BATCH)
        if (all.size > uris.size) {
            Toast.makeText(context, "Added the first ${uris.size} of ${all.size} files", Toast.LENGTH_LONG).show()
        }
        busy += uris.size
        scope.launch {
            uris.forEach { uri ->
                runCatching { repo.import(uri) }
                    .onSuccess(onAdded)
                    .onFailure { e ->
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        Toast.makeText(context, e.importMessage(), Toast.LENGTH_LONG).show()
                    }
                busy -= 1
            }
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { importAll(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { importAll(it) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraPath?.let(::File)
        cameraPath = null
        if (ok && f != null && f.length() > 0) {
            val name = "Photo " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH.mm")) + ".jpg"
            onAdded(repo.stage(f, MediaKind.IMAGE, "image/jpeg", name))
        } else f?.delete()
    }

    if (recording) {
        AudioRecordDialog(onDismiss = { recording = false }) { staged -> recording = false; onAdded(staged) }
    }

    return MediaPicker(
        busy = busy,
        gallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
        camera = {
            val f = repo.newFile(MediaKind.IMAGE, ".jpg")
            cameraPath = f.path
            try { cameraLauncher.launch(uriFor(context, f)) } catch (_: ActivityNotFoundException) {
                f.delete(); cameraPath = null
                Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
            }
        },
        record = { recording = true },
        file = { files.launch(arrayOf("*/*")) },
    )
}

/** "Attach" tile with a menu of sources. */
@Composable
fun AttachTile(picker: MediaPicker) {
    var open by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Calm.border(), RoundedCornerShape(12.dp))
                .clickable { open = true },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(AppIcons.Attach, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text("Attach", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
        }
        AttachMenu(open, onDismiss = { open = false }, picker)
    }
}

/** The same menu for any anchor (e.g. the paperclip in the idea composer). */
@Composable
fun AttachMenu(expanded: Boolean, onDismiss: () -> Unit, picker: MediaPicker) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        MenuRow("Photo or video", AppIcons.Image) { onDismiss(); picker.gallery() }
        MenuRow("Take photo", AppIcons.Camera) { onDismiss(); picker.camera() }
        MenuRow("Record audio", AppIcons.Mic) { onDismiss(); picker.record() }
        MenuRow("File", AppIcons.File) { onDismiss(); picker.file() }
    }
}

@Composable
private fun MenuRow(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, null, Modifier.size(20.dp)) }, onClick = onClick)
}

/** Small recorder dialog for audio attachments (same engine as voice ideas). */
@Composable
fun AudioRecordDialog(onDismiss: () -> Unit, onDone: (StagedMedia) -> Unit) {
    val context = LocalContext.current
    val repo = remember { MediaRepository.get(context) }
    val recorder = remember { IdeaRecorder(context) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var started by remember { mutableStateOf(false) }

    fun start() {
        try {
            recorder.start(repo.newFile(MediaKind.AUDIO, ".m4a")); started = true
        } catch (_: Exception) {
            recorder.cancel(); error = "Couldn't start the microphone."
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) start() else error = "Microphone access is off. Turn it on in Settings to record."
    }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(started) {
        while (started && recorder.isRecording) { elapsed = recorder.elapsedMs; delay(100) }
    }
    fun finish() {
        val f = recorder.file
        val d = recorder.stop()
        if (d != null && f != null) {
            val name = "Recording " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM HH.mm")) + ".m4a"
            onDone(repo.stage(f, MediaKind.AUDIO, "audio/mp4", name))
        } else onDismiss()
    }
    Dialog(onDismissRequest = { recorder.cancel(); onDismiss() }) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (error != null) "Can't record" else "Recording", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                if (error != null) {
                    Text(error!!, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(IdeaLists.duration(elapsed), fontSize = 44.sp, fontWeight = FontWeight.Light)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { recorder.cancel(); onDismiss() }) { Text(if (error != null) "Close" else "Discard") }
                    if (error == null) {
                        TextButton(onClick = { finish() }, enabled = started) { Text("Stop & attach", fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}

