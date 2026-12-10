package io.github.pintofi.beanbook.core.data

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which file each kind of entry goes to: kept outside the project, any file name, and carried with the project. */
class EntryFileDefaultsTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "entryfiles-${System.nanoTime()}").apply { mkdirs() }
    private val workspace = ProjectWorkspace(File(root, "app"))
    private val registry = ProjectRegistry(workspace, File(root, "state"))
    private val defaults = EntryFileDefaults(workspace)

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun `a default is kept per project and kind, outside the project folder, under any file name`() {
        workspace.createProject("books", title = "books")
        defaults.set("books", "TRANSACTION", "ledgers/2027.bean")
        defaults.set("books", "COMMODITY", "money.txt")

        assertEquals(mapOf("TRANSACTION" to "ledgers/2027.bean", "COMMODITY" to "money.txt"), defaults.load("books"))
        assertTrue(workspace.projectDir("books").walkTopDown().none { "2027.bean" in it.readTextOrEmpty() })
        defaults.set("books", "COMMODITY", null)
        assertEquals(mapOf("TRANSACTION" to "ledgers/2027.bean"), defaults.load("books"))
    }

    @Test
    fun `the accounts kind is kept, and a kind from a newer build is skipped`() {
        workspace.createProject("books", title = "books")
        defaults.set("books", "ACCOUNT", "accounts/main.bean")
        assertEquals(mapOf("ACCOUNT" to "accounts/main.bean"), defaults.load("books"))
        assertEquals("ACCOUNT\taccounts/main.bean\n", defaults.encode(defaults.load("books")))
        assertEquals(
            mapOf("ACCOUNT" to "a.bean"),
            defaults.decode("ACCOUNT\ta.bean\nFUTURE\tx.bean\n"),
        )
    }

    private fun File.readTextOrEmpty() = if (isFile) readText() else ""

    @Test
    fun `a kind or path that cannot be used is refused, and a damaged file is read as far as it goes`() {
        workspace.createProject("books", title = "books")
        assertFailsWith<IllegalArgumentException> { defaults.set("books", "OPEN", "x.bean") }
        assertFailsWith<IllegalArgumentException> { defaults.set("books", "NOTE", "../x.bean") }

        workspace.entryFilesDir.mkdirs()
        workspace.entryFilesDir.resolve("books").writeText("NOTE\tgood.bean\nNOTE2\tx\nPAD\t../bad\nnonsense\n")
        assertEquals(mapOf("NOTE" to "good.bean"), defaults.load("books"))
    }

    @Test
    fun `the defaults move with the project to the trash and back, and are deleted with it`() {
        workspace.createProject("books", title = "books")
        defaults.set("books", "NOTE", "notes.bean")
        val trashed = registry.moveToTrash("books")
        assertTrue(defaults.load("books").isEmpty(), "they stayed behind")

        workspace.createProject("books", title = "Another")
        val id = registry.restoreFromTrash(trashed)
        assertEquals(mapOf("NOTE" to "notes.bean"), defaults.load(id))
        assertTrue(defaults.load("books").isEmpty(), "the new project inherited them")

        defaults.set(id, "PAD", "p.bean")
        val again = registry.moveToTrash(id)
        registry.deleteFromTrash(again.name)
        assertFalse(File(again.parentFile, again.name + ".entryfiles").exists())
    }

    @Test
    fun `replace keeps only what can be used`() {
        workspace.createProject("books", title = "books")
        defaults.replace("books", mapOf("NOTE" to "n.bean", "PAD" to "../x", "WHAT" to "y"))
        assertEquals(mapOf("NOTE" to "n.bean"), defaults.load("books"))
    }
}
