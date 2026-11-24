package com.todowidget.ui.theme

import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/*
 * Liquid Glass for Compose.
 *
 * How it works:
 *  1. The content layer is recorded into a GraphicsLayer ([liquidBackdropSource]).
 *  2. Each glass control draws that layer, shifted to its own position, through
 *     blur (small) → lens refraction (AGSL shader, Android 13+) → vibrancy (saturation),
 *     clipped to its rounded shape.
 *  3. On top: a light tint, a specular rim (bright where light comes from, top-left;
 *     faint on the opposite edge) and a soft inner glow.
 * The refraction maths (rounded-rect signed distance field, a circular bevel profile,
 * sampling inward along the edge normal) follows the approach of Kyant's Apache-2.0
 * "Backdrop" library (github.com/Kyant0/AndroidLiquidGlass), written fresh here so it
 * works with this project's Compose version.
 *
 * Older Android: below 12 there's no blur → stronger tint; below 13 no refraction.
 */

/** The content that glass controls refract. */
@Stable
class LiquidBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var coordinates: LayoutCoordinates? by mutableStateOf(null)
}

@Composable
fun rememberLiquidBackdrop(): LiquidBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidBackdrop(layer) }
}

/** Put on the content container. Glass controls must be siblings drawn on top of it, never inside it. */
fun Modifier.liquidBackdropSource(backdrop: LiquidBackdrop): Modifier =
    this
        .onGloballyPositioned { backdrop.coordinates = it }
        .drawWithContent {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.layer)
        }

/** Visual knobs; the defaults match Apple's "regular" Liquid Glass fairly closely. */
data class LiquidStyle(
    val tint: Color,
    val blur: Dp = 2.dp,
    val refractionHeight: Dp = 16.dp,
    val refractionAmount: Dp = 26.dp,
    val saturation: Float = 1.6f,
    val rim: Dp = 1.4.dp,
    val rimAlpha: Float = 0.9f,
    val glowAlpha: Float = 0.22f,
)

@Composable
fun liquidStyle(tint: Color? = null, strong: Boolean = false): LiquidStyle {
    val dark = isSystemInDarkTheme()
    val base = tint ?: if (dark) Color(0xFF1A1820).copy(alpha = if (strong) 0.55f else 0.30f)
    else Color.White.copy(alpha = if (strong) 0.55f else 0.22f)
    return LiquidStyle(
        tint = base,
        rimAlpha = if (dark) 0.55f else 0.95f,
        glowAlpha = if (dark) 0.10f else 0.25f,
    )
}

/**
 * Draws a Liquid Glass surface behind this element's content.
 * [cornerRadius] larger than half the height gives a capsule.
 */
fun Modifier.liquidGlass(
    backdrop: LiquidBackdrop,
    cornerRadius: Dp,
    style: LiquidStyle,
): Modifier = composed {
    val effectLayer = rememberGraphicsLayer()
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val lens = remember { LensCache() }
    this
        .onGloballyPositioned { coords = it }
        .drawBehind {
            val r = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
            val path = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r))) }

            // 1–2: the refracted backdrop
            var drewBackdrop = false
            val src = backdrop.coordinates
            val me = coords
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && src != null && me != null && src.isAttached && me.isAttached) {
                val offset = runCatching { src.localPositionOf(me, Offset.Zero) }.getOrNull()
                if (offset != null) {
                    effectLayer.record(IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))) {
                        translate(-offset.x, -offset.y) { drawLayer(backdrop.layer) }
                    }
                    effectLayer.renderEffect = lens.effect(this, size.width, size.height, r, style)
                    clipPath(path) { drawLayer(effectLayer) }
                    drewBackdrop = true
                }
            }

            // 3: tint (stronger when there is no blur, so text stays readable)
            drawPath(path, if (drewBackdrop) style.tint else style.tint.copy(alpha = (style.tint.alpha + 0.35f).coerceAtMost(0.92f)))
            drawSpecular(path, r, style)
        }
}

/** Specular rim + inner glow, light from the top-left. */
private fun DrawScope.drawSpecular(path: Path, r: Float, style: LiquidStyle) {
    val rimPx = style.rim.toPx()
    clipPath(path) {
        // Inner glow: a wide, blurred stroke just inside the edge.
        drawIntoCanvas { canvas ->
            val glow = Paint().apply {
                this.style = PaintingStyle.Stroke
                strokeWidth = 10.dp.toPx()
                color = Color.White.copy(alpha = style.glowAlpha)
            }
            glow.asFrameworkPaint().maskFilter = BlurMaskFilter(8.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
            canvas.drawPath(path, glow)
        }
        // Rim: bright top-left, dims along the sides, comes back faintly bottom-right.
        val rim = Brush.linearGradient(
            0f to Color.White.copy(alpha = style.rimAlpha),
            0.35f to Color.White.copy(alpha = style.rimAlpha * 0.25f),
            0.65f to Color.White.copy(alpha = style.rimAlpha * 0.12f),
            1f to Color.White.copy(alpha = style.rimAlpha * 0.55f),
            start = Offset.Zero,
            end = Offset(size.width, size.height.coerceAtLeast(r * 2)),
        )
        drawPath(path, rim, style = Stroke(width = rimPx * 2))
    }
}

@Volatile private var lensUnavailable = false

/** Caches the RenderEffect chain; rebuilt only when the size or style changes. */
private class LensCache {
    private var key: List<Any>? = null
    private var effect: androidx.compose.ui.graphics.RenderEffect? = null
    private var shader: Any? = null // RuntimeShader on 33+

    fun effect(d: DrawScope, w: Float, h: Float, r: Float, s: LiquidStyle): androidx.compose.ui.graphics.RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val k = listOf(w, h, r, s)
        if (k == key) return effect
        key = k
        effect = with(d) { build(w, h, r, s.blur.toPx(), s.refractionHeight.toPx(), s.refractionAmount.toPx(), s.saturation) }
        return effect
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun build(w: Float, h: Float, r: Float, blur: Float, rh: Float, ra: Float, sat: Float): androidx.compose.ui.graphics.RenderEffect {
        val vibrancy = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(sat) }))
        var e: RenderEffect = if (blur > 0.5f) RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP) else vibrancy
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !lensUnavailable) {
            // If the GPU driver ever rejects the shader, keep blur-only glass instead of crashing.
            runCatching {
                val sh = (shader as? RuntimeShader) ?: RuntimeShader(LENS_SHADER).also { shader = it }
                sh.setFloatUniform("size", w, h)
                sh.setFloatUniform("radius", r)
                sh.setFloatUniform("refractionHeight", rh.coerceAtMost(minOf(w, h) / 2f))
                sh.setFloatUniform("refractionAmount", -ra)
                RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(sh, "content"), e)
            }.onSuccess { e = it }.onFailure { lensUnavailable = true }
        }
        if (blur > 0.5f) e = RenderEffect.createChainEffect(vibrancy, e)
        return e.asComposeRenderEffect()
    }
}

/** Edge refraction: near the rim, sample the backdrop further inward, like light bending through a bevel. */
private const val LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float refractionHeight;
uniform float refractionAmount;

float sdRoundRect(float2 p, float2 h, float r) {
    float2 q = abs(p) - (h - float2(r));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 normalRoundRect(float2 p, float2 h, float r) {
    float2 q = abs(p) - (h - float2(r));
    if (q.x >= 0.0 || q.y >= 0.0) {
        return sign(p) * normalize(max(q, 0.0) + 1e-4);
    }
    float gx = step(q.y, q.x);
    return sign(p) * float2(gx, 1.0 - gx);
}

half4 main(float2 coord) {
    float2 h = size * 0.5;
    float2 p = coord - h;
    float sd = sdRoundRect(p, h, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);
    float x = 1.0 - (-sd / refractionHeight);
    float bevel = 1.0 - sqrt(max(1.0 - x * x, 0.0));
    float2 n = normalize(normalRoundRect(p, h, min(radius * 1.5, min(h.x, h.y))) + 0.25 * normalize(p + 1e-4));
    return content.eval(coord + bevel * refractionAmount * n);
}
"""
