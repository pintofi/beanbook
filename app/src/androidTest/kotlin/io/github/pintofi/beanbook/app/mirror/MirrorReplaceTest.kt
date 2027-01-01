package io.github.pintofi.beanbook.app.mirror

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Putting other files in a ledger's place, as a restore does, removes nothing from the mirror folder. */
@RunWith(AndroidJUnit4::class)
class MirrorReplaceTest {
    private val app =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication
    private val id = "mirror-replace-test"
    private val folder = File(app.cacheDir, "mirror-replace-${System.nanoTime()}")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settings = MirrorSettings(File(folder.path + "-state"))
    private val mirror = MirrorController(app, app.workspace, app.journal, app.writer, scope, settings) {
        DocumentFile.fromFile(folder)
    }
    private val project get() = app.workspace.projectDir(id)

    @Before fun setUp() = runBlocking {
        project.deleteRecursively()
        app.workspace.createProject(id, title = "Mirror replace test")
        File(project, "added-later.txt").writeText("newer than the backup\n")
        project.copyRecursively(folder)
        settings.use(id)
        settings.setFolder("file://${folder.path}")
        settings.setEnabled(true)
        mirror.useProject(id)
        pass()
    }

    @After fun tearDown() {
        scope.cancel()
        project.deleteRecursively()
        folder.deleteRecursively()
        File(folder.path + "-state").deleteRecursively()
    }

    private suspend fun pass() {
        mirror.clearMessage()
        mirror.sync(id)
        withTimeout(60_000) { mirror.message.first { it != null } }
    }

    @Test fun theSwapWaitsForAPassThatIsRunning() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val held = MirrorController(
            app, app.workspace, app.journal, app.writer, scope, settings,
            changesControl = { _, _, _ -> entered.complete(Unit).also { release.await() }.let { false } },
        ) { DocumentFile.fromFile(folder) }
        held.useProject(id)
        File(folder, "added-later.txt").writeText("changed there\n")
        held.sync(id)
        withTimeout(60_000) { entered.await() }
        var swapped = false

        val swap = launch(start = CoroutineStart.UNDISPATCHED) {
            held.replacing(id) {
                File(project, "added-later.txt").delete()
                swapped = true
            }
        }
        held.syncWhenIdle(id) // asked for while mirroring is still on, so it queues behind the swap

        assertFalse(swapped)
        release.complete(Unit)
        withTimeout(60_000) { swap.join() }
        assertTrue(swapped)
        delay(2_000)
        // A pass that ran afterwards would have left a message.
        assertNull(held.message.value)
    }

    @Test fun aWaitingPassDoesNothingAfterwardsAndTheFolderKeepsItsFiles() = runBlocking {
        mirror.replacing(id) {
            File(project, "added-later.txt").delete()
            mirror.syncWhenIdle(id) // queued behind the swap
        }
        delay(1_000)

        assertFalse(mirror.enabled)
        assertTrue(File(folder, "added-later.txt").isFile)

        // By hand afterwards, with no record, nothing is taken for deleted.
        pass()
        assertTrue(File(folder, "added-later.txt").isFile)
    }
}
