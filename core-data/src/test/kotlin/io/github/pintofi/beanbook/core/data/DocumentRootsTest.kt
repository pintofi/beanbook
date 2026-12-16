package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The documents folder a ledger names is there before Beancount looks for it. */
class DocumentRootsTest {

    private val root: File = Files.createTempDirectory("roots").toFile()

    @AfterTest
    fun cleanUp() = root.deleteRecursively().let { }

    /** The sample ledger, copied as it is, with no documents folder. */
    private fun sampleLedger(): File {
        val fixture = File("../fixtures/sample-ledger")
        assertTrue(fixture.isDirectory, "fixtures/sample-ledger is missing from the repository")
        val project = File(root, "sample")
        fixture.copyRecursively(project)
        File(project, "documents").deleteRecursively()
        return File(project, "main.beancount")
    }

    @Test
    fun `the sample ledger gets the documents folder its option names`() {
        val main = sampleLedger()

        val created = DocumentRoots.ensure(main)

        assertEquals(listOf("documents"), created)
        assertTrue(File(main.parentFile, "documents").isDirectory)
    }

    @Test
    fun `an existing folder is left alone and nothing is reported`() {
        val main = sampleLedger()
        val folder = File(main.parentFile, "documents").apply { mkdirs() }
        File(folder, "receipt.pdf").writeText("kept")

        assertEquals(emptyList(), DocumentRoots.ensure(main))
        assertEquals("kept", File(folder, "receipt.pdf").readText())
    }

    @Test
    fun `no ledger file changes`() {
        val main = sampleLedger()
        val before = main.parentFile.walkTopDown().filter { it.isFile }
            .associate { it.relativeTo(main.parentFile).path to it.readBytes().toList() }

        DocumentRoots.ensure(main)

        val after = main.parentFile.walkTopDown().filter { it.isFile }
            .associate { it.relativeTo(main.parentFile).path to it.readBytes().toList() }
        assertEquals(before, after)
    }

    @Test
    fun `a root outside the project is never created`() {
        val project = File(root, "p").apply { mkdirs() }
        val main = File(project, "main.beancount")
        main.writeText("option \"documents\" \"../elsewhere\"\n")

        assertEquals(emptyList(), DocumentRoots.ensure(main))
        assertFalse(File(root, "elsewhere").exists())
    }

    @Test
    fun `a commented-out option asks for nothing`() {
        val project = File(root, "p").apply { mkdirs() }
        val main = File(project, "main.beancount")
        main.writeText("; option \"documents\" \"receipts\"\n")

        assertEquals(emptyList(), DocumentRoots.ensure(main))
        assertFalse(File(project, "receipts").exists())
    }

    @Test
    fun `several roots, nested ones included`() {
        val project = File(root, "p").apply { mkdirs() }
        val main = File(project, "main.beancount")
        main.writeText("option \"documents\" \"docs/a\"\noption \"documents\" \"b\"\n")

        assertEquals(listOf("docs/a", "b"), DocumentRoots.ensure(main))
    }

    private fun main(text: String): File {
        val project = File(root, "projects/p").apply { mkdirs() }
        return File(project, "main.beancount").apply { writeText(text) }
    }

    @Test
    fun `new documents go where the ledger says, and to documents when it says nothing`() {
        assertEquals("documents", DocumentRoots.storeRoot(main("option \"title\" \"x\"\n")))
        assertEquals("files/documents", DocumentRoots.storeRoot(main("option \"documents\" \"files/documents\"\n")))
    }

    @Test
    fun `a folder outside the project is never used`() {
        assertEquals("documents", DocumentRoots.storeRoot(main("option \"documents\" \"../elsewhere\"\n")))
    }

    @Test
    fun `a ledger in a subfolder names its folder from the project's top`() {
        val sub = File(root, "projects/p/books").apply { mkdirs() }
        val file = File(sub, "main.beancount").apply { writeText("option \"documents\" \"docs\"\n") }

        assertEquals("books/docs", DocumentRoots.storeRoot(file))
    }
}
