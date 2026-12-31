package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.SmsSenderRules
import io.github.pintofi.beanbook.core.domain.SmsSenders
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SmsSenderStoreTest {
    private val root = File(System.getProperty("java.io.tmpdir"), "senders-${System.nanoTime()}").apply { mkdirs() }
    private val workspace = ProjectWorkspace(File(root, "app"))
    private val store = SmsSenderStore(workspace)

    @AfterTest fun cleanUp() {
        root.deleteRecursively()
    }

    @Test fun `no file means off with no senders`() {
        assertEquals(SmsSenders(), store.load())
    }

    @Test fun `senders and the switch survive a save and a load`() {
        store.save(SmsSenders(true, listOf("HDFCBK", "VM-ICICIB")))
        assertEquals(SmsSenders(true, listOf("HDFCBK", "VM-ICICIB")), store.load())
        store.save(SmsSenders(false, listOf("HDFCBK")))
        assertEquals(SmsSenders(false, listOf("HDFCBK")), store.load())
    }

    @Test fun `off with nothing chosen leaves no file`() {
        store.save(SmsSenders(true, listOf("HDFCBK")))
        store.save(SmsSenders())
        assertFalse(workspace.smsSendersFile.exists())
    }

    @Test fun `repeated senders are dropped and the list is capped`() {
        val many = (1..30).map { "S$it" }
        val text = "on\nHDFC BANK\nhdfcbk\nHDFCBK\n\n" + many.joinToString("\n")
        val read = store.decode(text)
        assertEquals(SmsSenderRules.MAX_SENDERS, read.senders.size)
        assertEquals(listOf("HDFC BANK", "hdfcbk", "S1"), read.senders.take(3))
    }

    @Test fun `a sender switched off stays off, and its texts are not read`() {
        val saved = SmsSenders(true, listOf("HDFCBK", "ICICIB"), off = setOf("ICICIB"))
        store.save(saved)
        assertEquals(saved, store.load())
        assertEquals(listOf("HDFCBK"), store.load().active)
        assertFalse(SmsSenderRules.shouldRead(store.load(), "VM-ICICIB", "Rs.1.00 paid"))
    }
}
