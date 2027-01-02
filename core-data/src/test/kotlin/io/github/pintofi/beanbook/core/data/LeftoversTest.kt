package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LeftoversTest {
    private val dir: File = Files.createTempDirectory("leftovers").toFile()
    private val now = 10_000_000_000L

    @AfterTest fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun put(path: String, text: String = "x", modified: Long = 0L): File =
        File(dir, path).also { it.parentFile.mkdirs(); it.writeText(text); it.setLastModified(modified) }

    private fun found() = Leftovers.find(dir, now).associate { it.relativePath to it.kind }

    @Test fun `only things the app left behind are listed`() {
        put("main.beancount", "a")
        put("files/notes.txt")
        put("files/a.beancount.bbtmp", modified = 1)
        put("files/b.bbtmp", modified = 1)
        put("main.beancount.picklecache")
        put("plugins/__pycache__/p.pyc")

        assertEquals(
            mapOf(
                "files/a.beancount.bbtmp" to Leftovers.Kind.INTERRUPTED_WRITE,
                "files/b.bbtmp" to Leftovers.Kind.INTERRUPTED_WRITE,
                "main.beancount.picklecache" to Leftovers.Kind.LOAD_CACHE,
                "plugins/__pycache__" to Leftovers.Kind.BYTECODE,
            ),
            found(),
        )
    }

    @Test fun `a file the person could have named is never a leftover, however old`() {
        put("files/trip.part", modified = 1)
        put("files/notes.tmp", modified = 1)
        put("files/a.restore", modified = 1)

        assertTrue(found().isEmpty())
    }

    @Test fun `a write that may still be happening is not a leftover`() {
        put("files/a.bbtmp", modified = now - 1_000)

        assertTrue(found().isEmpty())
    }

    @Test fun `a conflict copy is listed only when it is the same as its file`() {
        put("main.beancount", "same")
        put("main.beancount.conflict-1760000000", "same")
        put("files/t.beancount", "mine")
        put("files/t.beancount.conflict-1760000001", "theirs")
        put("files/orphan.beancount.conflict-1760000002", "alone")

        assertEquals(mapOf("main.beancount.conflict-1760000000" to Leftovers.Kind.SAME_CONFLICT_COPY), found())
    }

    @Test fun `remove takes away only what is still listed`() {
        put("files/a.bbtmp", modified = 1)
        put("files/mine.txt")
        val items = Leftovers.find(dir, now) + Leftovers.Item("files/mine.txt", Leftovers.Kind.LOAD_CACHE, 1)

        assertEquals(1, Leftovers.remove(dir, items, now))
        assertTrue(File(dir, "files/mine.txt").exists())
        assertTrue(!File(dir, "files/a.bbtmp").exists())
    }

    @Test fun `a link out of the folder is never followed`() {
        val outside = Files.createTempDirectory("outside").toFile()
        File(outside, "x.bbtmp").also { it.writeText("x"); it.setLastModified(1) }
        Files.createSymbolicLink(File(dir, "link").toPath(), outside.toPath())

        try {
            assertTrue(found().isEmpty())
        } finally {
            outside.deleteRecursively()
        }
    }
}
