package io.github.pintofi.beanbook.app.engine

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.ui.DetailsReason
import io.github.pintofi.beanbook.app.ui.EditorState
import io.github.pintofi.beanbook.app.ui.FolderRow
import io.github.pintofi.beanbook.app.ui.MirrorBadge
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.FolderListing
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Files against a real ledger folder: what it lists, what it opens, and that a saved config file is a real write. */
@RunWith(AndroidJUnit4::class)
class EditorFilesTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication
    private val id = "editor-files-test"
    private val controller get() = app.editorController
    private val projectDir get() = app.workspace.projectDir(id)

    @Before fun setUp() {
        controller.close(id)
        controller.clearProblem()
        app.undo.dismiss() // an offer left by an earlier test would be undone in its place
        io.github.pintofi.beanbook.core.data.FileTrash(app.workspace).empty(id)
        runBlocking { app.drafts.clear(id, "files/beangrow.pbtxt") }
        projectDir.deleteRecursively()
        app.workspace.createProject(id, title = "Editor files test")
        put("files/beangrow.pbtxt", "group { name: \"x\" }\n")
        put("notes/readme.txt", "hello\r\nworld\r\n")
        File(projectDir, "files/scan.pdf").apply { parentFile!!.mkdirs() }.writeBytes(byteArrayOf(0x25, 0x50, 0x00, 0x46))
        File(projectDir, "latin1.txt").writeBytes(byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte()))
    }

    private fun put(path: String, text: String) = File(projectDir, path).apply {
        parentFile!!.mkdirs()
        writeBytes(text.toByteArray())
    }

    private fun main() = app.workspace.mainFile(id)

    /** The folder as the controller shows it once it has read it again; [until] skips an earlier reading. */
    private suspend fun folder(
        path: String,
        mirrored: Map<String, String>? = null,
        conflicts: Set<String> = emptySet(),
        until: (io.github.pintofi.beanbook.app.ui.FolderView) -> Boolean = { true },
    ) = run {
        controller.showFolder(id, path, setOf(main().absolutePath), conflicts) { mirrored }
        withTimeout(20_000) { controller.folder.first { it != null && it.path == path && until(it) } }!!
    }

    private suspend fun stateOf(open: String, ledger: Set<String> = setOf(main().absolutePath)): EditorState {
        val entry = FolderListing.list(projectDir, open.substringBeforeLast('/', ""))!!.first { it.relativePath == open }
        controller.close(id)
        controller.open(id, entry, ledger)
        return withTimeout(20_000) { controller.state.first { it != EditorState.Idle } }
    }

    private suspend fun until(what: () -> Boolean) = withTimeout(20_000) { while (!what()) delay(50) }

    private val editing get() = controller.state.value as EditorState.Editing

    private suspend fun saveThenReady(text: String) {
        controller.updateText(id, text)
        controller.save(id) {}
        until { controller.message.value == "Saved." }
    }

    @Test fun undoReloadsTheOpenEditorAndTheNextSaveWorks() = runBlocking {
        val file = File(projectDir, "files/beangrow.pbtxt")
        val before = file.readText()
        stateOf("files/beangrow.pbtxt")
        saveThenReady(before + "a\n")
        app.undo.undo {}
        until { editing.text == before }
        assertNull(controller.message.value)
        assertFalse(controller.unsaved)
        saveThenReady(before + "b\n")
        assertEquals(before + "b\n", file.readText())
    }

    @Test fun undoKeepsWhatWasTypedSinceTheSaveAndSaysTheFileChanged() = runBlocking {
        val file = File(projectDir, "files/beangrow.pbtxt")
        val before = file.readText()
        stateOf("files/beangrow.pbtxt")
        saveThenReady(before + "a\n")
        controller.updateText(id, before + "a\ntyped\n")
        app.undo.undo {}
        until { editing.draftIsStale }
        assertEquals(before + "a\ntyped\n", editing.text)
        controller.save(id) {}
        until { controller.message.value?.startsWith("Not saved") == true }
        assertEquals(before, file.readText())
    }

    @Test fun theTopShowsEveryFileAndFolderNotJustTheOnesTheLedgerReads() = runBlocking {
        val view = folder("")

        val names = view.rows.map { it.entry.name }
        assertTrue(names.containsAll(listOf("files", "notes", "latin1.txt")))
        assertTrue("the main file is marked", view.rows.first { it.isMain }.entry.name.endsWith(".beancount"))
        val inside = folder("files").rows.map { it.entry.name }
        assertTrue("a config the ledger does not read is listed: $inside", "beangrow.pbtxt" in inside)
    }

    @Test fun aFileIsMarkedMirroredOnlyWhenItIsWhatTheFolderLastHeld() = runBlocking {
        val sha = BackupArchive.sha256(File(projectDir, "files/beangrow.pbtxt"))
        val agreed = mapOf("files/beangrow.pbtxt" to sha, "files/scan.pdf" to "old")

        val view = folder("files", mirrored = agreed) { v -> v.rows.all { it.mirror != null } }

        assertEquals(MirrorBadge.MIRRORED, view.rows.first { it.entry.name == "beangrow.pbtxt" }.mirror)
        assertEquals("changed since", MirrorBadge.NOT_YET, view.rows.first { it.entry.name == "scan.pdf" }.mirror)
        val waiting = folder("files", mirrored = agreed, conflicts = setOf("files/beangrow.pbtxt")) { v ->
            v.rows.first { it.entry.name == "beangrow.pbtxt" }.mirror == MirrorBadge.NOT_YET
        }
        assertEquals(MirrorBadge.NOT_YET, waiting.rows.first { it.entry.name == "beangrow.pbtxt" }.mirror)
        assertNull("no marks without a folder", folder("files") { v -> v.rows.all { it.mirror == null } }.rows.first().mirror)
    }

    @Test fun aFolderThatIsGoneIsSaidToBeGone() = runBlocking {
        assertTrue(folder("missing").gone)
    }

    @Test fun aConfigFileOpensForEditingWithoutLedgerChecks() = runBlocking {
        val state = stateOf("files/beangrow.pbtxt") as EditorState.Editing

        assertFalse(state.file.ledger)
        assertTrue(state.text.startsWith("group"))
    }

    @Test fun aBinaryFileAndANonUtf8FileOpenAsDetailsNotAnEditor() = runBlocking {
        assertEquals(DetailsReason.NOT_TEXT, (stateOf("files/scan.pdf") as EditorState.Details).reason)
        assertEquals(DetailsReason.NOT_TEXT, (stateOf("latin1.txt") as EditorState.Details).reason)
    }

    @Test fun aLedgerFileThatIsNotUtf8IsNotOpenedForEditingButAUtf8OneIs() = runBlocking {
        val before = main().readBytes()
        assertTrue(stateOf("main.beancount") is EditorState.Editing)

        main().writeBytes("; caf".toByteArray() + byteArrayOf(0xE9.toByte(), 0x0A))
        val state = stateOf("main.beancount")

        assertEquals(DetailsReason.NOT_TEXT, (state as EditorState.Details).reason)
        assertTrue("the file is untouched", main().readBytes().contentEquals("; caf".toByteArray() + byteArrayOf(0xE9.toByte(), 0x0A)))
        assertTrue(before.isNotEmpty())
    }

    private suspend fun row(path: String, main: Boolean = false, ledger: Boolean = false) = FolderRow(
        FolderListing.list(projectDir, path.substringBeforeLast('/', ""))!!.first { it.relativePath == path },
        isMain = main,
        readByLedger = ledger,
    )

    private suspend fun problemAfter(act: () -> Unit): FileProblem {
        controller.clearProblem()
        act()
        return withTimeout(20_000) { controller.problem.first { it != null } }!!.problem
    }

    @Test fun aNewFileIsMadeEmptyAndOpened() = runBlocking {
        folder("notes")
        controller.createFile(id, "notes", "todo.txt")

        val state = withTimeout(20_000) { controller.state.first { it is EditorState.Editing } } as EditorState.Editing
        assertEquals("notes/todo.txt", state.file.relativePath)
        assertTrue(File(projectDir, "notes/todo.txt").readBytes().isEmpty())
        assertNotNull(app.journal.committed(id).firstOrNull())
    }

    @Test fun aNameThatIsTakenOrBadIsRefusedAndNothingIsMade() = runBlocking {
        folder("notes")
        assertEquals(FileProblem.NAME_EXISTS, problemAfter { controller.createFile(id, "notes", "README.TXT") })
        assertEquals(FileProblem.NAME_CHARS, problemAfter { controller.createFile(id, "notes", "a/b") })
        assertEquals(FileProblem.NAME_RESERVED, problemAfter { controller.createFolder(id, "notes", ".journal") })
        assertEquals(listOf("readme.txt"), File(projectDir, "notes").list()!!.toList())
    }

    @Test fun aNewFolderIsMade() = runBlocking {
        folder("")
        controller.createFolder(id, "", "archive")

        withTimeout(20_000) { while (!File(projectDir, "archive").isDirectory) delay(50) }
        assertTrue(File(projectDir, "archive").isDirectory)
    }

    @Test fun aDeletedFileGoesToTheTrashAndCanBeBroughtBackFromIt() = runBlocking {
        val before = File(projectDir, "notes/readme.txt").readBytes()
        controller.deleteFile(id, row("notes/readme.txt"))
        withTimeout(20_000) { while (File(projectDir, "notes/readme.txt").exists()) delay(50) }

        controller.showTrash(id)
        val item = withTimeout(20_000) { controller.trashed.first { it.isNotEmpty() } }.single()
        assertEquals("notes/readme.txt", item.relativePath)

        controller.restore(id, item)
        withTimeout(20_000) { while (!File(projectDir, "notes/readme.txt").exists()) delay(50) }
        assertArrayEquals(before, File(projectDir, "notes/readme.txt").readBytes())
        withTimeout(20_000) { controller.trashed.first { it.isEmpty() } }
        Unit
    }

    @Test fun aDeleteCanBeUndoneThroughTheWriter() = runBlocking {
        val before = File(projectDir, "notes/readme.txt").readBytes()
        controller.deleteFile(id, row("notes/readme.txt"))
        withTimeout(20_000) { while (File(projectDir, "notes/readme.txt").exists()) delay(50) }

        val undone = app.writer.undoLast(id)

        assertTrue("undo said $undone", undone is io.github.pintofi.beanbook.core.data.WriteResult.Committed)
        assertArrayEquals(before, File(projectDir, "notes/readme.txt").readBytes())
    }

    @Test fun theMainFileAndFilesTheLedgerReadsAreNotDeleted() = runBlocking {
        val main = FolderListing.list(projectDir, "")!!.first { it.name == main().name }
        assertEquals(FileProblem.IS_MAIN, problemAfter { controller.deleteFile(id, FolderRow(main, isMain = true)) })
        val read = row("notes/readme.txt", ledger = true)
        assertEquals(FileProblem.LEDGER_FILE, problemAfter { controller.deleteFile(id, read) })
        assertTrue(File(projectDir, "notes/readme.txt").exists())
    }

    @Test fun aFolderWithFilesIsNotDeletedButAnEmptyOneIs() = runBlocking {
        val notes = FolderListing.list(projectDir, "")!!.first { it.name == "notes" }
        assertEquals(FileProblem.NOT_EMPTY, problemAfter { controller.deleteFolder(id, notes) })
        File(projectDir, "empty").mkdir()
        val empty = FolderListing.list(projectDir, "")!!.first { it.name == "empty" }

        controller.deleteFolder(id, empty)

        withTimeout(20_000) { while (File(projectDir, "empty").exists()) delay(50) }
    }

    private suspend fun until(what: String, check: () -> Boolean) {
        withTimeout(20_000) { while (!check()) delay(50) }
        assertTrue(what, check())
    }

    @Test fun aCopyLeavesTheOriginalAndKeepsTheBytes() = runBlocking {
        val before = File(projectDir, "notes/readme.txt").readBytes()
        controller.transfer(id, row("notes/readme.txt"), "files", "readme copy.txt", copy = true)

        until("the copy exists") { File(projectDir, "files/readme copy.txt").exists() }
        assertArrayEquals(before, File(projectDir, "files/readme copy.txt").readBytes())
        assertArrayEquals(before, File(projectDir, "notes/readme.txt").readBytes())
    }

    @Test fun aMoveAndARenameLeaveOnlyTheNewPlace() = runBlocking {
        val before = File(projectDir, "notes/readme.txt").readBytes()
        controller.transfer(id, row("notes/readme.txt"), "files", "readme.txt", copy = false)
        until("moved") { File(projectDir, "files/readme.txt").exists() && !File(projectDir, "notes/readme.txt").exists() }
        assertArrayEquals(before, File(projectDir, "files/readme.txt").readBytes())

        controller.transfer(id, row("files/readme.txt"), "files", "notes.txt", copy = false)
        until("renamed") { File(projectDir, "files/notes.txt").exists() && !File(projectDir, "files/readme.txt").exists() }
        assertArrayEquals(before, File(projectDir, "files/notes.txt").readBytes())
    }

    @Test fun aMoveCanBeUndoneWithOneUndoThatPutsBothSidesBack() = runBlocking {
        val before = File(projectDir, "notes/readme.txt").readBytes()
        controller.transfer(id, row("notes/readme.txt"), "files", "moved.txt", copy = false)
        until("moved") { File(projectDir, "files/moved.txt").exists() && !File(projectDir, "notes/readme.txt").exists() }
        withTimeout(20_000) { app.undo.offer.first { it != null } }

        app.undo.undo {}

        until("put back") { File(projectDir, "notes/readme.txt").exists() && !File(projectDir, "files/moved.txt").exists() }
        assertArrayEquals(before, File(projectDir, "notes/readme.txt").readBytes())
    }

    @Test fun aBeancountFileTheLedgerDoesNotReadCanBeIncludedAndUndone() = runBlocking {
        put("files/extra.beancount", "2020-01-01 open Assets:Extra\n")
        val mainBefore = main().readText()

        controller.includeInMain(id, row("files/extra.beancount"))
        until("included") { main().readText().contains("include \"files/extra.beancount\"") }
        withTimeout(20_000) { app.undo.offer.first { it != null } }

        app.undo.undo {}
        until("taken out") { main().readText() == mainBefore }
    }

    @Test fun includingAFileTheMainFileAlreadyNamesIsSaidNotRepeated() = runBlocking {
        put("files/extra.beancount", "2020-01-01 open Assets:Extra\n")
        main().appendText("\ninclude \"files/extra.beancount\"\n")
        val before = main().readText()

        controller.includeInMain(id, row("files/extra.beancount"))

        until("said") { controller.problem.value?.problem == FileProblem.ALREADY_INCLUDED }
        assertEquals(before, main().readText())
    }

    @Test fun aMoveOrCopyToATakenNameIsRefusedAndNothingChanges() = runBlocking {
        put("files/readme.txt", "other")
        val source = row("notes/readme.txt")
        assertEquals(
            FileProblem.NAME_EXISTS,
            problemAfter { controller.transfer(id, source, "files", "README.txt", copy = true) },
        )
        assertEquals("other", File(projectDir, "files/readme.txt").readText())
        assertTrue(File(projectDir, "notes/readme.txt").exists())
    }

    @Test fun aFolderIsRenamedWithEverythingInItAndOneUndoBringsItBack() = runBlocking {
        put("notes/deep/a.txt", "a\r\n")
        File(projectDir, "notes/empty").mkdirs()
        val folderEntry = FolderListing.list(projectDir, "")!!.first { it.relativePath == "notes" }
        val before = File(projectDir, "notes/readme.txt").readBytes()

        controller.transferFolder(id, folderEntry, "files", "papers")
        until("moved") { File(projectDir, "files/papers/deep/a.txt").exists() && !File(projectDir, "notes").exists() }
        assertArrayEquals(before, File(projectDir, "files/papers/readme.txt").readBytes())
        assertTrue("an empty folder comes along", File(projectDir, "files/papers/empty").isDirectory)
        withTimeout(20_000) { app.undo.offer.first { it != null } }

        app.undo.undo {}

        until("put back") { File(projectDir, "notes/deep/a.txt").exists() && !File(projectDir, "files/papers").exists() }
        assertArrayEquals(before, File(projectDir, "notes/readme.txt").readBytes())
        assertTrue(File(projectDir, "notes/empty").isDirectory)
    }

    @Test fun aFolderIsNotMovedIntoItselfOrOntoATakenNameOrWithTheMainFileIn() = runBlocking {
        put("notes/deep/a.txt", "a")
        val notes = FolderListing.list(projectDir, "")!!.first { it.relativePath == "notes" }
        assertEquals(FileProblem.FOLDER_INTO_ITSELF, problemAfter { controller.transferFolder(id, notes, "notes/deep", "x") })
        assertEquals(FileProblem.NAME_EXISTS, problemAfter { controller.transferFolder(id, notes, "", "files") })
        val top = FolderListing.list(projectDir, "")!!
        assertTrue(top.any { it.relativePath == "notes" })
        // the ledger is read from a file inside this folder
        File(projectDir, "files/inc.beancount").writeText("; x\n")
        controller.showFolder(id, "", setOf(main().absolutePath, File(projectDir, "files/inc.beancount").absolutePath), emptySet()) { null }
        val files = top.first { it.relativePath == "files" }
        assertEquals(FileProblem.FOLDER_HAS_LEDGER_FILE, problemAfter { controller.transferFolder(id, files, "notes", "files2") })
        assertTrue(File(projectDir, "files/inc.beancount").exists())
    }

    @Test fun theMainFileAndLedgerFilesCannotBeMoved() = runBlocking {
        val main = FolderListing.list(projectDir, "")!!.first { it.name == main().name }
        val mainRow = FolderRow(main, isMain = true)
        assertEquals(FileProblem.IS_MAIN, problemAfter { controller.transfer(id, mainRow, "files", "x.beancount", false) })
        val read = row("notes/readme.txt", ledger = true)
        assertEquals(FileProblem.LEDGER_FILE, problemAfter { controller.transfer(id, read, "files", "x.txt", false) })
        assertTrue(File(projectDir, "notes/readme.txt").exists())
    }

    @Test fun aFileThatVanishedOpensAsGoneInsteadOfCrashing() = runBlocking {
        val entry = FolderListing.list(projectDir, "files")!!.first { it.name == "beangrow.pbtxt" }
        File(projectDir, "files/beangrow.pbtxt").delete()

        controller.close(id)
        controller.open(id, entry, emptySet())

        val state = withTimeout(20_000) { controller.state.first { it != EditorState.Idle } }
        assertEquals(DetailsReason.GONE, (state as EditorState.Details).reason)
    }

    private suspend fun editing(path: String) = stateOf(path) as EditorState.Editing

    private suspend fun settled() = withTimeout(20_000) {
        controller.message.first { it != null && !it.endsWith("…") }
    }

    @Test fun closingAFileNothingWasTypedIntoLeavesNoDraft() = runBlocking {
        val open = editing("files/beangrow.pbtxt")

        controller.updateText(id, open.text)
        controller.close(id)
        delay(1_000)

        assertNull(app.drafts.load(id, "files/beangrow.pbtxt"))
    }

    @Test fun closingAnEditedFileKeepsItsTypingAndLosesItsMessage() = runBlocking {
        val open = editing("files/beangrow.pbtxt")
        controller.updateText(id, open.text + "typed")
        controller.save(id) {}
        assertEquals("Saved.", settled())
        controller.updateText(id, open.text + "typed more")

        controller.close(id)
        delay(1_000)

        assertNull(controller.message.value)
        assertEquals(open.text + "typed more", app.drafts.load(id, "files/beangrow.pbtxt")?.text)
    }

    @Test fun aFileShownAsDetailsClosesWithoutBeingNamed() = runBlocking {
        stateOf("files/scan.pdf")

        controller.close()

        assertEquals(EditorState.Idle, controller.state.value)
    }

    @Test fun aDraftNothingWasTypedIntoIsDroppedEvenAfterTheFileChanged() = runBlocking {
        val file = File(projectDir, "files/beangrow.pbtxt")
        app.drafts.save(id, "files/beangrow.pbtxt", file.readText(), BackupArchive.sha256(file))
        file.appendText("changed elsewhere\n")

        val state = editing("files/beangrow.pbtxt")

        assertFalse(state.restoredDraft)
        assertEquals(file.readText(), state.text)
        assertNull(app.drafts.load(id, "files/beangrow.pbtxt"))
    }

    @Test fun discardingADraftOpensTheFileAfreshWithWhatIsOnDisk() = runBlocking {
        val first = editing("files/beangrow.pbtxt")
        controller.updateText(id, first.text + "typed")
        assertEquals("typing is not a new opening", first.opening, (controller.state.value as EditorState.Editing).opening)

        controller.discardDraft(id)
        // The editor takes the text again only for a new opening.
        val again = withTimeout(20_000) {
            controller.state.first { it is EditorState.Editing && it.opening != first.opening }
        } as EditorState.Editing

        assertEquals(first.text, again.text)
    }

    @Test fun typingPutBackWhileASaveRunsIsNotLost() = runBlocking {
        val state = editing("files/beangrow.pbtxt")
        val file = File(projectDir, "files/beangrow.pbtxt")
        controller.updateText(id, state.text + "added\n")

        controller.save(id) {}
        until("saving") { controller.message.value != null }
        controller.updateText(id, state.text)
        controller.close()
        // Not [settled]: a save that answered before the close leaves no message behind.
        until("the save answered") { controller.message.value?.endsWith("…") != true }

        until("written back as the draft") { app.drafts.load(id, "files/beangrow.pbtxt")?.text == state.text }
        assertTrue(file.readText().endsWith("added\n"))
    }

    @Test fun aSaveThatFinishesAfterItsFileWasClosedDoesNotOpenItAgain() = runBlocking {
        val open = editing("files/beangrow.pbtxt")
        controller.updateText(id, open.text + "typed")

        controller.save(id) {}
        controller.close(id)
        settled()

        assertEquals(EditorState.Idle, controller.state.value)
        assertEquals(open.text + "typed", File(projectDir, "files/beangrow.pbtxt").readText())
        delay(1_000)
        assertNull("the text is saved, so there is nothing to restore", app.drafts.load(id, "files/beangrow.pbtxt"))
    }

    @Test fun savingAConfigFileWritesItsExactBytesThroughTheWriterAndUndoCanTakeItBack() = runBlocking {
        val before = File(projectDir, "notes/readme.txt").readBytes()
        val state = stateOf("notes/readme.txt") as EditorState.Editing
        controller.updateText(id, state.text + "more\n")

        var saved = false
        controller.save(id) { saved = true }
        withTimeout(30_000) { while (!saved) delay(50) }

        val after = File(projectDir, "notes/readme.txt").readBytes()
        assertArrayEquals("line endings kept", (String(before) + "more\r\n").toByteArray(), after)
        assertNotNull(app.journal.committed(id).firstOrNull())
        assertEquals("Saved.", controller.message.value)
        val undone = app.writer.undoLast(id)
        assertTrue("undo said $undone", undone is io.github.pintofi.beanbook.core.data.WriteResult.Committed)
        assertArrayEquals(before, File(projectDir, "notes/readme.txt").readBytes())
    }
}
