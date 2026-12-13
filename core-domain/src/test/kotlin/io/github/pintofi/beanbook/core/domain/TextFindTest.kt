package io.github.pintofi.beanbook.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TextFindTest {
    private val text = "Expenses:Food 12\nexpenses:food 9\nAssets:Bank"

    @Test fun ignoresCaseByDefaultAndHonoursMatchCase() {
        assertEquals(listOf(0, 17), TextFind.find(text, "expenses", matchCase = false))
        assertEquals(listOf(17), TextFind.find(text, "expenses", matchCase = true))
    }

    @Test fun emptyQueryAndMissAreEmpty() {
        assertEquals(emptyList<Int>(), TextFind.find(text, "", false))
        assertEquals(emptyList<Int>(), TextFind.find(text, "zzz", false))
    }

    @Test fun matchesDoNotOverlap() {
        assertEquals(listOf(0, 2), TextFind.find("aaaa", "aa", true))
    }

    @Test fun stopsAtTheCap() {
        assertEquals(3, TextFind.find("a".repeat(100), "a", true, cap = 3).size)
    }

    @Test fun nextAndPreviousWrap() {
        assertEquals(0, TextFind.next(3, 2))
        assertEquals(2, TextFind.previous(3, 0))
        assertEquals(-1, TextFind.next(0, -1))
    }

    @Test fun firstFromStartsAtTheCaretOrWraps() {
        val m = listOf(5, 20, 40)
        assertEquals(1, TextFind.firstFrom(m, 6))
        assertEquals(0, TextFind.firstFrom(m, 41))
        assertEquals(-1, TextFind.firstFrom(emptyList(), 0))
    }

    @Test fun `a line starts and ends where its breaks are`() {
        val text = "one\ntwo\n\nfour"
        assertEquals(4, TextFind.offsetOfLine(text, 2))
        assertEquals(text.length, TextFind.offsetOfLine(text, 9))
        assertEquals(listOf(4 until 7, 9 until 13), TextFind.lineRanges(text, setOf(2, 4, 3)))
    }
}
