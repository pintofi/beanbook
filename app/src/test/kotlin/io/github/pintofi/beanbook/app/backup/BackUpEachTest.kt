package io.github.pintofi.beanbook.app.backup

import io.github.pintofi.beanbook.core.data.BackupRecord.Pruned
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BackUpEachTest {

    @Test
    fun `a failing ledger is named and the others are still backed up`() {
        val pruned = mutableListOf<String>()
        val run = backUpEach(
            listOf("home", "shop", "trip"),
            write = { if (it == "shop") error("no space") else "$it.bcaz" },
            prune = {
                pruned += it
                Pruned(deleted = 1)
            },
        )
        assertEquals(BackupRun(success = false, detail = "shop: no space. Old backups deleted: 2", retry = true), run)
        assertEquals(listOf("home", "trip"), pruned)
    }

    @Test
    fun `an error while pruning does not fail a written backup`() {
        val run = backUpEach(listOf("home"), write = { "$it.bcaz" }, prune = { error("provider gone") })
        assertEquals(BackupRun(success = true, detail = "home.bcaz", retry = false), run)
    }

    @Test
    fun `a run that wrote nothing is retried`() {
        val run = backUpEach(listOf("home", "shop"), write = { error("folder gone") }, prune = { Pruned() })
        assertEquals(true, run.retry)
    }

    @Test
    fun `a run where nothing changed succeeds and says so`() {
        val run = backUpEach(listOf("home"), write = { null }, prune = { Pruned() })
        assertEquals(BackupRun(success = true, detail = "no changes since the last backup", retry = false), run)
    }

    @Test
    fun aNewPassphraseIsANewBackupOfTheSameFiles() {
        val files = listOf("main.beancount abc")
        assertEquals(contentMark(files, "one"), contentMark(files, "one"))
        assertNotEquals(contentMark(files, "one"), contentMark(files, "two"))
    }
}
