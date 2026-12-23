package io.github.pintofi.beanbook.core.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FolderSearchTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun put(path: String, text: String) = File(tmp.root, path).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    @Test fun `finds lines in every text file with their number, ignoring case`() {
        put("main.beancount", "option \"title\" \"x\"\n2020-01-01 open Assets:Cash\n")
        put("notes/a.txt", "first\nSecond CASH line\n")
        val found = FolderSearch.search(tmp.root, "cash", emptySet())
        assertEquals(
            listOf("main.beancount:2", "notes/a.txt:2"),
            found.hits.map { "${it.relativePath}:${it.line}" }.sorted(),
        )
        assertFalse(found.truncated)
    }

    @Test fun `skips binary files, conflict copies, hidden folders and other files over a megabyte`() {
        File(tmp.root, "scan.pdf").writeBytes(byteArrayOf(0x63, 0, 0x61, 0x73, 0x68))
        put("a.beancount.conflict-123", "cash\n")
        put(".journal/x.txt", "cash\n")
        put("big.txt", "cash " + "x".repeat(1_100_000))
        val main = put("main.beancount", "cash " + "x".repeat(1_100_000))
        val found = FolderSearch.search(tmp.root, "cash", setOf(main.canonicalPath))
        assertEquals(listOf("main.beancount"), found.hits.map { it.relativePath })
        assertTrue(found.hits.single().snippet.length <= 120)
    }

    @Test fun `stops at the hit limit and says so`() {
        put("a.txt", "cash\n".repeat(FolderSearch.MAX_HITS + 5))
        val found = FolderSearch.search(tmp.root, "cash", emptySet())
        assertEquals(FolderSearch.MAX_HITS, found.hits.size)
        assertTrue(found.truncated)
    }

    @Test fun `an empty query finds nothing`() {
        put("a.txt", "cash\n")
        assertTrue(FolderSearch.search(tmp.root, "  ", emptySet()).hits.isEmpty())
    }
}
