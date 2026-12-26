package io.github.kkedia803.pockettodo.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import io.github.kkedia803.pockettodo.BuildConfig

private const val NEW_ISSUE = "https://github.com/kkedia803/pocket-todo/issues/new"

/**
 * Opens a new GitHub issue in the browser, so the app itself needs no internet permission.
 * Only the versions and phone model are filled in; nothing is sent until the person submits it.
 */
internal fun sendFeedback(context: Context) {
    val body = """
        What happened, or what would you like?


        ---
        Pocket Todo ${BuildConfig.VERSION_NAME}
        Android ${Build.VERSION.RELEASE}
        ${Build.MANUFACTURER} ${Build.MODEL}
    """.trimIndent()
    val uri = Uri.parse(NEW_ISSUE).buildUpon().appendQueryParameter("body", body).build()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No browser found. Visit github.com/kkedia803/pocket-todo/issues", Toast.LENGTH_LONG).show()
    }
}
