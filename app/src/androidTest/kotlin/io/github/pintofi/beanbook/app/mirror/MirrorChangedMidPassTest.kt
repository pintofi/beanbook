package io.github.pintofi.beanbook.app.mirror

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A file changed in the folder after a pass compared it, and before the pass acts on it, is not lost. */
@RunWith(AndroidJUnit4::class)
class MirrorChangedMidPassTest {
    private val app =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication
    private val id = "mirror-mid-pass-test"
    private val folder = File(app.cacheDir, "mirror-folder-${System.nanoTime()}")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settings = MirrorSettings(File(folder.path + "-state"))
    private val mirror = MirrorController(app, app.workspace, app.journal, app.writer, scope, settings) {
        DocumentFile.fromFile(folder)
    }
    private val project get() = app.workspace.projectDir(id)

    @Before fun setUp() = runBlocking {
        project.deleteRecursively()
        app.workspace.createProject(id, title = "Mirror mid pass test")
        File(project, "notes.txt").writeText("as synced\n")
        project.copyRecursively(folder)
        settings.use(id)
        settings.setFolder("file://${folder.path}")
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
        withTimeout(30_000) { mirror.message.first { it != null } }
    }

    /** Runs a pass and writes [text] to the folder's [name] once both sides are compared. */
    private suspend fun passWithEditInTheFolder(name: String, text: String) {
        val edit = scope.launch(Dispatchers.Unconfined) {
            mirror.status.first { it is MirrorStatus.Copying && it.done == 0 }
            File(folder, name).writeText(text)
        }
        pass()
        withTimeout(1_000) { edit.join() }
    }

    @Test fun aSendDoesNotOverwriteIt() = runBlocking {
        File(project, "notes.txt").writeText("changed here\n")

        passWithEditInTheFolder("notes.txt", "changed there, meanwhile\n")

        assertEquals("changed there, meanwhile\n", File(folder, "notes.txt").readText())
    }

    @Test fun aRemovalDoesNotDeleteIt() = runBlocking {
        File(project, "notes.txt").delete()

        passWithEditInTheFolder("notes.txt", "changed there, meanwhile\n")

        assertEquals("changed there, meanwhile\n", File(folder, "notes.txt").takeIf { it.isFile }?.readText())
    }
}
