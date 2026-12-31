package io.github.pintofi.beanbook.core.data

import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class BackupRecordTest {

    private val state = File.createTempFile("state", "").also { it.delete() }
    private val record = BackupRecord(state)

    /** The folder: what each document claims to be, and whether it can be deleted. */
    private class Folder : BackupRecord.Files {
        val held = mutableMapOf<String, BackupManifest>()
        var readOnly = false
        override fun manifest(document: String) = held[document]
        override fun delete(document: String) = !readOnly && held.remove(document) != null
    }

    private val folder = Folder()

    private fun manifest(project: String, at: Instant) = BackupManifest(
        schemaVersion = 1,
        appVersion = "1",
        projectId = project,
        projectTitle = project,
        createdAt = at,
        engineVersions = emptyMap(),
        files = emptyList(),
    )

    private fun backUp(document: String, day: Int, project: String = "home", done: Boolean = true) {
        val at = Instant.parse("2026-01-%02dT00:00:00Z".format(day))
        folder.held[document] = manifest(project, at)
        record.save(project, record.load(project) + BackupRecord.Entry(done, at, "$document.bcaz", "tree", document))
    }

    @Test
    fun `a line written before the content mark is still on the list`() {
        File(state, "scheduled-backups").mkdirs()
        File(state, "scheduled-backups/home").writeText("done\t2026-01-01T00:00:00Z\ta.bcaz\ttree\tdoc\n")

        assertEquals(listOf("doc"), record.load("home").map { it.document })
    }

    @Test
    fun `only the oldest recorded backups go, by the order written even if the clock went back`() {
        backUp("first", day = 20)
        backUp("second", day = 21)
        backUp("third", day = 2)
        assertEquals(BackupRecord.Pruned(deleted = 1), record.prune("home", "tree", 2, folder))
        assertEquals(setOf("second", "third"), folder.held.keys)
    }

    @Test
    fun `files this install did not record are never deleted`() {
        folder.held["other-phone"] = manifest("home", Instant.EPOCH)
        folder.held["by-hand"] = manifest("home", Instant.EPOCH)
        backUp("shop-1", day = 1, project = "shop")
        backUp("home-1", day = 2)
        backUp("home-2", day = 3)
        record.prune("home", "tree", 1, folder)
        assertEquals(setOf("other-phone", "by-hand", "shop-1", "home-2"), folder.held.keys)
    }

    @Test
    fun `a replaced file is left alone and forgotten`() {
        backUp("first", day = 1)
        backUp("second", day = 2)
        folder.held["first"] = manifest("home", Instant.EPOCH)
        assertEquals(BackupRecord.Pruned(), record.prune("home", "tree", 1, folder))
        assertEquals(setOf("first", "second"), folder.held.keys)
        assertEquals(listOf("second"), record.load("home").map { it.document })
    }

    @Test
    fun `a refused delete is tried again`() {
        backUp("first", day = 1)
        backUp("second", day = 2)
        folder.readOnly = true
        assertEquals(BackupRecord.Pruned(refused = 1), record.prune("home", "tree", 1, folder))
        folder.readOnly = false
        assertEquals(BackupRecord.Pruned(deleted = 1), record.prune("home", "tree", 1, folder))
    }

    @Test
    fun `unfinished backups, other folders and a forgotten ledger are not candidates`() {
        backUp("half", day = 1, done = false)
        backUp("whole", day = 2)
        assertEquals(emptyList(), record.beyond("home", "tree", 1))
        assertEquals(emptyList(), record.beyond("home", "elsewhere", 0))
        backUp("newer", day = 3)
        record.forget("home")
        assertEquals(emptyList(), record.beyond("home", "tree", 1))
    }
}
