package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FileTrashTest {
    private val root: File = Files.createTempDirectory("file-trash").toFile()
    private val workspace = ProjectWorkspace(root)
    private val trash = FileTrash(workspace)

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun `a kept file is listed with its path and comes back byte for byte`() {
        val bytes = byteArrayOf(1, 2, 0, -1)
        val item = trash.keep("p", "files/beangrow.pbtxt", bytes)

        val listed = trash.items("p")

        assertEquals(listOf("files/beangrow.pbtxt"), listed.map { it.relativePath })
        assertContentEquals(bytes, trash.read(listed.single()))
        assertEquals(item.stamp, listed.single().stamp)
    }

    @Test fun `the trash sits outside the ledger folder`() {
        trash.keep("p", "a.txt", byteArrayOf(1))

        assertTrue(!workspace.fileTrashDir.canonicalPath.startsWith(workspace.projectsDir.canonicalPath))
    }

    @Test fun `anything older than thirty days is dropped, anything newer is kept`() {
        val old = File(workspace.fileTrashDir, "p/${System.currentTimeMillis() - 31L * 24 * 3600 * 1000}-1/old.txt")
        old.parentFile.mkdirs()
        old.writeText("old")
        trash.keep("p", "new.txt", byteArrayOf(1))

        assertEquals(listOf("new.txt"), trash.items("p").map { it.relativePath })
    }

    @Test fun `forgetting and emptying remove what was kept`() {
        val first = trash.keep("p", "a.txt", byteArrayOf(1))
        trash.keep("p", "b.txt", byteArrayOf(2))

        trash.forget(first)
        assertEquals(listOf("b.txt"), trash.items("p").map { it.relativePath })

        trash.empty("p")
        assertTrue(trash.items("p").isEmpty())
    }
}
