package io.github.kkedia803.pockettodo.device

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

    /** 0 for an exact alarm, anything else for one the system may delay. */
    private fun reminderWindow(): Long = shadowOf(alarms).scheduledAlarms
        .single { shadowOf(it.operation).savedIntent.component?.className?.endsWith("ReminderReceiver") == true }
        .windowLengthMs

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
        assertTrue(reminderWindow() != 0L)

        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        app.sendBroadcast(
            Intent(app, DayChangeReceiver::class.java)
                .setAction(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED),
        )
        shadowOf(android.os.Looper.getMainLooper()).idle()

        val until = System.currentTimeMillis() + 5_000
        while (reminderWindow() != 0L && System.currentTimeMillis() < until) Thread.sleep(20)
        assertEquals(0L, reminderWindow())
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
}
