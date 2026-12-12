package io.github.pintofi.beanbook.app

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlainReasonTest {

    @Test
    fun `our own plain message is shown, without a trailing full stop`() {
        assertEquals("no such ledger", IllegalArgumentException("no such ledger.").plainReason())
        val wrong = IllegalStateException("that passphrase does not open this archive")
        assertEquals("that passphrase does not open this archive", wrong.plainReason())
    }

    @Test
    fun `system text and unknown exceptions become one generic line`() {
        val generic = IOException("open failed: ENOENT (No such file or directory)").plainReason()
        assertTrue(generic, generic.startsWith("something went wrong"))
        assertEquals(generic, IllegalStateException("java.lang.NullPointerException at com.x.Y").plainReason())
        assertEquals(generic, IOException("disk full").plainReason())
        assertEquals(generic, IllegalStateException().plainReason())
        assertEquals(generic, IllegalStateException("x".repeat(200)).plainReason())
    }
}
