package io.github.kkedia803.pockettodo.device

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.room.withTransaction
import androidx.test.core.app.ActivityScenario
import io.github.kkedia803.pockettodo.data.TodoDatabase
import io.github.kkedia803.pockettodo.share.ShareActivity
import io.github.kkedia803.pockettodo.ui.TaskEditorActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Closing a sheet right after saving must not lose what was saved, attachments included. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h2000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CloseWhileSavingTest {
    private val compose = createEmptyComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(FreshApp()).around(compose)

    private val db get() = TodoDatabase.get(app)

    /** Keeps the database busy, so a save stays unfinished until the returned gate is opened. */
    private fun holdTheDatabase(): CompletableDeferred<Unit> {
        val held = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        CoroutineScope(Dispatchers.IO).launch { db.withTransaction { held.complete(Unit); gate.await() } }
        runBlocking { held.await() }
        return gate
    }

    private fun assertSavedWithItsAttachment() {
        val until = System.currentTimeMillis() + 5_000
        while (runBlocking { db.attachmentDao().getAll() }.isEmpty() && System.currentTimeMillis() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        val task = runBlocking { db.taskDao().getAll() }.single()
        val attachment = runBlocking { db.attachmentDao().getAll() }.single()
        assertEquals(task.id, attachment.ownerId)
        assertTrue("the file is still there", File(app.filesDir, attachment.relativePath).isFile)
    }

    @Test fun quickAddClosedWhileSavingStillSaves() {
        val source = File(app.cacheDir, "receipt.pdf").apply { writeText("receipt") }
        ActivityScenario.launch<TaskEditorActivity>(Intent(app, TaskEditorActivity::class.java)).use { scenario ->
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Pay rent")
            compose.onNodeWithText("Attach").performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText("File").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            scenario.onActivity { activity ->
                val request = shadowOf(activity).nextStartedActivityForResult
                shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(source)))
            }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("receipt.pdf").fetchSemanticsNodes().isNotEmpty() }

            val gate = holdTheDatabase()
            compose.onNodeWithText("Add task").performSemanticsAction(SemanticsActions.OnClick)
            scenario.onActivity { it.finish() }
            scenario.moveToState(Lifecycle.State.DESTROYED)
            gate.complete(Unit)
        }
        assertSavedWithItsAttachment()
    }

    @Test fun shareClosedWithBackWhileSavingStillSaves() {
        val uri = Uri.parse("content://test/note.txt")
        shadowOf(app.contentResolver).registerInputStreamSupplier(uri) { "shared".byteInputStream() }
        val share = Intent(app, ShareActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Read this").putExtra(Intent.EXTRA_STREAM, uri)
        ActivityScenario.launch<ShareActivity>(share).use { scenario ->
            compose.onNodeWithText("Task").performSemanticsAction(SemanticsActions.OnClick)
            val copying = "Copying 1 item(s) into the app…"
            compose.waitUntil(5_000) {
                File(app.filesDir, "media").walk().any { it.isFile } && compose.onAllNodesWithText(copying).fetchSemanticsNodes().isEmpty()
            }

            val gate = holdTheDatabase()
            compose.onNodeWithText("Save task").performSemanticsAction(SemanticsActions.OnClick)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            scenario.moveToState(Lifecycle.State.DESTROYED)
            gate.complete(Unit)
        }
        assertSavedWithItsAttachment()
    }
}
