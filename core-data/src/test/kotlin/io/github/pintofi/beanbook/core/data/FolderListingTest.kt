package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FolderListingTest {
    private val base: File = Files.createTempDirectory("folder-listing").toFile()
    private val project = File(base, "p").apply { mkdirs() }

    @AfterTest fun cleanUp() {
        base.deleteRecursively()
    }

    private fun put(path: String, text: String = "x") = File(project, path).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    @Test fun `folders come first and names sort without regard to case`() {
        put("b.beancount")
        put("A.txt")
        put("files/beangrow.pbtxt")
        put("Zed/x")

        val names = FolderListing.list(project, "")!!.map { it.name }

        assertEquals(listOf("files", "Zed", "A.txt", "b.beancount"), names)
    }

    @Test fun `a folder lists only its own files and gives each a path from the top`() {
        put("files/beangrow.pbtxt", "abc")
        put("files/prices/APL.beancount")
        put("main.beancount")

        val entries = FolderListing.list(project, "files")!!

        assertEquals(listOf("prices", "beangrow.pbtxt"), entries.map { it.name })
        assertEquals("files/beangrow.pbtxt", entries.last().relativePath)
        assertEquals(3L, entries.last().sizeBytes)
        assertTrue(entries.first().isFolder)
    }

    @Test fun `the app's own working folders and files are not shown`() {
        put(".journal/a")
        put(".snapshots/a")
        put(".cache/a")
        put("mirror-state")
        put("main.beancount")

        assertEquals(listOf("main.beancount"), FolderListing.list(project, "")!!.map { it.name })
    }

    @Test fun `temporary and conflict files are shown, because a person looks for them`() {
        put("files/a.beancount.conflict-100")
        put("files/b.tmp")

        assertEquals(
            listOf("a.beancount.conflict-100", "b.tmp"),
            FolderListing.list(project, "files")!!.map { it.name },
        )
    }

    @Test fun `a path that could leave the ledger's folder is refused`() {
        put("files/a")
        File(base, "secret.txt").writeText("no")

        assertNull(FolderListing.list(project, ".."))
        assertNull(FolderListing.list(project, "files/../.."))
        assertNull(FolderListing.list(project, "/etc"))
        assertNull(FolderListing.list(project, "files//a"))
        assertNull(FolderListing.list(project, "missing"))
    }

    @Test fun `a file is not a folder and a sibling with the same prefix is not inside`() {
        put("files/a")
        val sibling = File(base, "p-other").apply { mkdirs() }

        assertNull(FolderListing.list(project, "files/a"))
        assertFalse(FolderListing.isInside(project, sibling))
        assertTrue(FolderListing.isInside(project, File(project, "files/a")))
    }

    @Test fun `a link that points outside the ledger is left out`() {
        val outside = File(base, "outside.txt").apply { writeText("no") }
        put("main.beancount")
        val _ = runCatching { Files.createSymbolicLink(File(project, "link.txt").toPath(), outside.toPath()) }

        assertEquals(listOf("main.beancount"), FolderListing.list(project, "")!!.map { it.name })
    }

    @Test fun `names with spaces and newlines are listed as they are`() {
        put("my file.txt")
        put("two\nlines.txt")

        val names = FolderListing.list(project, "")!!.map { it.name }.toSet()
        assertEquals(setOf("my file.txt", "two\nlines.txt"), names)
    }

    @Test fun `text that is valid UTF-8 is text, with or without a byte order mark and when empty`() {
        val plain = put("a.txt", "naïve café 日本")
        val empty = put("b.txt", "")
        val mark = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x61)
        val bom = File(project, "c.txt").apply { writeBytes(mark) }

        assertTrue(FolderListing.isText(plain, 1_000))
        assertTrue(FolderListing.isText(empty, 1_000))
        assertTrue(FolderListing.isText(bom, 1_000))
    }

    @Test fun `bytes that are not UTF-8, a NUL byte, or too much are not text`() {
        val latin1 = File(project, "l.txt").apply { writeBytes(byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte())) }
        val binary = File(project, "b.bin").apply { writeBytes(byteArrayOf(0x25, 0x50, 0x00, 0x46)) }
        val big = put("big.txt", "x".repeat(2_000))

        assertFalse(FolderListing.isText(latin1, 1_000))
        assertFalse(FolderListing.isText(binary, 1_000))
        assertFalse(FolderListing.isText(big, 1_000))
        assertFalse(FolderListing.isText(File(project, "gone.txt"), 1_000))
    }

    @Test fun `a folder of five thousand files is listed whole and quickly`() {
        repeat(5_000) { put("prices/P$it.beancount") }

        val start = System.nanoTime()
        val entries = FolderListing.list(project, "prices")!!
        val seconds = (System.nanoTime() - start) / 1e9

        assertEquals(5_000, entries.size)
        assertTrue(seconds < 5, "took $seconds s")
    }

    @Test fun `folders lists every folder from the top without the app's own`() {
        put("files/prices/APL.beancount")
        put("notes/a.txt")
        put(".journal/x")

        assertEquals(listOf("", "files", "files/prices", "notes"), FolderListing.folders(project))
    }
}
