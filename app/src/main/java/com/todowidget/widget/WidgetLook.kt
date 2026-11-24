package com.todowidget.widget

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.VisibleForTesting
import com.todowidget.R

/**
 * Colours and backgrounds for one render. Liquid and Frosted adapt to the WALLPAPER (like iOS):
 * white ink on dark wallpapers, dark ink on light ones. Solid follows the system dark mode.
 */
class WidgetLook(
    val background: Int,
    /** true = light (white) ink on a dark backdrop. */
    val lightInk: Boolean,
    val ink: Int,
    val inkDim: Int,
    val divider: Int,
    val warn: Int,
    /** Selected tab / pager button capsule; 0 = none. */
    val lens: Int,
    /** Tab track background. */
    val track: Int,
    /** Background behind the rows; 0 for glass (no glass on glass). */
    val listBg: Int,
    /** Ring colours: none, low, medium, high. */
    val priority: IntArray,
) {
    val chipSoonText = 0xFF4A2600.toInt()
    val chipOverdueText = 0xFF5C0D07.toInt()

    companion object {
        /** Tests can pin the wallpaper brightness (layoutlib has no wallpaper). */
        @VisibleForTesting
        var wallpaperOverride: Boolean? = null

        private val PRIORITY_ON_LIGHT = intArrayOf(0xFF7A7684.toInt(), 0xFF2F6FDE.toInt(), 0xFFB7791F.toInt(), 0xFFD9480F.toInt())
        private val PRIORITY_ON_DARK = intArrayOf(0xFFE6E1EE.toInt(), 0xFFA9C6FF.toInt(), 0xFFFFD66B.toInt(), 0xFFFFB38A.toInt())

        fun resolve(context: Context, style: WidgetStyle): WidgetLook {
            val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val darkBackdrop = when (style) {
                WidgetStyle.SOLID -> systemDark
                else -> wallpaperIsLight(context)?.not() ?: systemDark
            }
            val bg = when (style) {
                WidgetStyle.GLASS -> if (darkBackdrop) R.drawable.wg_liquid_on_dark else R.drawable.wg_liquid_on_light
                WidgetStyle.FROSTED -> if (darkBackdrop) R.drawable.wg_frost_on_dark else R.drawable.wg_frost_on_light
                WidgetStyle.SOLID -> R.drawable.wg_bg_solid
            }
            val lens = if (style == WidgetStyle.SOLID) R.drawable.wg_seg_sel
            else if (darkBackdrop) R.drawable.wg_lens_on_dark else R.drawable.wg_lens_on_light
            return if (darkBackdrop) WidgetLook(
                background = bg, lightInk = true,
                ink = 0xFFFFFFFF.toInt(), inkDim = 0xD9FFFFFF.toInt(), divider = 0x2EFFFFFF,
                warn = 0xFFFFC2BC.toInt(), lens = lens,
                track = if (style == WidgetStyle.SOLID) R.drawable.wg_seg else R.drawable.wg_seg_liquid,
                listBg = if (style == WidgetStyle.SOLID) R.drawable.wg_card else 0,
                priority = PRIORITY_ON_DARK,
            ) else WidgetLook(
                background = bg, lightInk = false,
                ink = 0xFF1C1B20.toInt(), inkDim = 0xFF46424E.toInt(), divider = 0x1A000000,
                warn = 0xFFB3261E.toInt(), lens = lens,
                track = if (style == WidgetStyle.SOLID) R.drawable.wg_seg else R.drawable.wg_seg_liquid,
                listBg = if (style == WidgetStyle.SOLID) R.drawable.wg_card else 0,
                priority = PRIORITY_ON_LIGHT,
            )
        }

        /** true = light wallpaper (wants dark text), null = unknown. */
        fun wallpaperIsLight(context: Context): Boolean? {
            wallpaperOverride?.let { return it }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
            return try {
                val colors = WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
                } else {
                    val c = colors.primaryColor.toArgb()
                    val r = (c shr 16 and 0xFF) / 255f; val g = (c shr 8 and 0xFF) / 255f; val b = (c and 0xFF) / 255f
                    0.2126f * r + 0.7152f * g + 0.0722f * b > 0.6f
                }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
