package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.DateStyle
import io.github.pintofi.beanbook.core.domain.Direction
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import io.github.pintofi.beanbook.core.domain.NumberStyle
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageLayoutStoreTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "layouts-${System.nanoTime()}").apply { mkdirs() }
    private val workspace = ProjectWorkspace(File(root, "app"))
    private val registry = ProjectRegistry(workspace, File(root, "state"))
    private val store = MessageLayoutStore(workspace)

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    private fun fileOf(id: String) = workspace.messageLayoutsDir.resolve(id)

    private val upi = MessageLayout(
        "HDFC UPI", "Rs.{amount} debited on {date} to {payee}", Direction.OUT, "INR", NumberStyle.DOT_DECIMAL,
        DateStyle.DAY_MONTH_NAME_YEAR, "Assets:Bank:HDFC",
    )
    private val credit = upi.copy(name = "Salary", direction = Direction.IN, enabled = false, bankAccount = "")

    @Test fun `layouts survive a save and a load, switches included`() {
        workspace.createProject("home", title = "Home")
        store.save("home", listOf(upi, credit))
        assertEquals(listOf(upi, credit), store.load("home"))
    }

    @Test fun `the styles that read any date and amount survive a save and a load`() {
        workspace.createProject("home", title = "Home")
        val all = listOf(DateStyle.BY_SHAPE, DateStyle.DAY_FIRST, DateStyle.MONTH_FIRST)
            .map { upi.copy(name = it.name, numbers = NumberStyle.BY_SHAPE, dates = it) }
        store.save("home", all)
        assertEquals(all, store.load("home"))
    }

    @Test fun `no layouts leaves no file`() {
        workspace.createProject("home", title = "Home")
        store.save("home", listOf(upi))
        assertTrue(fileOf("home").isFile)
        store.save("home", emptyList())
        assertFalse(fileOf("home").exists())
    }

    @Test fun `a damaged line is skipped and the rest are kept`() {
        val good = store.encode(listOf(upi))
        val text = "garbage\n" + good + "on\tX\tSIDEWAYS\tINR\tDOT_DECIMAL\tYEAR_MONTH_DAY\t\tRs {amount}\n" +
            "on\tNoAmount\tOUT\tINR\tDOT_DECIMAL\tYEAR_MONTH_DAY\t\tjust words\n"
        assertEquals(listOf(upi), store.decode(text))
    }

    @Test fun `a file with more layouts than the limit is cut at the limit`() {
        val many = (1..MessageLayouts.MAX_LAYOUTS + 5).map { upi.copy(name = "L$it") }
        assertEquals(MessageLayouts.MAX_LAYOUTS, store.decode(store.encode(many)).size)
    }

    @Test fun `layouts are per project`() {
        workspace.createProject("a", title = "A")
        workspace.createProject("b", title = "B")
        store.save("a", listOf(upi))
        assertEquals(emptyList(), store.load("b"))
    }

    @Test fun `a deleted project takes its layouts to the trash, and a new project of the name starts empty`() {
        workspace.createProject("books", title = "Books")
        store.save("books", listOf(upi))

        registry.moveToTrash("books")
        assertFalse(fileOf("books").exists(), "the layouts stayed behind")
        workspace.createProject("books", title = "New books")
        assertEquals(emptyList(), store.load("books"), "a new project inherited the old layouts")
    }

    @Test fun `restoring from the trash brings the layouts back, under the id it comes back as`() {
        workspace.createProject("books", title = "Books")
        store.save("books", listOf(upi))
        val trashed = registry.moveToTrash("books")
        workspace.createProject("books", title = "Another")

        val id = registry.restoreFromTrash(trashed)

        assertTrue(id != "books", "the id was taken, so it comes back as another")
        assertEquals(listOf(upi), store.load(id))
        assertEquals(emptyList(), store.load("books"))
    }

    @Test fun `deleting from the trash for good removes the layouts file too`() {
        workspace.createProject("gone", title = "Gone")
        store.save("gone", listOf(upi))
        val trashed = registry.moveToTrash("gone")
        assertEquals(1, root.walkTopDown().count { it.name.endsWith(".layouts") })

        registry.deleteFromTrash(trashed.name)

        assertEquals(0, root.walkTopDown().count { it.name.endsWith(".layouts") })
    }

    @Test fun `switching all layouts off keeps them, and none reads a message`() {
        workspace.createProject("home", title = "Home")
        store.save("home", listOf(upi, credit), enabled = false)
        assertFalse(store.isEnabled("home"))
        assertEquals(listOf(upi, credit), store.load("home"))
        assertEquals(emptyList(), store.active("home"))
        // A change to the list leaves the switch alone.
        store.save("home", listOf(upi))
        assertFalse(store.isEnabled("home"))
    }

    @Test fun `the switch stays off when the last layout goes`() {
        workspace.createProject("home", title = "Home")
        store.save("home", emptyList(), enabled = false)
        assertFalse(store.isEnabled("home"))
        store.save("home", emptyList(), enabled = true)
        assertTrue(store.isEnabled("home"))
        assertFalse(fileOf("home").exists())
    }
}
