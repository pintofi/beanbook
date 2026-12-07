package io.github.pintofi.beanbook.core.data

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The entry being typed survives the app being killed, as typed, and goes when the entry or the project does. */
class EntryDraftStoreTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "entrydraft-${System.nanoTime()}").apply { mkdirs() }
    private val workspace = ProjectWorkspace(File(root, "app"))
    private val registry = ProjectRegistry(workspace, File(root, "state"))
    private val store = EntryDraftStore(workspace)

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    private val draft = EntryDraft(
        date = "2026-12-07", flag = "!", payee = "Corner\tgrocer", narration = "Weekly \\ shop\nline two",
        commodity = "EUR", tags = listOf("food"), links = listOf("lease-1"),
        metadata = listOf("trip" to "a\tb"),
        postings = listOf(
            EntryDraft.Posting("Expenses:Food", "12.", "", "{1 USD}"),
            EntryDraft.Posting("Assets:Ca", "", "USD", ""),
        ),
    )

    @Test
    fun `what was typed comes back exactly, half-typed amounts and awkward characters included`() {
        workspace.createProject("books", title = "books")
        store.save("books", draft)

        assertEquals(draft, EntryDraftStore(workspace).load("books"))
    }

    @Test
    fun `a draft with nothing typed is not kept, and clearing removes the file`() {
        workspace.createProject("books", title = "books")
        store.save("books", draft)
        store.save(
            "books",
            draft.copy(
                payee = "", narration = "", tags = emptyList(), links = emptyList(),
                metadata = emptyList(), postings = emptyList(),
            ),
        )
        assertNull(store.load("books"))

        store.save("books", draft)
        store.clear("books")
        assertFalse(workspace.entryDraftsDir.resolve("books").exists())
    }

    @Test
    fun `a file this version cannot read is no draft`() {
        workspace.createProject("books", title = "books")
        workspace.entryDraftsDir.mkdirs()
        workspace.entryDraftsDir.resolve("books").writeText("v9\ndate\tx\n")
        assertNull(store.load("books"))
    }

    @Test
    fun `it stays out of the project folder and goes with the project`() {
        workspace.createProject("books", title = "books")
        store.save("books", draft)
        assertTrue(workspace.projectDir("books").walkTopDown().none { it.isFile && "Corner" in it.readText() })

        registry.moveToTrash("books")

        assertNull(store.load("books"))
    }
}
