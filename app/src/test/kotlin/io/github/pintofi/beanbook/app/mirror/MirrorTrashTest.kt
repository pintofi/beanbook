package io.github.pintofi.beanbook.app.mirror

import io.github.pintofi.beanbook.core.data.MirrorAction
import io.github.pintofi.beanbook.core.data.MirrorPlan
import io.github.pintofi.beanbook.core.data.MirrorState
import io.github.pintofi.beanbook.core.data.ProjectRegistry
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** A ledger's mirror goes to the trash with it: a later ledger with the same id must not inherit it. */
class MirrorTrashTest {

    private val root = createTempDirectory("mirror-trash").toFile()
    private val workspace = ProjectWorkspace(File(root, "app"))
    private val stateDir = File(root, "state")
    private val registry = ProjectRegistry(workspace, stateDir)

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    private fun mirrored(id: String) {
        workspace.createProject(id, title = id)
        MirrorSettings(stateDir).run {
            use(id)
            setFolder("content://tree/$id")
            setEnabled(true)
            recordPass(1_000)
        }
        MirrorHistory(stateDir).run {
            use(id)
            record(listOf(MirrorHistoryEntry(1_000, MirrorHistoryEntry.Kind.SENT, "main.beancount")))
        }
        MirrorState(workspace).write(id, mapOf("main.beancount" to "abc"))
    }

    private fun settings(id: String) = MirrorSettings(stateDir).apply { use(id) }

    private fun history(id: String) = MirrorHistory(stateDir).apply { use(id) }.entries.value

    private fun assertNoMirror(id: String) {
        assertNull(settings(id).folderUri())
        assertFalse(settings(id).enabled())
        assertNull(settings(id).lastPassAt())
        assertTrue(history(id).isEmpty())
        assertTrue(MirrorState(workspace).read(id).isEmpty())
    }

    @Test
    fun `a new ledger with a trashed ledger's id has no mirror`() {
        mirrored("books")

        registry.moveToTrash("books")
        workspace.createProject("books", title = "New books")

        assertNoMirror("books")
    }

    @Test
    fun `a restored ledger has its mirror folder again, and no record of what was synced`() {
        mirrored("books")

        val id = registry.restoreFromTrash(registry.moveToTrash("books"))

        assertEquals("content://tree/books", settings(id).folderUri())
        assertTrue(settings(id).enabled())
        assertEquals(1, history(id).size)
        // An old record beside a folder that changed meanwhile would push or pull without asking.
        assertTrue(MirrorState(workspace).read(id).isEmpty())
    }

    @Test
    fun `the mirror follows a ledger restored under another id`() {
        mirrored("books")
        val trashed = registry.moveToTrash("books")
        workspace.createProject("books", title = "Another")

        val id = registry.restoreFromTrash(trashed)

        assertEquals("content://tree/books", settings(id).folderUri())
        assertNoMirror("books")
    }

    @Test
    fun `restoring replaces mirror leftovers under the same id`() {
        mirrored("books")
        val trashed = registry.moveToTrash("books")
        File(stateDir, "mirror-folder-books").writeText("content://tree/stale")
        MirrorState(workspace).write("books", mapOf("main.beancount" to "stale"))

        registry.restoreFromTrash(trashed)

        assertEquals("content://tree/books", settings("books").folderUri())
        assertTrue(MirrorState(workspace).read("books").isEmpty())
        assertEquals(emptyList<String>(), File(stateDir, "trash").list().orEmpty().toList())
    }

    @Test
    fun `mirror settings left with no ledger are gone before a new one can take the id`() {
        mirrored("books")
        // What the trash used to leave: the settings and the record, and no project.
        workspace.projectDir("books").deleteRecursively()

        ProjectRegistry(workspace, stateDir)
        workspace.createProject("books", title = "New books")

        assertNoMirror("books")
    }

    @Test
    fun `settings left live by an earlier trashing go back to the trashed ledger`() {
        mirrored("books")
        val trashed = registry.moveToTrash("books")
        // The old layout: the settings and the record still under the id.
        listOf("mirror-folder", "mirror-enabled", "mirror-last-pass", "mirror-history").forEach {
            assertTrue(File(trashed.parentFile, "${trashed.name}.$it").renameTo(File(stateDir, "$it-books")))
        }
        MirrorState(workspace).write("books", mapOf("main.beancount" to "abc"))

        val next = ProjectRegistry(workspace, stateDir)

        assertNoMirror("books")
        next.restoreFromTrash(trashed)
        assertEquals("content://tree/books", settings("books").folderUri())
        assertTrue(settings("books").enabled())
        assertTrue(MirrorState(workspace).read("books").isEmpty())
    }

    /** Runs [block] with a trash nothing can be moved into, as on a full or failing disk. */
    private fun withTrashThatTakesNothing(block: () -> Unit) {
        val trash = File(stateDir, "trash")
        assertTrue(trash.setWritable(false))
        try {
            assertThrows(java.io.IOException::class.java) { File(trash, "probe").createNewFile() }
            block()
        } finally {
            trash.setWritable(true)
        }
    }

    @Test
    fun `settings that cannot be moved to the trash do not pass to a new ledger`() {
        mirrored("books")
        val trashed = registry.moveToTrash("books")
        listOf("mirror-folder", "mirror-enabled", "mirror-last-pass", "mirror-history").forEach {
            assertTrue(File(trashed.parentFile, "${trashed.name}.$it").renameTo(File(stateDir, "$it-books")))
        }
        val old = mapOf("main.beancount" to "abc", "old.beancount" to "def")
        MirrorState(workspace).write("books", old)

        withTrashThatTakesNothing { ProjectRegistry(workspace, stateDir) }
        workspace.createProject("books", title = "New books")

        // With the old record, the first pass would overwrite and delete the old ledger's files in its folder.
        val plan = MirrorPlan.plan(mapOf("main.beancount" to "new"), old, MirrorState(workspace).read("books"))
        assertEquals(emptyList<MirrorAction>(), plan.pushes + plan.deletions)
        assertNoMirror("books")
        assertTrue(File(trashed, "main.beancount").isFile)
    }

    @Test
    fun `opening the app keeps the mirror of every ledger there is`() {
        mirrored("books")
        mirrored("books-2")
        // A restore cut off between its two renames leaves only the copy set aside.
        val aside = File(workspace.projectsDir, "books-2.previous-1")
        assertTrue(workspace.projectDir("books-2").renameTo(aside))

        ProjectRegistry(workspace, stateDir)

        listOf("books", "books-2").forEach {
            assertEquals("content://tree/$it", settings(it).folderUri())
            assertTrue(settings(it).enabled())
            assertFalse(MirrorState(workspace).read(it).isEmpty())
        }
    }

    @Test
    fun `deleting from the trash for good leaves nothing of the mirror`() {
        mirrored("a")
        mirrored("b")
        val first = registry.moveToTrash("a")
        registry.moveToTrash("b")

        registry.deleteFromTrash(first.name)
        registry.emptyTrash()

        assertEquals(emptyList<String>(), File(stateDir, "trash").list().orEmpty().toList())
    }
}
