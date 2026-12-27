package io.github.kkedia803.pockettodo.screens

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

internal val screenshotClock = Clock.fixed(Instant.parse("2026-12-18T14:00:00Z"), ZoneOffset.UTC)

/** Activity-result launchers (pickers, camera) need a registry; Paparazzi has no Activity, so give them one that never launches. */
@Composable
fun WithRegistry(content: @Composable () -> Unit) {
    val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) = Unit
        }
    }
    val models = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }
    CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner, LocalViewModelStoreOwner provides models) { content() }
}
