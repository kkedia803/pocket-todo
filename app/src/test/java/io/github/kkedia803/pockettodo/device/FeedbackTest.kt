package io.github.kkedia803.pockettodo.device

import android.content.Intent
import io.github.kkedia803.pockettodo.BuildConfig
import io.github.kkedia803.pockettodo.ui.FEEDBACK_EMAIL
import io.github.kkedia803.pockettodo.ui.PRIVACY_URL
import io.github.kkedia803.pockettodo.ui.openPrivacyPolicy
import io.github.kkedia803.pockettodo.ui.emailFeedback
import io.github.kkedia803.pockettodo.ui.sendFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedbackTest {
    @get:Rule val fresh = FreshApp()

    @Test fun opensAPrefilledGitHubIssueInTheBrowser() {
        sendFeedback(app)
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("github.com", intent.data?.host)
        assertEquals("/kkedia803/pocket-todo/issues/new", intent.data?.path)
        assertTrue(intent.data?.getQueryParameter("body").orEmpty().contains(BuildConfig.VERSION_NAME))
    }

    @Test fun opensThePrivacyPolicy() {
        openPrivacyPolicy(app)
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(PRIVACY_URL, intent.dataString)
    }

    @Test fun opensAnEmailDraft() {
        emailFeedback(app)
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertTrue(intent.dataString.orEmpty().startsWith("mailto:$FEEDBACK_EMAIL?subject="))
        assertTrue(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().contains(BuildConfig.VERSION_NAME))
    }
}
