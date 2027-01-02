package io.github.kkedia803.pockettodo.device

import io.github.kkedia803.pockettodo.R
import org.xmlpull.v1.XmlPullParser
import java.io.File
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.notify.ReminderScheduler
import io.github.kkedia803.pockettodo.scheduling.DayChangeReceiver
import io.github.kkedia803.pockettodo.ui.MainActivity
import io.github.kkedia803.pockettodo.ui.Welcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate

/** Exact alarms are something the user allows: the app works without them, asks, and uses them once given. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h2000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExactAlarmTest {
    private val compose = createEmptyComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(FreshApp()).around(compose)

    @Before fun pastTheWelcomeScreen() = Welcome.markSeen(app)

    private val alarms get() = app.getSystemService(AlarmManager::class.java)

    /** The pending reminder alarms. A window of 0 is exact; anything else the system may delay. */
    private fun reminderAlarms() = shadowOf(alarms).scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.component?.className?.endsWith("ReminderReceiver") == true }

    private fun hasExactReminder() = reminderAlarms().any { it.windowLengthMs == 0L }

    private fun addTimedTask() = runBlocking {
        TaskRepository.get(app).add("Call the bank", LocalDate.now().plusDays(1), dueMinutes = 9 * 60)
    }

    @Test fun theAppAsksOnlyForTheExactAlarmPermissionPlayAllows() {
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!.toList()
        assertTrue("android.permission.SCHEDULE_EXACT_ALARM" in asked)
        assertFalse("android.permission.USE_EXACT_ALARM" in asked)
        assertFalse("android.permission.FOREGROUND_SERVICE_DATA_SYNC" in asked)
    }

    @Test fun allowingExactAlarmsReplansTheReminderAsExact() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        addTimedTask()
        assertFalse(hasExactReminder())

        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        app.sendBroadcast(
            Intent(app, DayChangeReceiver::class.java)
                .setAction(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED),
        )
        shadowOf(android.os.Looper.getMainLooper()).idle()

        val until = System.currentTimeMillis() + 5_000
        while (!runCatching { hasExactReminder() }.getOrDefault(false) && System.currentTimeMillis() < until) Thread.sleep(20)
        assertTrue(hasExactReminder())
    }

    @Test fun theHomeScreenOffersExactAlarmsUntilDismissed() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        addTimedTask()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Reminders may arrive late.").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Allow on time").performSemanticsAction(SemanticsActions.OnClick)
            scenario.onActivity {
                assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, shadowOf(it).nextStartedActivity.action)
            }
            compose.onNodeWithContentDescription("Dismiss").performClick()
            compose.onNodeWithText("Reminders may arrive late.").assertDoesNotExist()
        }
        assertTrue(ReminderScheduler.lateHintDismissed(app))
    }

    @Test fun noNoticeWhileNoTaskHasATime() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        runBlocking { TaskRepository.get(app).add("No time", LocalDate.now()) }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("No time").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Reminders may arrive late.").assertDoesNotExist()
        }
    }

    @Test fun settingsKeepsShowingItAfterTheNoticeIsDismissed() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        ReminderScheduler.dismissLateHint(app)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Reminders may arrive late").assertExists()
            compose.onNodeWithText("Reminders").performClick()
            compose.onNodeWithText("Allow alarms and reminders").assertExists()
        }
    }

    @Test fun aReminderIsStillPendingAfterExactAlarmsAreTakenAway() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        addTimedTask()
        // What Android does on removal: it drops the exact alarms and tells nobody.
        reminderAlarms().filter { it.windowLengthMs == 0L }.forEach { alarms.cancel(it.operation!!) }
        assertTrue("nothing left to wake the app", reminderAlarms().isNotEmpty())
    }

    @Test fun theDismissedNoticeStaysOnThisPhone() {
        ReminderScheduler.dismissLateHint(app)
        val holder = File(app.applicationInfo.dataDir, "shared_prefs").listFiles()!!
            .single { "late_hint_dismissed" in it.readText() }.name

        assertTrue("cloud backup of $holder (Android 11 and older)", holder in excluded(R.xml.backup_rules, "full-backup-content"))
        assertTrue("cloud backup of $holder", holder in excluded(R.xml.data_extraction_rules, "cloud-backup"))
        assertTrue("phone-to-phone copy of $holder", holder in excluded(R.xml.data_extraction_rules, "device-transfer"))
    }

    /** Shared preference files that the [section] of a backup rules file leaves behind. */
    private fun excluded(rules: Int, section: String): List<String> {
        val xml = app.resources.getXml(rules)
        val found = mutableListOf<String>()
        var inside = false
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.START_TAG) {
                if (xml.name == section) inside = true
                if (inside && xml.name == "exclude") found += xml.getAttributeValue(null, "path")
            }
            if (xml.eventType == XmlPullParser.END_TAG && xml.name == section) inside = false
        }
        return found
    }

    @Test fun turningRemindersOffTakesTheNoticeOffTheHomeScreen() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        addTimedTask()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Reminders may arrive late.").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Reminders").performClick()
            compose.onNodeWithText("Task reminders").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Reminders may arrive late.").assertDoesNotExist()
        }
    }
}
