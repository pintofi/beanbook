package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.CapturedEntry
import io.github.pintofi.beanbook.core.domain.Direction
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CaptureInboxStoreTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "inbox-${System.nanoTime()}").apply { mkdirs() }
    private val workspace = ProjectWorkspace(File(root, "app"))
    private val store = CaptureInboxStore(workspace)

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    private val one = CapturedEntry(
        "a1", "home", 1_800_000_000_000L, "HDFC UPI", Direction.OUT, "INR", "Assets:Bank:HDFC", BigDecimal("450.00"),
        "zomato@upi", LocalDate.of(2026, 12, 12),
    )
    private val two = one.copy(id = "a2", direction = Direction.IN, bankAccount = "", payee = null, date = null)

    @Test fun `entries survive a save and a load`() {
        store.save(listOf(one, two))
        assertEquals(listOf(one, two), store.load())
    }

    @Test fun `nothing waiting leaves no file`() {
        store.save(listOf(one))
        assertTrue(workspace.captureInboxFile.isFile)
        store.save(emptyList())
        assertFalse(workspace.captureInboxFile.exists())
    }

    @Test fun `the file holds only the parsed fields`() {
        store.save(listOf(one))
        val text = workspace.captureInboxFile.readText()
        assertEquals(1, text.lines().count { it.isNotBlank() })
        assertEquals(10, text.trimEnd().split('\t').size)
    }

    @Test fun `a damaged line is skipped and the rest is kept`() {
        val good = store.encode(listOf(one))
        val text = "garbage\n" + good + "x\thome\tnope\tN\tOUT\tINR\t\t5\t\t\n" + good.replace("a1", "a3")
        assertEquals(listOf("a1", "a3"), store.decode(text).map { it.id })
    }

    @Test fun `a negative or unreadable amount, or a bad date, is not an entry`() {
        val line = store.encode(listOf(one)).trimEnd()
        assertTrue(store.decode(line.replace("450.00", "-1")).isEmpty())
        assertTrue(store.decode(line.replace("450.00", "abc")).isEmpty())
        assertTrue(store.decode(line.replace("2026-12-12", "12-12-2026")).isEmpty())
    }
}
