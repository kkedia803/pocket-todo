package io.github.kkedia803.pockettodo.ui.theme

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import io.github.kkedia803.pockettodo.data.Priority

private val Brand = Color(0xFF4F46B8)

/**
 * The calm look: standard Material 3 surfaces (wallpaper-themed on Android 12+), neutral text,
 * and colour only where it means something. Priority: red = high, amber = medium, else neutral.
 * Due soon = amber text, overdue / carried over = red text.
 */
object Calm {
    private val ringDay = listOf(Color(0xFF8A8794), Color(0xFF8A8794), Color(0xFFB7791F), Color(0xFFC2410C))
    private val ringNight = listOf(Color(0xFFA39EAD), Color(0xFFA39EAD), Color(0xFFF2C14E), Color(0xFFFFB59A))

    @Composable fun ring(priority: Int): Color =
        (if (isSystemInDarkTheme()) ringNight else ringDay)[priority.coerceIn(0, 3)]

    /** Text colour for "due soon". */
    @Composable fun amber(): Color = if (isSystemInDarkTheme()) Color(0xFFFFD08A) else Color(0xFF8A4B00)

    @Composable fun divider(): Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)

    /** Flat page colour (rows sit directly on it). */
    @Composable fun card(): Color = MaterialTheme.colorScheme.surface

    /** Input and chip backgrounds inside sheets. */
    @Composable fun fill(strong: Boolean = false): Color =
        if (strong) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh

    @Composable fun border(): Brush = SolidColor(MaterialTheme.colorScheme.outlineVariant)

    /** Thumb of a segmented control. */
    @Composable fun selected(): Color = MaterialTheme.colorScheme.surface
}

@Composable
fun priorityColor(priority: Int): Color = Calm.ring(priority)

/** The checkbox ring: colour + thickness show priority; filled with a tick when done. */
@Composable
fun PriorityRing(priority: Int, done: Boolean, size: Dp) {
    val ring = priorityColor(priority)
    val fill = MaterialTheme.colorScheme.primary
    val tick = MaterialTheme.colorScheme.onPrimary
    Canvas(Modifier.size(size)) {
        val w = this.size.minDimension
        val stroke = w * when (priority) { Priority.HIGH -> 0.14f; Priority.MEDIUM -> 0.11f; else -> 0.09f }
        if (done) {
            drawCircle(fill, radius = w / 2)
            val p = Path().apply {
                moveTo(w * 0.28f, w * 0.52f); lineTo(w * 0.44f, w * 0.68f); lineTo(w * 0.73f, w * 0.36f)
            }
            drawPath(p, tick, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawCircle(ring, radius = (w - stroke) / 2, center = Offset(w / 2, w / 2), style = Stroke(stroke))
        }
    }
}

@Composable
fun TodoTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        // Material You: follows the wallpaper palette on Android 12+.
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFFCFBCFF))
        else -> lightColorScheme(primary = Brand)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
