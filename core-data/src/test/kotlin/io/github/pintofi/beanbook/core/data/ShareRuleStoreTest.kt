package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.ShareRuleSet
import io.github.pintofi.beanbook.core.domain.ShareRules
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShareRuleStoreTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "sharerules-${System.nanoTime()}").apply { mkdirs() }
    private val workspace = ProjectWorkspace(File(root, "app"))
    private val registry = ProjectRegistry(workspace, File(root, "state"))
    private val store = ShareRuleStore(workspace)

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    private fun fileOf(id: String) = workspace.shareRulesDir.resolve(id)

    @Test fun `rules and the switch survive a save and a load`() {
        workspace.createProject("home", title = "Home")
        val set = ShareRuleSet(
            listOf(ShareRule("Zomato", "Expenses:Food"), ShareRule("Uber", "Expenses:Travel", enabled = false)),
            enabled = false,
        )
        store.save("home", set)
        assertEquals(set, store.load("home"))
    }

    @Test fun `no rules and the switch on leaves no file`() {
        workspace.createProject("home", title = "Home")
        store.save("home", ShareRuleSet(listOf(ShareRule("a", "Expenses:A"))))
        assertTrue(fileOf("home").isFile)
        store.save("home", ShareRuleSet())
        assertFalse(fileOf("home").exists())
        assertEquals(ShareRuleSet(), store.load("home"))
    }

    @Test fun `a damaged line is skipped and the rest are kept`() {
        val text = "garbage\non\tZomato\tExpenses:Food\non\t\tExpenses:Empty\n" +
            "on\tx\tnotanaccount\noff\tUber\tExpenses:Travel\n"
        assertEquals(
            listOf(ShareRule("Zomato", "Expenses:Food"), ShareRule("Uber", "Expenses:Travel", enabled = false)),
            store.decode(text).rules,
        )
    }

    @Test fun `a file with more rules than the limit is cut at the limit`() {
        val text = (1..ShareRules.MAX_RULES + 20).joinToString("") { "on\trule $it\tExpenses:A\n" }
        assertEquals(ShareRules.MAX_RULES, store.decode(text).rules.size)
    }

    @Test fun `rules are per project`() {
        workspace.createProject("a", title = "A")
        workspace.createProject("b", title = "B")
        store.save("a", ShareRuleSet(listOf(ShareRule("x", "Expenses:X"))))
        assertEquals(ShareRuleSet(), store.load("b"))
    }

    @Test fun `a deleted project takes its rules to the trash, and a new project of the name starts empty`() {
        workspace.createProject("books", title = "Books")
        store.save("books", ShareRuleSet(listOf(ShareRule("Zomato", "Expenses:Food"))))

        registry.moveToTrash("books")
        assertFalse(fileOf("books").exists(), "the rules stayed behind")
        workspace.createProject("books", title = "New books")
        assertEquals(ShareRuleSet(), store.load("books"), "a new project inherited the old rules")
    }

    @Test fun `restoring from the trash brings the rules back, under the id it comes back as`() {
        workspace.createProject("books", title = "Books")
        val set = ShareRuleSet(listOf(ShareRule("Zomato", "Expenses:Food")))
        store.save("books", set)
        val trashed = registry.moveToTrash("books")
        workspace.createProject("books", title = "Another")

        val id = registry.restoreFromTrash(trashed)

        assertTrue(id != "books", "the id was taken, so it comes back as another")
        assertEquals(set, store.load(id))
        assertEquals(ShareRuleSet(), store.load("books"))
    }

    @Test fun `deleting from the trash for good removes the rules file too`() {
        workspace.createProject("gone", title = "Gone")
        store.save("gone", ShareRuleSet(listOf(ShareRule("a", "Expenses:A"))))
        val trashed = registry.moveToTrash("gone")
        assertEquals(1, root.walkTopDown().count { it.name.endsWith(".sharerules") })

        registry.deleteFromTrash(trashed.name)

        assertEquals(0, root.walkTopDown().count { it.name.endsWith(".sharerules") })
    }
}
