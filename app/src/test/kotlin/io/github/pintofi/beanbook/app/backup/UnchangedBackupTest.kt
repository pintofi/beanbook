package io.github.pintofi.beanbook.app.backup

import io.github.pintofi.beanbook.core.data.AppDataGroup
import io.github.pintofi.beanbook.core.data.AppDataPayload
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.BackupRecord
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Nothing has changed" is decided before an archive is built, so the two must agree on what is in one. */
class UnchangedBackupTest {
    private val root = Files.createTempDirectory("unchanged").toFile()
    private val workspace = ProjectWorkspace(root).apply { createProject("p", title = "P") }
    private val archives = BackupArchive(workspace)
    private val ledger = File(workspace.projectDir("p"), "files/transactions.beancount")
    private val appData = listOf(AppDataPayload(AppDataGroup.COLOUR, "colour", "blue".toByteArray()))

    private fun mark(data: List<AppDataPayload> = appData, encryption: String = "") =
        scheduledMark(archives.entries("p"), data, encryption)

    @Test fun `the mark worked out beforehand is the mark of the archive written`() {
        File(workspace.projectDir("p"), "documents/left-out.bbtmp").apply { parentFile.mkdirs() }.writeText("x")
        val manifest = archives.write("p", ByteArrayOutputStream(), "1", appData = appData)

        assertEquals(mark(), scheduledMark(manifest.files, manifest.appData.map { it.path to it.sha256 }, ""))
        root.deleteRecursively()
    }

    @Test fun `any change to files, app data or encryption changes the mark`() {
        val before = mark()
        assertNotEquals(before, mark(data = emptyList()))
        assertNotEquals(before, mark(data = listOf(AppDataPayload(AppDataGroup.COLOUR, "colour", "red".toByteArray()))))
        assertNotEquals(before, mark(encryption = "set"))

        ledger.appendText("; more\n")
        val changed = mark()
        assertNotEquals(before, changed)
        val added = File(workspace.projectDir("p"), "notes.txt").apply { writeText("n") }
        assertNotEquals(changed, mark())
        added.delete()
        assertEquals(changed, mark())
        root.deleteRecursively()
    }

    @Test fun `choosing another main file is a change`() {
        File(workspace.projectDir("p"), "other.beancount").writeText("")
        val before = markNow(workspace, "p", appData, "")

        workspace.setRoot("p", "other.beancount")

        assertNotEquals(before, markNow(workspace, "p", appData, ""))
        val manifest = archives.write("p", ByteArrayOutputStream(), "1", appData = appData)
        assertEquals(
            markNow(workspace, "p", appData, ""),
            scheduledMark(manifest.files, manifest.appData.map { it.path to it.sha256 }, "", manifest.rootFile),
        )
        root.deleteRecursively()
    }

    @Test fun `nothing is built for a ledger that is already backed up`() {
        val lines = listOf(BackupRecord.Entry(true, Instant.EPOCH, "a.bcaz", "folder", "uri", "mark"))
        var built = 0

        assertEquals(null, unlessAlreadyWritten(lines, "folder", "mark", { true }) { built++ })
        assertEquals(0, built)
        assertEquals(0, unlessAlreadyWritten(lines, "folder", "other", { true }) { built++ })
        root.deleteRecursively()
    }

    @Test fun `only a finished backup that is still there, of the same content and folder, counts`() {
        val entry = BackupRecord.Entry(true, Instant.EPOCH, "a.bcaz", "folder", "uri", "mark")
        assertTrue(alreadyWritten(listOf(entry), "folder", "mark") { true })
        assertFalse(alreadyWritten(listOf(entry), "folder", "mark") { false })
        assertFalse(alreadyWritten(listOf(entry), "folder", "other") { true })
        assertFalse(alreadyWritten(listOf(entry), "elsewhere", "mark") { true })
        assertFalse(alreadyWritten(listOf(entry.copy(done = false)), "folder", "mark") { true })
        assertFalse(alreadyWritten(listOf(entry, entry.copy(content = "newer")), "folder", "mark") { true })
        assertFalse(alreadyWritten(emptyList(), "folder", "mark") { true })
        root.deleteRecursively()
    }
}
