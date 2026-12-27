package io.github.kkedia803.pockettodo.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import io.github.kkedia803.pockettodo.ui.theme.AppIcons

/** Remembers that the welcome screen has been answered. */
object Welcome {
    private const val PREFS = "welcome"
    fun seen(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("seen", false)
    fun markSeen(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("seen", true).apply()
}

private val Ink = Color(0xFF121917)
private val Mist = Color(0xFFB9C7C3)
private val Coral = Color(0xFFF08A5D)

/** First launch: asks for the two permissions that need a yes. Both are optional. */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    // Before Android 13 notifications need no permission.
    var reminders by rememberSaveable {
        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS))
    }
    var microphone by rememberSaveable { mutableStateOf(granted(Manifest.permission.RECORD_AUDIO)) }
    var answered by rememberSaveable { mutableStateOf(false) }
    val askReminders = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { reminders = it; answered = true }
    val askMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { microphone = it; answered = true }

    // The screen is dark in both themes, so the system bar icons must be light while it shows.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = bars?.let { it.isAppearanceLightStatusBars to it.isAppearanceLightNavigationBars }
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            if (bars != null && before != null) {
                bars.isAppearanceLightStatusBars = before.first
                bars.isAppearanceLightNavigationBars = before.second
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Ink).systemBarsPadding()) {
        Pills(Modifier.weight(1f).fillMaxWidth())
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 28.dp, end = 28.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val ready = answered || microphone
            Text(if (ready) "Ready when\nyou are." else "Your day,\noff your mind.",
                fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp, color = Color.White)
            Text("Allow these so reminders reach you and you can speak ideas. Both are optional.",
                fontSize = 15.sp, lineHeight = 22.sp, color = Mist, modifier = Modifier.padding(bottom = 6.dp))
            PermissionButton("Allow reminders", "Reminders allowed", Icons.Filled.Notifications, reminders, Color.White, Ink) {
                askReminders.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            PermissionButton("Allow microphone", "Microphone allowed", AppIcons.Mic, microphone, Color.Black, Color.White) {
                askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
            }
            if (ready) {
                BigButton(Coral, onClick = onDone) { Text("Get started", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2A1206)) }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text("Rather not now?", fontSize = 14.sp, color = Mist)
                    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onDone).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text("Skip", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF9A27B))
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionButton(ask: String, done: String, icon: ImageVector, granted: Boolean, background: Color, content: Color, onClick: () -> Unit) {
    val bg = if (granted) Color(0xFFCDEBE3) else background
    val fg = if (granted) Color(0xFF0B3B31) else content
    BigButton(bg, enabled = !granted, onClick = onClick) {
        Icon(if (granted) Icons.Filled.Check else icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(if (granted) done else ask, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

@Composable
private fun BigButton(background: Color, enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(shape).background(background).border(1.dp, Color(0xFF3A4743), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** Decoration: everyday tasks as tumbling pills, drawn on a fixed canvas and shrunk to fit. */
@Composable
private fun Pills(modifier: Modifier) {
    BoxWithConstraints(modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        val fit = minOf(maxWidth / 390.dp, maxHeight / 390.dp, 1f)
        Box(Modifier.requiredSize(390.dp, 390.dp).scale(fit)) {
            Row(
                Modifier.offset(112.dp, 30.dp).rotate(8f).clip(CircleShape).background(Color.White).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF0F6B5C)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text("Pocket Todo", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Pill("Groceries", 24, 144, -14f, 146, Coral, Color(0xFF2A1206))
            Pill("Call mum", 190, 176, 13f, 150, Color(0xFFCDEBE3), Color(0xFF0B3B31))
            Pill("Pay bills", 26, 216, 0f, 136, Color(0xFFF4C95D), Color(0xFF2E2200))
            Pill("Gym", 30, 282, 0f, 112, Color(0xFF2F8F7C), Color.White)
            Pill("Ideas", 154, 282, 0f, 84, Color(0xFF26332F), Color(0xFFE6F2EF))
            Pill("Read 20 pages", 226, 264, -7f, 152, Color(0xFF7CC4B2), Color(0xFF06241E))
        }
    }
}

@Composable
private fun Pill(text: String, x: Int, y: Int, tilt: Float, width: Int, background: Color, content: Color) {
    Box(
        Modifier.offset(x.dp, y.dp).rotate(tilt).size(width.dp, 56.dp).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = content) }
}
