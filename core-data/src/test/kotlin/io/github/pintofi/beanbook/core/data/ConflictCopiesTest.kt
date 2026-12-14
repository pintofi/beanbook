package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConflictCopiesTest {
    private val dir: File = Files.createTempDirectory("conflict-copies").toFile()

    @AfterTest fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun put(path: String, text: String) = File(dir, path).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    @Test fun `a copy with the same content is already kept`() {
        put("files/prices.beancount.conflict-100", "theirs")

        assertTrue(ConflictCopies.alreadyKept(dir, "files/prices.beancount", "theirs".toByteArray()))
    }

    @Test fun `a different version of the folder's file is not yet kept`() {
        put("files/prices.beancount.conflict-100", "theirs, earlier")

        assertFalse(ConflictCopies.alreadyKept(dir, "files/prices.beancount", "theirs, later".toByteArray()))
    }

    @Test fun `no copy at all, or a copy of another file, is not a match`() {
        put("files/other.beancount.conflict-100", "theirs")

        assertFalse(ConflictCopies.alreadyKept(dir, "files/prices.beancount", "theirs".toByteArray()))
        assertFalse(ConflictCopies.alreadyKept(dir, "nowhere/prices.beancount", "theirs".toByteArray()))
    }

    @Test fun `forgetting the sync records after a new folder is chosen leaves nothing to compare against`() {
        val workspace = ProjectWorkspace(dir)
        val state = MirrorState(workspace)
        state.write("p", mapOf("files/a.beancount" to "abc"))
        assertEquals(1, state.read("p").size)

        state.clear("p")

        assertTrue(state.read("p").isEmpty())
    }
}
