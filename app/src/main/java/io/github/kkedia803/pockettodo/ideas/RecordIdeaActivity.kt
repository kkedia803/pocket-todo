package io.github.kkedia803.pockettodo.ideas

import io.github.kkedia803.pockettodo.data.launchSave
import android.content.Context
import io.github.kkedia803.pockettodo.ui.theme.ThemeChoice
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import io.github.kkedia803.pockettodo.data.IdeaLists
import io.github.kkedia803.pockettodo.data.IdeaRepository
import io.github.kkedia803.pockettodo.ui.PillButton
import io.github.kkedia803.pockettodo.ui.Scrim
import io.github.kkedia803.pockettodo.ui.Sheet
import io.github.kkedia803.pockettodo.ui.theme.AppIcons
import io.github.kkedia803.pockettodo.ui.theme.Calm
import io.github.kkedia803.pockettodo.ui.theme.TodoTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class RecPhase { WAITING_PERMISSION, RECORDING, TOO_SHORT, DENIED, ERROR, TYPING, SAVED }

/** Observable UI state of the recorder sheet. */
class RecorderUiState {
    var phase by mutableStateOf(RecPhase.WAITING_PERMISSION)
    var elapsedMs by mutableLongStateOf(0L)
    var levels by mutableStateOf(List(LEVEL_BARS) { 0f })
    var savedLabel by mutableStateOf("Idea saved")

    companion object { const val LEVEL_BARS = 36 }
}

/**
 * Opened by the widget's mic button (and the app's mic). Starts recording at once in a small
 * glass sheet over the home screen; Stop saves the voice note into Ideas. Leaving the screen
 * while recording saves too, so an idea is never lost.
 */
class RecordIdeaActivity : ComponentActivity() {
    private lateinit var recorder: IdeaRecorder
    private val repo by lazy { IdeaRepository.get(this) }
    private val ui = RecorderUiState()

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else ui.phase = RecPhase.DENIED
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(ThemeChoice.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        recorder = IdeaRecorder(this)
        if (intent.getBooleanExtra(EXTRA_TYPE, false)) ui.phase = RecPhase.TYPING
        setContent {
            TodoTheme {
                Scrim(onDismiss = ::onOutsideTap) {
                    RecorderSheet(
                        ui,
                        onStop = ::stopAndSave,
                        onCancel = ::cancelAndClose,
                        onTypeInstead = ::typeInstead,
                        onRecordAgain = ::startOrAsk,
                        onSaveText = ::saveText,
                        onOpenSettings = {
                            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                        },
                    )
                }
            }
        }
        if (savedInstanceState == null && ui.phase != RecPhase.TYPING) startOrAsk()
    }

    private fun startOrAsk() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
        else { ui.phase = RecPhase.WAITING_PERMISSION; permission.launch(Manifest.permission.RECORD_AUDIO) }
    }

    private fun startRecording() {
        try {
            recorder.start(repo.newRecordingFile())
        } catch (e: Exception) {
            recorder.cancel()
            ui.phase = RecPhase.ERROR
            return
        }
        ui.phase = RecPhase.RECORDING
        ui.elapsedMs = 0
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        lifecycleScope.launch {
            while (recorder.isRecording) {
                ui.elapsedMs = recorder.elapsedMs
                ui.levels = (ui.levels + recorder.level()).takeLast(RecorderUiState.LEVEL_BARS)
                if (ui.elapsedMs >= IdeaRecorder.MAX_MS) { stopAndSave(); break }
                delay(70)
            }
        }
    }

    private fun stopAndSave() {
        val file = recorder.file
        val duration = recorder.stop()
        if (duration == null || file == null) { ui.phase = RecPhase.TOO_SHORT; return }
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        val save = lifecycleScope.launchSave { repo.addVoice(file, duration) }
        lifecycleScope.launch {
            save.join()
            ui.savedLabel = "Voice idea saved · ${IdeaLists.duration(duration)}"
            ui.phase = RecPhase.SAVED
            delay(750)
            finish()
        }
    }

    private var savingText = false

    private fun saveText(text: String) {
        if (savingText || text.isBlank()) return
        savingText = true
        val save = lifecycleScope.launchSave { repo.addText(text) }
        lifecycleScope.launch {
            save.join()
            ui.savedLabel = "Idea saved"
            ui.phase = RecPhase.SAVED
            delay(600)
            finish()
        }
    }

    private fun typeInstead() {
        recorder.cancel()
        ui.phase = RecPhase.TYPING
    }

    private fun cancelAndClose() {
        recorder.cancel()
        finish()
    }

    /** Tapping outside never throws a recording away: it saves it. */
    private fun onOutsideTap() {
        if (recorder.isRecording) stopAndSave() else if (ui.phase != RecPhase.SAVED) finish()
    }

    override fun onStop() {
        super.onStop()
        // Home button / screen off while recording: keep what was said.
        if (recorder.isRecording && !isChangingConfigurations) {
            val file = recorder.file
            val duration = recorder.stop()
            if (duration != null && file != null) {
                val app = applicationContext
                background.launch { IdeaRepository.get(app).addVoice(file, duration) }
            }
            finish()
        }
    }

    companion object {
        /** Open straight into "type an idea" instead of recording. */
        const val EXTRA_TYPE = "type"
        private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

// ============================================================================= UI

@Composable
fun RecorderSheet(
    ui: RecorderUiState,
    onStop: () -> Unit = {},
    onCancel: () -> Unit = {},
    onTypeInstead: () -> Unit = {},
    onRecordAgain: () -> Unit = {},
    onSaveText: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    Sheet {
        when (ui.phase) {
            RecPhase.RECORDING -> Recording(ui, onStop, onCancel, onTypeInstead)
            RecPhase.SAVED -> Message(ui.savedLabel, done = true)
            RecPhase.WAITING_PERMISSION -> Message("Allow the microphone to record ideas")
            RecPhase.TOO_SHORT -> Choice(
                "That was too short", "Hold on a little longer before tapping stop.",
                "Record again" to onRecordAgain, "Type instead" to onTypeInstead, onCancel,
            )
            RecPhase.DENIED -> Choice(
                "Microphone access is off", "Voice ideas need the microphone. You can turn it on in Settings, or type your idea.",
                "Open Settings" to onOpenSettings, "Type instead" to onTypeInstead, onCancel,
            )
            RecPhase.ERROR -> Choice(
                "Couldn't start the microphone", "Another app may be using it. Try again, or type your idea.",
                "Try again" to onRecordAgain, "Type instead" to onTypeInstead, onCancel,
            )
            RecPhase.TYPING -> Typing(onSaveText, onCancel)
        }
    }
}

@Composable
private fun Recording(ui: RecorderUiState, onStop: () -> Unit, onCancel: () -> Unit, onTypeInstead: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val dot by pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dot")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).alpha(dot).clip(CircleShape).background(Color(0xFFE5383B)))
            Spacer(Modifier.width(8.dp))
            Text("Recording idea", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Text(IdeaLists.duration(ui.elapsedMs), fontSize = 52.sp, fontWeight = FontWeight.Light, letterSpacing = (-1).sp)
        Spacer(Modifier.height(12.dp))
        LevelMeter(ui.levels)
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundTonalButton("Discard", onCancel) { Icon(Icons.Filled.Close, null, Modifier.size(22.dp)) }
            // Big stop = save.
            Box(
                Modifier.size(78.dp).shadow(14.dp, CircleShape, ambientColor = Color(0xFFE5383B), spotColor = Color(0xFFE5383B))
                    .clip(CircleShape).background(Color(0xFFE5383B)).clickable(onClick = onStop),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Stop, "Stop and save", tint = Color.White, modifier = Modifier.size(34.dp)) }
            RoundTonalButton("Type", onTypeInstead) { Text("Aa", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        }
        Spacer(Modifier.height(12.dp))
        Text("Tap stop to save. Saved to Ideas in the app.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LevelMeter(levels: List<Float>) {
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        levels.forEach { l ->
            Box(
                Modifier.weight(1f).height((6 + 42 * l).dp).clip(RoundedCornerShape(2.dp))
                    .background(accent.copy(alpha = 0.35f + 0.65f * l))
            )
        }
    }
}

@Composable
private fun RoundTonalButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(Calm.fill(strong = true)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { content() }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Message(text: String, done: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (done) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Choice(title: String, body: String, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(body, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(secondary.first, primary = false, enabled = true, modifier = Modifier.weight(1f), onClick = secondary.second)
            PillButton(primary.first, primary = true, enabled = true, modifier = Modifier.weight(1f), onClick = primary.second)
        }
        Spacer(Modifier.height(4.dp))
        Text("Close", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClose).padding(12.dp))
    }
}

@Composable
private fun Typing(onSave: (String) -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Lightbulb, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("New idea", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 110.dp).clip(RoundedCornerShape(22.dp)).background(Calm.fill(strong = true)).padding(16.dp)) {
            if (text.isEmpty()) Text("What's the idea?", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            BasicTextField(
                value = text, onValueChange = { text = it },
                textStyle = TextStyle(fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Cancel", primary = false, enabled = true, modifier = Modifier.weight(1f), onClick = onCancel)
            PillButton("Save idea", primary = true, enabled = text.isNotBlank(), modifier = Modifier.weight(1f)) { onSave(text) }
        }
    }
}

