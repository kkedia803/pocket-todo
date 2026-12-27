package io.github.kkedia803.pockettodo.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import io.github.kkedia803.pockettodo.data.AppSettings

/**
 * Makes the chosen theme the night mode of each screen, so colours, window backgrounds, system bar icons
 * and dialogs all follow it without knowing about the setting. The home screen widget is always dark.
 */
object ThemeChoice {
    /** For Activity.attachBaseContext. */
    fun wrap(base: Context): Context {
        val night = when (AppSettings.theme(base)) {
            AppSettings.Theme.SYSTEM -> return base
            AppSettings.Theme.LIGHT -> Configuration.UI_MODE_NIGHT_NO
            AppSettings.Theme.DARK -> Configuration.UI_MODE_NIGHT_YES
        }
        // Override only the night bits; zero font scale means "leave the phone's".
        val override = Configuration().apply { fontScale = 0f; uiMode = night }
        return base.createConfigurationContext(override)
    }

    /** Android 12+ also draws the starting window itself, so tell the system the choice. */
    fun tellSystem(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val mode = when (AppSettings.theme(context)) {
            AppSettings.Theme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            AppSettings.Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
            AppSettings.Theme.DARK -> UiModeManager.MODE_NIGHT_YES
        }
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode)
    }
}
