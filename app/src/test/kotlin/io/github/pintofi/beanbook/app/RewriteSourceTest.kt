package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.core.data.LedgerValidator
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.data.ProjectWriter
import io.github.pintofi.beanbook.core.data.WriteJournal
import io.github.pintofi.beanbook.core.data.WriteResult
import io.github.pintofi.beanbook.core.domain.EntrySlices
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlinx.coroutines.runBlocking

/** The app's own rewrites of a ledger file: a save landing between the read and the write is never lost. */
class RewriteSourceTest {
    private val root = Files.createTempDirectory("rewrite").toFile()
    private val workspace = ProjectWorkspace(root).apply { createProject("p", title = "P") }
    private val alwaysValid = LedgerValidator { Result.success(emptyList()) }
    private val writer = ProjectWriter(workspace, WriteJournal(workspace), alwaysValid)
    private val file = File(workspace.projectDir("p"), "files/transactions.beancount")

    private val first = "2026-01-01 * \"One\"\n  Assets:A  1 USD\n  Income:B\n\n"
    private val second = "2026-01-02 * \"Two\"\n  Assets:A  2 USD\n  Income:B\n\n"
    private val saved = "2025-12-31 open Assets:Saved\n\n"

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    private fun entry(text: String, startLine: Int): EntrySlices.Slice =
        checkNotNull(EntrySlices.at(EntrySlices.linesOf(text), startLine))

    @Test fun `a document rewrite is refused when the file was saved after it was read`(): Unit = runBlocking {
        file.writeText("2026-01-01 document Assets:A \"scans/a.pdf\"\n")
        val rewrite = checkNotNull(findDocumentDirective(workspace.projectDir("p"), "scans/a.pdf") { text, named ->
            text.replace(named, "scans/b.pdf").takeIf { named in text }
        })
        file.appendText(saved)

        assertIs<WriteResult.Refused>(writer.save("p", rewrite, "refile-document"))

        assertEquals("2026-01-01 document Assets:A \"scans/a.pdf\"\n$saved", file.readText())
    }

    @Test fun `a file that is not UTF-8 is not rewritten`(): Unit = runBlocking {
        val before = "2026-01-01 document Assets:A \"a.pdf\" ; caf".toByteArray() + byteArrayOf(0xE9.toByte(), 10)
        file.writeBytes(before)
        val rewrite = checkNotNull(findDocumentDirective(workspace.projectDir("p"), "a.pdf") { text, named ->
            text.replace(named, "b.pdf").takeIf { named in text }
        })

        assertIs<WriteResult.Refused>(writer.save("p", rewrite, "refile-document"))

        assertContentEquals(before, file.readBytes())
    }

    @Test fun `deleting several entries refuses lines that have moved since they were found`() {
        val found = listOf(entry(first + second, 1))
        file.writeText(saved + first + second)

        assertFailsWith<IllegalStateException> { withoutEntries(file, found) }
    }

    @Test fun `deleting several entries is refused when the file was saved after it was read`(): Unit = runBlocking {
        file.writeText(first + second)
        val rewrite = withoutEntries(file, listOf(entry(first + second, 1)))
        file.appendText(saved)

        assertIs<WriteResult.Refused>(writer.save("p", rewrite, "delete-entries"))

        assertEquals(first + second + saved, file.readText())
    }

    @Test fun `the hash for deleting one entry is taken before the file is read`(): Unit = runBlocking {
        file.writeText(first)
        val before = WriteJournal.sha256(file)

        val (sha, _) = hashedThenRead(file) { file.appendText(saved) }

        assertEquals(before, sha)
    }

    @Test fun `a rename is refused when the file was saved after it was read`(): Unit = runBlocking {
        val main = workspace.mainFile("p")
        val (sha, updated) = retitled(main, "New name", read = { it.readBytes().also { _ -> main.appendText(saved) } })

        assertIs<WriteResult.Refused>(writer.replace("p", main, sha, updated, "rename-project"))
    }
}
