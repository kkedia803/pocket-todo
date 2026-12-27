package io.github.kkedia803.pockettodo.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.kkedia803.pockettodo.ui.theme.Look

/** While a dark header sits under the status bar, its icons must be light. */
@Composable
internal fun LightStatusIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (bars != null && before != null) bars.isAppearanceLightStatusBars = before }
    }
}

/** The dark card at the top of every screen, running under the status bar. */
@Composable
internal fun HeaderCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    LightStatusIcons()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
            .background(Look.header()).statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        content = content,
    )
}

@Composable
internal fun Headline(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp,
        color = Color.White, modifier = modifier)
}

/** A round button on the dark header. */
@Composable
internal fun HeaderButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Look.Deep).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(22.dp), tint = Color.White) }
}

/** A rounded white (or dark) card holding a group of related things. */
@Composable
internal fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Look.card()),
        content = content,
    )
}

@Composable
internal fun GroupLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 26.dp, top = 14.dp, bottom = 2.dp))
}

/** The round icon that leads a settings row. */
@Composable
internal fun RowIcon(icon: ImageVector, background: Color = Look.Mint, tint: Color = Look.OnMint) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, Modifier.size(22.dp), tint = tint)
    }
}

/** A pill-shaped choice; the chosen one is filled. */
@Composable
internal fun Pill(label: String, selected: Boolean, modifier: Modifier = Modifier, selectedColor: Color, selectedContent: Color, color: Color, content: Color, onClick: () -> Unit) {
    Box(
        modifier.clip(CircleShape).background(if (selected) selectedColor else color).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (selected) selectedContent else content) }
}
