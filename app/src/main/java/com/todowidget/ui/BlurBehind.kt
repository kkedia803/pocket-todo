package com.todowidget.ui

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/** Blurs whatever is behind this window (the home screen). Returns false where unsupported. */
fun Activity.enableBlurBehind(radiusDp: Int = 40): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val wm = getSystemService(WindowManager::class.java)
    if (wm?.isCrossWindowBlurEnabled != true) return false
    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    window.attributes = window.attributes.also { it.blurBehindRadius = (radiusDp * resources.displayMetrics.density).toInt() }
    return true
}
