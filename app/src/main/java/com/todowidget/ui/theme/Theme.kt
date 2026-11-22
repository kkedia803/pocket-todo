package com.todowidget.ui.theme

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.todowidget.data.Priority

private val Brand = Color(0xFF4F46B8)

/** Day / night priority colours, the same as the widget's. */
private val priorityDay = listOf(Color(0xFF8A8794), Color(0xFF2F6FDE), Color(0xFFB7791F), Color(0xFFD9480F))
private val priorityNight = listOf(Color(0xFF8F8A99), Color(0xFF7FAEFF), Color(0xFFF2C14E), Color(0xFFFF8A5C))

@Composable
fun priorityColor(priority: Int): Color =
    (if (isSystemInDarkTheme()) priorityNight else priorityDay)[priority.coerceIn(0, 3)]

/** The checkbox ring: colour + thickness show priority; filled with a tick when done. */
@Composable
fun PriorityRing(priority: Int, done: Boolean, size: Dp) {
    val ring = priorityColor(priority)
    val fill = MaterialTheme.colorScheme.primary
    val tick = MaterialTheme.colorScheme.onPrimary
    Canvas(Modifier.size(size)) {
        val w = this.size.minDimension
        val stroke = w * when (priority) { Priority.HIGH -> 0.15f; Priority.MEDIUM -> 0.12f; else -> 0.09f }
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
        // Material You: follows the OxygenOS wallpaper palette on Android 12+.
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFFC4BDFF))
        else -> lightColorScheme(primary = Brand)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
