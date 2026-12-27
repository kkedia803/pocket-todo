package io.github.kkedia803.pockettodo.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.unit.Dp
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.material3.Typography

private val Brand = Color(0xFF0F6B5C)

/**
 * The calm look: white surfaces, one teal accent, neutral text,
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

private val Light = lightColorScheme(
    primary = Brand, onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBE3), onPrimaryContainer = Color(0xFF0B3B31),
    secondary = Color(0xFF3F6258), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2F1ED), onSecondaryContainer = Color(0xFF0B3B31),
    background = Color.White, onBackground = Color(0xFF16201D),
    surface = Color.White, onSurface = Color(0xFF16201D),
    surfaceVariant = Color(0xFFEFF3F2), onSurfaceVariant = Color(0xFF52605B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF4F7F6), surfaceContainerHigh = Color(0xFFEFF3F2),
    surfaceContainerHighest = Color(0xFFE7EDEB),
    outline = Color(0xFF72807B), outlineVariant = Color(0xFFDCE3E1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7CC4B2), onPrimary = Color(0xFF06241E),
    primaryContainer = Color(0xFF0F4D42), onPrimaryContainer = Color(0xFFCDEBE3),
    secondary = Color(0xFFB0CCC4), onSecondary = Color(0xFF1B3530),
    secondaryContainer = Color(0xFF1F3A33), onSecondaryContainer = Color(0xFFCDEBE3),
    background = Color(0xFF121917), onBackground = Color(0xFFE6F2EF),
    surface = Color(0xFF121917), onSurface = Color(0xFFE6F2EF),
    surfaceVariant = Color(0xFF222E2B), onSurfaceVariant = Color(0xFFB9C7C3),
    surfaceContainerLowest = Color(0xFF0D1311), surfaceContainerLow = Color(0xFF182220),
    surfaceContainer = Color(0xFF1C2724), surfaceContainerHigh = Color(0xFF222E2B),
    surfaceContainerHighest = Color(0xFF2B3835),
    outline = Color(0xFF84938E), outlineVariant = Color(0xFF34423E),
)

/** The design's typeface (SIL Open Font License, see assets/licences). */
val Figtree = FontFamily(
    Font(R.font.figtree_400, FontWeight.Normal),
    Font(R.font.figtree_500, FontWeight.Medium),
    Font(R.font.figtree_600, FontWeight.SemiBold),
    Font(R.font.figtree_700, FontWeight.Bold),
    Font(R.font.figtree_800, FontWeight.ExtraBold),
)

private fun Typography.inFigtree() = copy(
    displayLarge = displayLarge.copy(fontFamily = Figtree), displayMedium = displayMedium.copy(fontFamily = Figtree),
    displaySmall = displaySmall.copy(fontFamily = Figtree), headlineLarge = headlineLarge.copy(fontFamily = Figtree),
    headlineMedium = headlineMedium.copy(fontFamily = Figtree), headlineSmall = headlineSmall.copy(fontFamily = Figtree),
    titleLarge = titleLarge.copy(fontFamily = Figtree), titleMedium = titleMedium.copy(fontFamily = Figtree),
    titleSmall = titleSmall.copy(fontFamily = Figtree), bodyLarge = bodyLarge.copy(fontFamily = Figtree),
    bodyMedium = bodyMedium.copy(fontFamily = Figtree), bodySmall = bodySmall.copy(fontFamily = Figtree),
    labelLarge = labelLarge.copy(fontFamily = Figtree), labelMedium = labelMedium.copy(fontFamily = Figtree),
    labelSmall = labelSmall.copy(fontFamily = Figtree),
)

/** Fixed colours of the design: the dark header and the coloured rows look the same in both themes. */
object Look {
    val Ink = Color(0xFF121917)
    val Deep = Color(0xFF26332F)
    val Mist = Color(0xFFB9C7C3)
    val Coral = Color(0xFFF08A5D)
    val OnCoral = Color(0xFF2A1206)
    val Sun = Color(0xFFF4C95D)
    val OnSun = Color(0xFF2E2200)
    val Mint = Color(0xFFCDEBE3)
    val OnMint = Color(0xFF0B3B31)
    val Teal = Color(0xFF0F6B5C)
    val Sea = Color(0xFF7CC4B2)

    /** The page behind the cards. */
    @Composable fun page(): Color = if (isSystemInDarkTheme()) Color(0xFF121917) else Color(0xFFF4F7F6)

    @Composable fun card(): Color = if (isSystemInDarkTheme()) Color(0xFF1C2724) else Color.White

    /** The header card. Lifted a little in the dark theme so it stands off the page. */
    @Composable fun header(): Color = if (isSystemInDarkTheme()) Color(0xFF1C2724) else Ink

    @Composable fun warning(): Color = if (isSystemInDarkTheme()) Color(0xFF3D3010) else Color(0xFFFDF0C8)
    @Composable fun onWarning(): Color = if (isSystemInDarkTheme()) Color(0xFFFFE09A) else OnSun
}

@Composable
fun TodoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Typography().inFigtree(), content = content)
}
