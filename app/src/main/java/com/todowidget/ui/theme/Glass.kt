package com.todowidget.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * "Liquid glass" building blocks: translucent fill, a light hairline border that fades towards the
 * bottom (the edge catching light), a soft coloured shadow, over a colourful blurred backdrop.
 */
object Glass {
    @Composable fun fill(strong: Boolean = false): Color =
        if (isSystemInDarkTheme()) Color.White.copy(alpha = if (strong) 0.12f else 0.07f)
        else Color.White.copy(alpha = if (strong) 0.80f else 0.55f)

    @Composable fun border(): Brush =
        if (isSystemInDarkTheme()) Brush.verticalGradient(listOf(Color.White.copy(0.20f), Color.White.copy(0.04f)))
        else Brush.verticalGradient(listOf(Color.White.copy(0.95f), Color.White.copy(0.35f)))

    @Composable fun selected(): Color =
        if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.95f)

    @Composable fun divider(): Color =
        if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)

    @Composable fun shadowColor(): Color =
        if (isSystemInDarkTheme()) Color.Black.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
}

/** Applies the glass look to any container. */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp), strong: Boolean = false, elevation: Dp = 10.dp): Modifier {
    val shadow = Glass.shadowColor()
    return this
        .shadow(elevation, shape, clip = false, ambientColor = shadow, spotColor = shadow)
        .clip(shape)
        .background(Glass.fill(strong))
        .border(1.dp, Glass.border(), shape)
}

/** Full-screen colourful backdrop (soft colour blobs from the Material You palette) that the glass sits on. */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val base = if (dark) Color(0xFF0E0C14) else Color(0xFFF4F1FA)
    val a = if (dark) 0.38f else 0.50f
    val blobs = listOf(
        Triple(Offset(0.10f, 0.04f), 0.55f, scheme.primary.copy(alpha = a)),
        Triple(Offset(0.98f, 0.22f), 0.50f, (if (dark) scheme.tertiary else Color(0xFFFF96BE)).copy(alpha = a * 0.9f)),
        Triple(Offset(0.70f, 0.78f), 0.60f, (if (dark) scheme.secondary else Color(0xFF78C8FF)).copy(alpha = a * 0.85f)),
    )
    Box(modifier.fillMaxSize().background(base)) {
        Canvas(Modifier.fillMaxSize()) {
            blobs.forEach { (pos, radius, color) ->
                val center = Offset(size.width * pos.x, size.height * pos.y)
                val r = size.minDimension * radius
                drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, r), r, center)
            }
        }
        // No Surface underneath, so set the default text/icon colour for both themes here.
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) { content() }
    }
}

/** Segmented control with a sliding glass "thumb". */
@Composable
fun GlassSegmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, badge: Int? = null) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .glass(RoundedCornerShape(16.dp), elevation = 6.dp)
            .padding(4.dp)
    ) {
        val segment = maxWidth / labels.size
        val offset by animateDpAsState(segment * selected, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "thumb")
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .fillMaxHeight()
                .shadow(4.dp, RoundedCornerShape(12.dp), ambientColor = Glass.shadowColor(), spotColor = Glass.shadowColor())
                .clip(RoundedCornerShape(12.dp))
                .background(Glass.selected())
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                val sel = i == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (i == 0 && badge != null && badge > 0) "$label · $badge" else label,
                        fontSize = 13.sp,
                        maxLines = 1,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).glass(CircleShape, elevation = 6.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
    }
}
