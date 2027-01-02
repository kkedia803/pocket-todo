package io.github.kkedia803.pockettodo.device

import io.github.kkedia803.pockettodo.data.AppSettings
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.kkedia803.pockettodo.ui.Welcome
import org.junit.Before
import android.app.Activity
import io.github.kkedia803.pockettodo.share.ShareActivity
import io.github.kkedia803.pockettodo.ideas.RecordIdeaActivity
import android.content.res.Configuration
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
import io.github.kkedia803.pockettodo.data.TodoDatabase
import io.github.kkedia803.pockettodo.data.TaskStatus
import io.github.kkedia803.pockettodo.data.Task
import io.github.kkedia803.pockettodo.data.IdeaRepository
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.ui.MainActivity
import io.github.kkedia803.pockettodo.ui.TaskEditorActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.robolectric.shadows.ShadowDialog
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Real activities: rotation must keep drafts, and the task circle must be readable. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h2000dp")
// Real text measurement: with the stand-in one, taps in the home header never land.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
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
            compose.onNodeWithContentDescription("Ideas").performClick()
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
            compose.onNodeWithContentDescription("Ideas").performClick()
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Solar powered kettle")
            compose.onNodeWithContentDescription("Calendar").performClick()
            compose.onNodeWithText("best streak").assertExists()
            compose.onNodeWithContentDescription("Today").performClick()
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Appearance").performClick()
            compose.onNodeWithText("Add widget to home screen").assertExists()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithContentDescription("Ideas").performClick()
            compose.onNodeWithText("Solar powered kettle").assertExists()
        }
    }

    @Test fun theSimpleListChoiceIsRemembered() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Simple").performClick()
            compose.onNodeWithText("Simple").assertIsSelected()
            scenario.recreate()
            compose.onNodeWithText("Simple").assertIsSelected()
        }
        assertEquals(true, AppSettings.simpleList(app))
    }

    @Test fun tappingADayShowsItsTasks() {
        val today = LocalDate.now()
        // A day of this week that isn't today: later if there is one, else the day before.
        val other = if (today.dayOfWeek == java.time.DayOfWeek.SUNDAY) today.minusDays(1) else today.plusDays(1)
        val repo = TaskRepository.get(app)
        runBlocking {
            repo.add("Today only", today)
            val id = repo.add("The other day", maxOf(other, today))
            if (other < today) repo.markDoneYesterday(id)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Today only").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription(other.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM"))).performClick()
            compose.onNodeWithText("The other day").assertExists()
            compose.onNodeWithText("Today only").assertDoesNotExist()
        }
    }

    @Test fun theThemeChoiceAppliesAtOnceAndIsRemembered() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Appearance").performClick()
            compose.onNodeWithText("System").assertIsSelected()
            compose.onNodeWithText("Dark").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Dark").assertIsSelected()
            scenario.onActivity { assertEquals(Configuration.UI_MODE_NIGHT_YES, night(it)) }
            compose.onNodeWithText("Light").performClick()
            compose.waitForIdle()
            scenario.onActivity { assertEquals(Configuration.UI_MODE_NIGHT_NO, night(it)) }
        }
        assertEquals(AppSettings.Theme.LIGHT, AppSettings.theme(app))
    }

    @Test fun theSheetsFollowTheThemeChoice() {
        AppSettings.setTheme(app, AppSettings.Theme.DARK)
        ActivityScenario.launch<TaskEditorActivity>(Intent(app, TaskEditorActivity::class.java)).use { scenario ->
            scenario.onActivity { assertEquals(Configuration.UI_MODE_NIGHT_YES, night(it)) }
        }
        ActivityScenario.launch<RecordIdeaActivity>(Intent(app, RecordIdeaActivity::class.java)).use { scenario ->
            scenario.onActivity { assertEquals(Configuration.UI_MODE_NIGHT_YES, night(it)) }
        }
        val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Note")
        ActivityScenario.launch<ShareActivity>(share).use { scenario ->
            scenario.onActivity { assertEquals(Configuration.UI_MODE_NIGHT_YES, night(it)) }
        }
    }

    private fun searchFor(text: String) = compose.onNode(hasSetTextAction()).performTextInput(text)

    private fun waitForText(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test fun searchFindsTasksAndIdeasAsYouType() {
        runBlocking {
            val repo = TaskRepository.get(app)
            repo.add("Call the bank about card", LocalDate.now())
            repo.add("Buy groceries", LocalDate.now())
            repo.add("Compare bank cards", null)
            repo.toggleDone(repo.add("Old bank card", LocalDate.now()))
            IdeaRepository.get(app).addText("A card for the bank holiday")
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Search").performClick()
            compose.onNode(hasSetTextAction()).assertIsFocused()
            compose.onNodeWithText("Search tasks and ideas").assertExists()
            searchFor("bank card")
            waitForText("Call the bank about card")
            waitForText("A card for the bank holiday")
            listOf("Open", "Done", "Ideas", "Compare bank cards", "Old bank card").forEach { compose.onNodeWithText(it).assertExists() }
            compose.onNodeWithText("Buy groceries").assertDoesNotExist()
            searchFor(" zebra")
            compose.onNodeWithText("Nothing found").assertExists()
            compose.onNodeWithText("Call the bank about card").assertDoesNotExist()
        }
    }

    @Test fun theSearchSurvivesRecreationAndBackGoesHome() {
        runBlocking { TaskRepository.get(app).add("Water the plants", LocalDate.now()) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithContentDescription("Search").performClick()
            searchFor("plants")
            waitForText("Water the plants")
            scenario.recreate()
            compose.onNodeWithText("plants").assertExists()
            waitForText("Water the plants")
            compose.onNodeWithText("Upcoming").assertDoesNotExist()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("Upcoming").assertExists()
            // The next search starts empty.
            compose.onNodeWithContentDescription("Search").performClick()
            compose.onNodeWithText("Search tasks and ideas").assertExists()
        }
    }

    @Test fun aSearchResultCanBeTickedOffAndOpened() {
        val repo = TaskRepository.get(app)
        val id = runBlocking { repo.add("Water the plants", LocalDate.now()) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithContentDescription("Search").performClick()
            searchFor("water")
            waitForText("Water the plants")
            compose.onNodeWithContentDescription("Water the plants").performClick()
            compose.waitUntil(5_000) { runBlocking { repo.get(id)?.isDone == true } }
            waitForText("Done")
            compose.onNodeWithText("Water the plants").performClick()
            compose.waitForIdle()
            scenario.onActivity {
                val opened = shadowOf(it).nextStartedActivity
                assertEquals(TaskEditorActivity::class.java.name, opened.component?.className)
                assertEquals(id, opened.getLongExtra(TaskEditorActivity.EXTRA_TASK_ID, -1))
            }
        }
    }

    @Test fun anIdeaFoundBySearchOpensForEditing() {
        runBlocking { IdeaRepository.get(app).addText("Solar powered kettle") }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Search").performClick()
            searchFor("kettle")
            waitForText("Solar powered kettle")
            assertNull(ShadowDialog.getLatestDialog())
            // The idea dialog never reports idle on the JVM (from the Ideas tab too), so don't query inside it:
            // step the clock by hand and check that its window opened.
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText("Solar powered kettle").performClick()
            repeat(3) { compose.mainClock.advanceTimeByFrame() }
            assertEquals(true, ShadowDialog.getLatestDialog()?.isShowing)
        }
    }

    /** Opens an existing task's sheet, types in front of its title, runs [act], and returns the task afterwards. */
    private fun editThen(done: (Task) -> Boolean, act: () -> Unit): Task {
        val repo = TaskRepository.get(app)
        val id = runBlocking { repo.add("Old title", LocalDate.now()) }
        val intent = Intent(app, TaskEditorActivity::class.java).putExtra(TaskEditorActivity.EXTRA_TASK_ID, id)
        ActivityScenario.launch<TaskEditorActivity>(intent).use {
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Old title").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Old title").performTextInput("New ")
            act()
            compose.waitUntil(5_000) { runBlocking { done(repo.get(id)!!) } }
        }
        return runBlocking { repo.get(id)!! }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    /** Two taps before the screen has had a chance to react to the first. */
    private fun tapTwice(text: String) {
        val click = compose.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        compose.runOnUiThread { click(); click() }
    }

    @Test fun movingATaskToTomorrowKeepsTheEdit() {
        assertEquals("New Old title", editThen({ it.deferCount == 1 }) { tap("»  Tomorrow") }.title)
    }

    @Test fun parkingATaskKeepsTheEdit() {
        assertEquals("New Old title", editThen({ it.status == TaskStatus.INACTIVE }) { tap("Someday") }.title)
    }

    @Test fun finishingATaskFromItsCircleKeepsTheEdit() {
        val task = editThen({ it.isDone }) {
            compose.onNode(hasContentDescription("Old title")).performSemanticsAction(SemanticsActions.OnClick)
        }
        assertEquals("New Old title", task.title)
    }

    @Test fun doneYesterdayKeepsTheEdit() {
        assertEquals("New Old title", editThen({ it.isDone }) { tap("✓  I did this yesterday") }.title)
    }

    @Test fun aDoubleTapOnAddTaskAddsOneTask() {
        ActivityScenario.launch<TaskEditorActivity>(Intent(app, TaskEditorActivity::class.java)).use {
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Milk")
            tapTwice("Add task")
            settle()
        }
        assertEquals(1, runBlocking { TaskRepository.get(app).getAll().size })
    }

    @Test fun aDoubleTapOnShareSavesOnce() {
        val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Note")
        ActivityScenario.launch<ShareActivity>(share).use {
            tapTwice("Save task")
            settle()
        }
        assertEquals(1, runBlocking { TaskRepository.get(app).getAll().size })
    }

    @Test fun aDoubleTapOnSaveIdeaSavesOneIdea() {
        val type = Intent(app, RecordIdeaActivity::class.java).putExtra(RecordIdeaActivity.EXTRA_TYPE, true)
        ActivityScenario.launch<RecordIdeaActivity>(type).use {
            compose.onNode(hasSetTextAction()).performTextInput("Solar kettle")
            tapTwice("Save idea")
            settle()
        }
        assertEquals(1, runBlocking { TodoDatabase.get(app).ideaDao().getAll().size })
    }

    /** Gives saves running off the test thread time to finish, so a second one would show. */
    private fun settle() {
        repeat(20) { compose.waitForIdle(); shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(50) }
    }

    private fun night(activity: Activity) = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
}
