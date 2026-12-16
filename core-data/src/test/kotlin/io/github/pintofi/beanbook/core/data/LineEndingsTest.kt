package io.github.pintofi.beanbook.core.data

import kotlin.test.Test
import kotlin.test.assertEquals

class LineEndingsTest {
    @Test fun aTypedLineFeedBecomesCrlfInAFileThatUsesCrlf() {
        assertEquals("a\r\nb\r\nc\r\n", LineEndings.matching("a\r\nb\r\n", "a\r\nb\nc\n"))
    }

    @Test fun anUnchangedCrlfFileIsNotChanged() {
        assertEquals("a\r\nb\r\n", LineEndings.matching("a\r\nb\r\n", "a\r\nb\r\n"))
    }

    @Test fun aFileWithLineFeedsOrMixedEndingsIsLeftAsTyped() {
        assertEquals("a\nb\r\n", LineEndings.matching("a\nb\n", "a\nb\r\n"))
        assertEquals("x\ny\r\n", LineEndings.matching("a\r\nb\n", "x\ny\r\n"))
    }

    @Test fun aFileWithNoLineEndingsIsLeftAsTyped() {
        assertEquals("a\nb", LineEndings.matching("a", "a\nb"))
    }
}
