package io.github.kkedia803.pockettodo.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * For saving what someone has just confirmed: [block] starts at once and runs to the end, even if the
 * screen that asked is closed or rebuilt meanwhile.
 */
fun CoroutineScope.launchSave(block: suspend () -> Unit): Job =
    launch(start = CoroutineStart.UNDISPATCHED) { withContext(NonCancellable) { block() } }
