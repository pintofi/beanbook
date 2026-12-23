package io.github.pintofi.beanbook.app.mirror

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.diagnostics.Diagnostics
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What starts a mirror pass. The folder here is one this app has no access to, so every pass fails the same way;
 * what is checked is that a pass was started at all, by a save, by an Undo and by a script run.
 */
@RunWith(AndroidJUnit4::class)
class MirrorTriggerTest {
    private val app =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication
    private val id = "mirror-trigger-test"

    @Before fun setUp() {
        app.workspace.projectDir(id).deleteRecursively()
        app.workspace.createProject(id, title = "Mirror trigger test")
        app.projectsState.open(id)
        app.mirrorSettings.use(id)
        app.mirrorSettings.setFolder("content://com.android.externalstorage.documents/tree/primary%3ANoSuchFolder")
        app.mirrorSettings.setEnabled(true)
        app.mirror.useProject(id)
    }

    @After fun tearDown() {
        app.mirrorSettings.setEnabled(false)
        app.mirrorSettings.setFolder(null)
    }

    /**
     * Each pass writes one line to the app's own log, failed or not: the folder here does not exist, so every file
     * is refused one by one and the pass itself ends without an error.
     */
    private fun attempts() = Diagnostics.tail(5000).count { it.contains("mirror pass") }

    private suspend fun awaitAnotherPass(before: Int, what: String) {
        withTimeout(30_000) { while (attempts() <= before) delay(100) }
        assertTrue("$what did not start a mirror pass", attempts() > before)
    }

    @Test fun aSaveStartsAPass() = runBlocking {
        val before = attempts()
        val file = app.workspace.mainFile(id)
        app.writer.append(id, file, "2026-01-02 open Assets:Triggered")

        awaitAnotherPass(before, "a save")
    }

    @Test fun aScriptEndingWhileAPassRunsStillGetsItsOwnPass() = runBlocking {
        // A pass is under way (as when the app has just come back from the file picker) and a script finishes.
        app.mirror.running.set(true)
        val before = attempts()

        app.mirror.syncAfterCommit(id)
        delay(1_500)
        assertTrue("a commit during a pass is left to that pass", attempts() == before)

        app.mirror.syncWhenIdle(id)
        awaitAnotherPass(before, "a script ending during a pass")
    }

    @Test fun anUndoStartsAPass() = runBlocking {
        val file = app.workspace.mainFile(id)
        val saved = app.writer.append(id, file, "2026-01-02 open Assets:Triggered")
        assertTrue("save said: $saved", saved is io.github.pintofi.beanbook.core.data.WriteResult.Committed)
        withTimeout(30_000) { while (attempts() == 0) delay(100) }
        delay(500)
        val before = attempts()
        app.undo.offerFor(id, saved, "test")
        app.undo.undo {}
        withTimeout(30_000) { while (app.undo.message.value == null) delay(50) }
        assertTrue("undo said: ${app.undo.message.value}", app.undo.message.value!!.startsWith("Undone"))

        awaitAnotherPass(before, "an Undo")
    }
}
