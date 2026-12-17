package io.github.pintofi.beanbook.app.mirror

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MirrorApplyTest {

    @Test fun `a file that throws does not stop the next one, and is named`() = runBlocking {
        val done = mutableListOf<String>()
        val failed = MirrorApply.each(listOf("a", "b", "c"), { it }) {
            if (it == "b") error("disk full")
            done += it
        }
        assertEquals(listOf("a", "c"), done)
        assertEquals(listOf("b: disk full"), failed)
    }

    @Test fun `a lost folder ends the pass`() {
        assertThrows(SecurityException::class.java) {
            runBlocking { MirrorApply.each(listOf("a"), { it }) { throw SecurityException("grant revoked") } }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { MirrorApply.each(listOf("a"), { it }) { error("that folder is no longer reachable") } }
        }
    }
}
