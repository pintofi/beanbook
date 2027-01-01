package io.github.pintofi.beanbook.app.mirror

import io.github.pintofi.beanbook.core.data.LedgerValidator
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.data.ProjectWriter
import io.github.pintofi.beanbook.core.data.WriteJournal
import io.github.pintofi.beanbook.core.data.WriteResult
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorApplyTest {

    @Test fun `a file that throws does not stop the next one, and is named`() = runBlocking {
        val done = mutableListOf<String>()
        val failed = MirrorApply.each(listOf("a", "b", "c"), { it }) {
            if (it == "b") error("disk full")
            done += it
        }
        assertEquals(listOf("a", "c"), done)
        assertEquals(listOf("b: disk full"), failed)
    }

    @Test fun `a lost folder ends the pass`() {
        assertThrows(SecurityException::class.java) {
            runBlocking { MirrorApply.each(listOf("a"), { it }) { throw SecurityException("grant revoked") } }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { MirrorApply.each(listOf("a"), { it }) { error("that folder is no longer reachable") } }
        }
    }

    @Test fun `a ledger folder that is gone is not read as every file deleted`() {
        // Read as empty, every synced file would be removed from the person's folder.
        val gone = File(createTempDirectory("mirror-gone").toFile(), "books")
        assertThrows(IllegalStateException::class.java) { MirrorApply.projectFiles(gone) }
    }

    @Test fun `a pull does not overwrite an edit made after the pass compared the two sides`() = runBlocking {
        val root = createTempDirectory("mirror-pull").toFile()
        val workspace = ProjectWorkspace(root)
        val writer = ProjectWriter(workspace, WriteJournal(workspace), LedgerValidator { Result.success(emptyList()) })
        workspace.createProject("books", title = "Books")
        val target = workspace.projectDir("books").resolve("notes.txt").apply { writeText("synced\n") }
        val planned = WriteJournal.sha256(target)

        target.writeText("edited meanwhile\n")
        val refused = MirrorApply.pullIn(writer, "books", target, planned, "theirs\n".toByteArray())

        assertTrue("$refused", refused is WriteResult.Refused)
        assertEquals("edited meanwhile\n", target.readText())

        val now = WriteJournal.sha256(target)
        val done = MirrorApply.pullIn(writer, "books", target, now, "theirs\n".toByteArray())

        assertTrue("$done", done is WriteResult.Committed)
        assertEquals("theirs\n", target.readText())
        root.deleteRecursively()
        Unit
    }

    @Test fun `the plugins folder is not among the files mirrored`() {
        val root = createTempDirectory("mirror-plugins").toFile()
        root.resolve("main.beancount").writeText("")
        root.resolve("plugins").mkdirs()
        root.resolve("plugins/installed.json").writeText("{}")

        assertEquals(listOf("main.beancount"), MirrorApply.projectFiles(root))
        root.deleteRecursively()
        Unit
    }
}
