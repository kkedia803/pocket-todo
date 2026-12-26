package io.github.kkedia803.pockettodo.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import io.github.kkedia803.pockettodo.BuildConfig

private const val NEW_ISSUE = "https://github.com/kkedia803/pocket-todo/issues/new"

// TODO: placeholder. Replace with the real feedback address before any release (see docs/RELEASE.md).
internal const val FEEDBACK_EMAIL = "pockettodo-feedback@example.com"

/**
 * Opens a new GitHub issue in the browser, so the app itself needs no internet permission.
 * Only the versions and phone model are filled in; nothing is sent until the person submits it.
 */
internal fun sendFeedback(context: Context) {
    val uri = Uri.parse(NEW_ISSUE).buildUpon().appendQueryParameter("body", feedbackBody()).build()
    open(context, Intent(Intent.ACTION_VIEW, uri), "No browser found. Visit github.com/kkedia803/pocket-todo/issues")
}

/** Opens a draft in the person's email app. They see all of it, and send it themselves. */
internal fun emailFeedback(context: Context) {
    val subject = "Pocket Todo feedback (${BuildConfig.VERSION_NAME})"
    // In the address itself and as extras: email apps differ in which one they read.
    val uri = Uri.parse("mailto:$FEEDBACK_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(feedbackBody())}")
    val intent = Intent(Intent.ACTION_SENDTO, uri)
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, feedbackBody())
    open(context, intent, "No email app found. Write to $FEEDBACK_EMAIL")
}

private fun feedbackBody() = """
    What happened, or what would you like?


    ---
    Pocket Todo ${BuildConfig.VERSION_NAME}
    Android ${Build.VERSION.RELEASE}
    ${Build.MANUFACTURER} ${Build.MODEL}
""".trimIndent()

private fun open(context: Context, intent: Intent, ifNoApp: String) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, ifNoApp, Toast.LENGTH_LONG).show()
    }
}
