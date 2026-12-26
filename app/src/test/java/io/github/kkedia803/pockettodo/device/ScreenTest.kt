package io.github.kkedia803.pockettodo.device

import io.github.kkedia803.pockettodo.ui.Welcome
import org.junit.Before
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import io.github.kkedia803.pockettodo.data.Priority
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.ui.MainActivity
import io.github.kkedia803.pockettodo.ui.TaskEditorActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** Real activities: rotation must keep drafts, and the task circle must be readable. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h2000dp")
class ScreenTest {
    private val compose = createEmptyComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(FreshApp()).around(compose)

    @Before fun pastTheWelcomeScreen() = Welcome.markSeen(app)

    private fun media() = File(app.filesDir, "media").walk().filter { it.isFile }.toList()

    @Test fun quickAddDraftSurvivesRecreation() {
        ActivityScenario.launch<TaskEditorActivity>(Intent(app, TaskEditorActivity::class.java)).use { scenario ->
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Pay the electricity bill")
            scenario.recreate()
            compose.onNodeWithText("Pay the electricity bill").assertExists()
        }
    }

    @Test fun quickAddKeepsItsAttachmentOnRecreationAndDropsItOnClose() {
        val source = File(app.cacheDir, "receipt.pdf").apply { writeText("receipt") }
        ActivityScenario.launch<TaskEditorActivity>(Intent(app, TaskEditorActivity::class.java)).use { scenario ->
            // Invoke the click actions directly: injected touches are unreliable inside a popup on the JVM.
            compose.onNodeWithText("Attach").performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText("File").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            scenario.onActivity { activity ->
                val request = shadowOf(activity).nextStartedActivityForResult
                shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(source)))
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("receipt.pdf").fetchSemanticsNodes().isNotEmpty() }

            scenario.recreate()
            compose.onNodeWithText("receipt.pdf").assertExists()
            assertEquals(1, media().size)

            scenario.onActivity { it.finish() }
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.DESTROYED)
            assertEquals(0, media().size)
        }
    }

    @Test fun taskEditsSurviveRecreation() {
        val id = runBlocking { TaskRepository.get(app).add("Old title", LocalDate.now()) }
        val intent = Intent(app, TaskEditorActivity::class.java).putExtra(TaskEditorActivity.EXTRA_TASK_ID, id)
        ActivityScenario.launch<TaskEditorActivity>(intent).use { scenario ->
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Old title").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Old title").performTextInput("New ")
            scenario.recreate()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("New Old title").fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun unsentIdeaSurvivesRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithText("Ideas").performClick()
            compose.onNode(hasSetTextAction()).performTextInput("Solar powered kettle")
            scenario.recreate()
            compose.onNodeWithText("Solar powered kettle").assertExists()
        }
    }

    @Test fun taskCircleIsANamedCheckbox() {
        runBlocking { TaskRepository.get(app).add("Water the plants", LocalDate.now(), Priority.HIGH) }
        ActivityScenario.launch(MainActivity::class.java).use {
            val ring = hasContentDescription("Water the plants, high priority")
            compose.waitUntil(5_000) { compose.onAllNodes(ring).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(ring)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Not done"))
                .assertIsOff()
        }
    }

    @Test fun aCustomRepeatCanBePickedAndSurvivesRecreation() {
        ActivityScenario.launch<TaskEditorActivity>(Intent(app, TaskEditorActivity::class.java)).use { scenario ->
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Gym")
            compose.onNodeWithText("No repeat").performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText("Custom…").performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText("On days").performClick()
            compose.onNodeWithText("Tue").performClick()
            scenario.recreate()
            compose.onNodeWithText("Thu").performClick()
            compose.onNodeWithText("OK").performClick()
            compose.onNodeWithText("Every Tue, Thu").assertExists()
        }
    }

    @Test fun theTaskSheetCanMarkATaskDoneYesterday() {
        val repo = TaskRepository.get(app)
        val id = runBlocking { repo.add("Water the plants", LocalDate.now()) }
        val intent = Intent(app, TaskEditorActivity::class.java).putExtra(TaskEditorActivity.EXTRA_TASK_ID, id)
        ActivityScenario.launch<TaskEditorActivity>(intent).use {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("✓  I did this yesterday").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("✓  I did this yesterday").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntil(5_000) { runBlocking { repo.get(id)?.isDone == true } }
            assertEquals(LocalDate.now().minusDays(1).toEpochDay(), runBlocking { repo.get(id)?.completedOn })
        }
    }

    @Test fun theWelcomeScreenShowsOnceAndSkipLeadsToTheApp() {
        app.getSharedPreferences("welcome", 0).edit().clear().commit()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithText("Allow microphone").assertExists()
            compose.onNodeWithText("Skip").performClick()
            compose.onNodeWithText("Upcoming").assertExists()
            scenario.recreate()
            compose.onNodeWithText("Allow microphone").assertDoesNotExist()
        }
    }

    @Test fun theBottomBarReachesEveryDestinationAndKeepsAnIdeaDraft() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("Ideas").performClick()
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Solar powered kettle")
            compose.onNodeWithText("Calendar").performClick()
            compose.onNodeWithText("best streak").assertExists()
            compose.onNodeWithText("Settings").performClick()
            compose.onNodeWithText("Add widget to home screen").assertExists()
            compose.onNodeWithText("Ideas").performClick()
            compose.onNodeWithText("Solar powered kettle").assertExists()
        }
    }
}
