package com.todowidget.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Liquid Glass layering, as Apple describes it:
 *  - content layer (lists, cards): solid, readable, scrolls UNDER the controls;
 *  - control layer (tab bar, buttons, sheets): Liquid Glass that refracts the content.
 * Glass never sits on glass, except the moving selection "droplet".
 */
val LocalLiquidBackdrop = staticCompositionLocalOf<LiquidBackdrop?> { null }

object Glass {
    /** Solid content card colour. */
    @Composable fun card(): Color =
        if (isSystemInDarkTheme()) Color(0xFF1E1C25).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.96f)

    /** Translucent fills used inside sheets (which have a real blurred backdrop). */
    @Composable fun fill(strong: Boolean = false): Color =
        if (isSystemInDarkTheme()) Color.White.copy(alpha = if (strong) 0.14f else 0.08f)
        else Color.White.copy(alpha = if (strong) 0.92f else 0.60f)

    /** Specular rim: bright top-left, faint bottom-right. */
    @Composable fun border(): Brush {
        val a = if (isSystemInDarkTheme()) 0.5f else 0.95f
        return Brush.linearGradient(
            0f to Color.White.copy(alpha = a),
            0.4f to Color.White.copy(alpha = a * 0.2f),
            0.7f to Color.White.copy(alpha = a * 0.1f),
            1f to Color.White.copy(alpha = a * 0.55f),
        )
    }

    @Composable fun selected(): Color =
        if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.18f) else Color.White

    @Composable fun divider(): Color =
        if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)
}

/** Solid content card (content layer). */
@Composable
fun Modifier.contentCard(shape: Shape = RoundedCornerShape(26.dp)): Modifier =
    this
        .shadow(1.dp, shape, ambientColor = Color.Black.copy(0.08f), spotColor = Color.Black.copy(0.08f))
        .clip(shape)
        .background(Glass.card())

/** Colourful backdrop: soft blobs from the Material You palette, so the glass has something to bend. */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val base = if (dark) Color(0xFF0E0C14) else Color(0xFFF2EFF7)
    val a = if (dark) 0.45f else 0.60f
    val blobs = listOf(
        Triple(Offset(0.0f, 0.0f), 0.60f, Color(0xFFFF9A62).copy(alpha = a)),
        Triple(Offset(1.0f, 0.25f), 0.55f, scheme.primary.copy(alpha = a)),
        Triple(Offset(0.3f, 1.0f), 0.65f, Color(0xFFC04FD8).copy(alpha = a * 0.85f)),
        Triple(Offset(0.95f, 0.85f), 0.45f, Color(0xFF18C2B0).copy(alpha = a * 0.7f)),
    )
    Box(modifier.fillMaxSize().background(base)) {
        Canvas(Modifier.fillMaxSize()) {
            blobs.forEach { (pos, radius, color) ->
                val center = Offset(size.width * pos.x, size.height * pos.y)
                val r = size.minDimension * radius
                drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, r), r, center)
            }
        }
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) { content() }
    }
}

/** Round Liquid Glass button (control layer). */
@Composable
fun LiquidIconButton(icon: ImageVector, contentDescription: String, size: Dp = 46.dp, tint: Color? = null, iconTint: Color? = null, onClick: () -> Unit) {
    val backdrop = LocalLiquidBackdrop.current
    val shape = RoundedCornerShape(size / 2)
    Box(
        Modifier
            .size(size)
            .shadow(10.dp, shape, ambientColor = Color.Black.copy(0.25f), spotColor = Color.Black.copy(0.25f))
            .then(if (backdrop != null) Modifier.liquidGlass(backdrop, size / 2, liquidStyle(tint)) else Modifier.background(Glass.fill(true), shape))
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = iconTint ?: MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(size * 0.45f))
    }
}

class LiquidTab(val label: String, val icon: ImageVector, val badge: Int = 0)

/**
 * Floating capsule tab bar. The selected tab sits in a glass "droplet" that slides with a
 * spring and stretches with its speed, then settles back into a round lens.
 */
@Composable
fun LiquidTabBar(tabs: List<LiquidTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val backdrop = LocalLiquidBackdrop.current
    val shape = RoundedCornerShape(32.dp)
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier
            .height(64.dp)
            .shadow(16.dp, shape, ambientColor = Color.Black.copy(0.28f), spotColor = Color.Black.copy(0.28f))
            .then(if (backdrop != null) Modifier.liquidGlass(backdrop, 32.dp, liquidStyle()) else Modifier.background(Glass.fill(true), shape))
            .padding(5.dp)
    ) {
        val segment = maxWidth / tabs.size
        val segPx = with(density) { segment.toPx() }
        val x = remember { Animatable(selected * segPx) }
        LaunchedEffect(selected, segPx) {
            x.animateTo(selected * segPx, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow))
        }
        // Stretch along the direction of travel, squash across it (keeps "volume").
        val stretch = (abs(x.velocity) / 4000f).coerceAtMost(0.35f)
        Box(
            Modifier
                .offset { IntOffset(x.value.roundToInt(), 0) }
                .width(segment)
                .fillMaxHeight()
                .graphicsLayer { scaleX = 1f + stretch; scaleY = 1f - stretch * 0.45f }
                .then(
                    if (backdrop != null) Modifier.liquidGlass(backdrop, 27.dp, liquidStyle(strong = true).copy(refractionAmount = 34.dp))
                    else Modifier.background(Glass.selected(), RoundedCornerShape(27.dp))
                )
        )
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, tab ->
                val sel = i == selected
                val color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(27.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                        if (tab.badge > 0) {
                            Text(
                                tab.badge.toString(),
                                fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-5).dp)
                                    .clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(tab.label, fontSize = 10.sp, maxLines = 1, color = color,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Specular rim for surfaces drawn without the refraction pipeline (e.g. the sheet). */
@Composable
fun Modifier.specularRim(shape: Shape, width: Dp = 1.2.dp): Modifier = this.border(width, Glass.border(), shape)
