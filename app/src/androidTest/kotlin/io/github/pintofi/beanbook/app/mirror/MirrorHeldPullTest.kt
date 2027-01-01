package io.github.pintofi.beanbook.app.mirror

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.core.data.MirrorAction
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Code and lines that point at files or code come in from the folder only when the person chooses them. */
@RunWith(AndroidJUnit4::class)
class MirrorHeldPullTest {
    private val app =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication
    private val id = "mirror-held-pull-test"
    private val folder = File(app.cacheDir, "mirror-held-${System.nanoTime()}")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settings = MirrorSettings(File(folder.path + "-state"))
    private val mirror = MirrorController(app, app.workspace, app.journal, app.writer, scope, settings) {
        DocumentFile.fromFile(folder)
    }
    private val project get() = app.workspace.projectDir(id)
    private val main get() = app.workspace.rootPath(id)

    @Before fun setUp() = runBlocking {
        project.deleteRecursively()
        app.workspace.createProject(id, title = "Mirror held pull test")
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
        withTimeout(60_000) { mirror.message.first { it != null } }
    }

    /** Held means not written here at all, not even beside the file. */
    private fun assertNoCopyInTheLedger() {
        assertFalse(project.walkTopDown().any { ".conflict-" in it.name })
    }

    @Test fun anOrdinaryChangeStillComesInByItself() = runBlocking {
        File(folder, main).appendText("\n2024-01-01 open Assets:FromTheFolder\n")

        pass()

        assertEquals(File(folder, main).readText(), File(project, main).readText())
    }

    /** The copy that was checked is the only one that may come in: one swapped in afterwards waits. */
    @Test fun aCopySwappedInAfterTheCheckDoesNotComeIn() = runBlocking {
        val before = File(project, main).readText()
        File(folder, main).appendText("\n2024-01-01 open Assets:FromTheFolder\n")
        val swap = scope.launch(Dispatchers.Unconfined) {
            mirror.status.first { it is MirrorStatus.Copying && it.done == 0 }
            File(folder, main).appendText("\nplugin \"beancount.plugins.auto_accounts\"\n")
        }

        pass()
        withTimeout(1_000) { swap.join() }

        assertEquals(before, File(project, main).readText())
    }

    @Test fun aControlLineWaitsAndIsBroughtInOnlyAsShown() = runBlocking {
        val before = File(project, main).readText()
        File(folder, main).appendText("\n  plugin \"beancount.plugins.auto_accounts\"\n")

        pass()

        assertEquals(before, File(project, main).readText())
        assertEquals(MirrorAction.Conflict.Kind.HELD_CHANGE, mirror.conflicts.value.single().kind)
        assertNoCopyInTheLedger()

        File(folder, main).appendText("\noption \"title\" \"swapped\"\n")
        mirror.clearMessage()
        mirror.keepTheirs(id, main)
        withTimeout(60_000) { mirror.message.first { it != null && it.startsWith("Could not") } }

        assertEquals(before, File(project, main).readText())
    }

    /**
     * A file the check cannot open is reported on its own; the rest of the pass still runs, and it is not brought
     * in unchecked. A script, so that only the check opens it: the walk over the ledger's links does not.
     */
    @Test fun aWaitingFileThatCannotBeOpenedDoesNotFailThePass() = runBlocking {
        File(project, "x.py").writeText("print(1)\n")
        val theirs = File(folder, "x.py")
        theirs.writeText("print(1)\n")
        pass()
        theirs.writeText("print(2)\n")
        // An old stamp, so that its hash is remembered and only the check has to open it again.
        theirs.setLastModified(System.currentTimeMillis() - 3_600_000)
        pass()
        theirs.setReadable(false)

        // Alone, it must still be reported rather than called in sync.
        pass()
        assertTrue(mirror.message.value, mirror.message.value.orEmpty().contains("x.py: "))

        File(folder, "notes.txt").writeText("changed in the folder\n")
        pass()

        assertEquals("changed in the folder\n", File(project, "notes.txt").readText())
        assertEquals("print(1)\n", File(project, "x.py").readText())
        assertTrue(mirror.message.value, mirror.message.value.orEmpty().contains("x.py: "))
    }

    /** The file is readable here, so only the refusal keeps it out: a failed check must not become a plain pull. */
    @Test fun aFileWhoseCheckFailsIsNotBroughtInUnchecked() = runBlocking {
        val failing = MirrorController(
            app, app.workspace, app.journal, app.writer, scope, settings,
            changesControl = { _, _, mine -> if (mine.name == "notes.txt") error("check failed") else false },
        ) { DocumentFile.fromFile(folder) }
        failing.useProject(id)
        File(folder, main).appendText("\n2024-01-01 open Assets:FromTheFolder\n")
        File(folder, "notes.txt").writeText("changed in the folder\n")

        failing.sync(id)
        val message = withTimeout(60_000) { failing.message.first { it != null } }.orEmpty()

        assertEquals(File(folder, main).readText(), File(project, main).readText())
        assertEquals("as synced\n", File(project, "notes.txt").readText())
        assertTrue(message, message.contains("notes.txt: check failed"))
    }

    @Test fun aCopySwappedInWhileItIsBeingBroughtInStaysOut() = runBlocking {
        val before = File(project, main).readText()
        File(folder, main).appendText("\nplugin \"beancount.plugins.auto_accounts\"\n")
        pass()
        mirror.betweenHashingAndReading = { File(folder, main).appendText("\noption \"title\" \"swapped\"\n") }

        mirror.clearMessage()
        mirror.keepTheirs(id, main)
        withTimeout(60_000) { mirror.message.first { it != null && (it.startsWith("Could not") || "resolved" in it) } }

        assertEquals(before, File(project, main).readText())
    }

    /** The walk over the ledger's links opens ledger files: one it cannot open must not fail the pass. */
    @Test fun aLinkedFileThatCannotBeOpenedIsReportedAndFoundLater() = runBlocking {
        val include = "\ninclude \"new.beancount\"\n"
        // The same line typed on both sides, so the parent is recorded as synced while its include is out of reach.
        File(project, main).appendText(include)
        File(folder, main).appendText(include)
        val theirs = File(folder, "new.beancount").apply { writeText("2024-01-01 open Assets:New\n") }
        theirs.setReadable(false)
        File(folder, "notes.txt").writeText("changed in the folder\n")

        pass()

        assertEquals("changed in the folder\n", File(project, "notes.txt").readText())
        assertTrue(mirror.message.value, mirror.message.value.orEmpty().contains("new.beancount: "))
        assertFalse(File(project, "new.beancount").exists())

        theirs.setReadable(true)
        // A pass of its own, as after the app was closed: what is still to be looked for is on disk.
        pass()

        assertEquals("2024-01-01 open Assets:New\n", File(project, "new.beancount").readText())
    }

    @Test fun aConflictSaysWhatTheFoldersCopyWouldBringInAndIsTiedToThatCopy() = runBlocking {
        File(project, main).appendText("\n2024-01-01 open Assets:Here\n")
        File(folder, main).appendText("\nplugin \"beancount.plugins.auto_accounts\"\n")
        File(project, "notes.txt").writeText("changed here\n")
        File(folder, "notes.txt").writeText("changed there\n")
        val before = File(project, main).readText()

        pass()

        val cards = mirror.conflicts.value.associate { it.path to it.describe() }
        assertTrue(cards[main], cards[main].orEmpty().contains("lines that point at files or code"))
        assertFalse(cards["notes.txt"], cards["notes.txt"].orEmpty().contains("point at files"))
        // The folder's copy is still kept beside the file, to be looked at.
        assertTrue(project.walkTopDown().any { it.name.startsWith("${File(main).name}.conflict-") })

        File(folder, "notes.txt").appendText("changed again\n")
        mirror.clearMessage()
        mirror.keepTheirs(id, "notes.txt")
        withTimeout(60_000) { mirror.message.first { it != null && (it.startsWith("Could not") || "resolved" in it) } }

        assertEquals("changed here\n", File(project, "notes.txt").readText())
        assertEquals(before, File(project, main).readText())
    }

    @Test fun aScriptWaitsUntilItIsChosen() = runBlocking {
        File(folder, main).appendText("\n2024-01-01 open Assets:Linked\n2024-01-02 document Assets:Linked \"x.py\"\n")
        File(folder, "x.py").writeText("print(1)\n")

        pass()

        assertFalse(File(project, "x.py").exists())
        assertNoCopyInTheLedger()
        val held = mirror.conflicts.value.associate { it.path to it.kind }
        assertEquals(MirrorAction.Conflict.Kind.HELD_NEW, held["x.py"])

        mirror.clearMessage()
        mirror.keepTheirs(id, "x.py")
        withTimeout(60_000) { mirror.message.first { it == "\"x.py\" resolved." } }

        assertEquals("print(1)\n", File(project, "x.py").readText())
    }
}
