package io.github.pintofi.beanbook.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EntrySlicesWithoutTest {

    private val first = "2026-01-01 * \"first\"\n  Assets:A  1 USD\n  Assets:B\n\n"
    private val second = "2026-01-02 * \"second\"\n  Assets:A  2 USD\n  Assets:B\n\n"
    private val third = "2026-01-03 * \"third\"\n  Assets:A  3 USD\n  Assets:B\n"

    private fun slices(content: String, vararg lines: Int) =
        lines.map { EntrySlices.at(EntrySlices.linesOf(content), it)!! }

    @Test fun `the entries found earlier are removed`() {
        val content = first + second + third

        assertEquals(second.trimEnd() + "\n", EntrySlices.without(content, slices(content, 1, 9)))
    }

    @Test fun `nothing is removed when the lines have moved since`() {
        val content = first + second + third
        val found = slices(content, 5)

        assertNull(EntrySlices.without("; a line added meanwhile\n$content", found))
        assertNull(EntrySlices.without(content.replace("2 USD", "9 USD"), found))
    }
}
