package io.github.pintofi.beanbook.app.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthScrollerTest {

    @Test fun `each month starts at its heading, after what is above the list`() {
        assertArrayEquals(intArrayOf(2, 5, 7), monthStarts(listOf(2, 1, 4), headers = 2))
    }

    @Test fun `a list item belongs to the month whose heading is at or above it`() {
        val starts = intArrayOf(2, 5, 7)
        assertEquals(listOf(0, 0, 0, 1, 1, 2, 2), listOf(0, 2, 4, 5, 6, 7, 40).map { runOf(it, starts) })
    }

    @Test fun `every month has the same share of the track, and both ends are reachable`() {
        assertEquals(listOf(0, 0, 1, 2, 3, 3), listOf(0f, 0.24f, 0.26f, 0.6f, 0.99f, 1f).map { runAt(it, 4) })
    }
}
