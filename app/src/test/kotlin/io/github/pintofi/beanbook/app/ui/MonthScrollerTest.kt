package io.github.pintofi.beanbook.app.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthScrollerTest {

    @Test fun `each month starts at its heading, after what is above the list`() {
        assertArrayEquals(intArrayOf(2, 5, 7), monthStarts(listOf(2, 1, 4), headers = 2))
    }

    @Test fun `a list item belongs to the month whose heading is at or above it`() {
        val starts = intArrayOf(2, 5, 7)
        assertEquals(listOf(0, 0, 0, 1, 1, 2, 2), listOf(0, 2, 4, 5, 6, 7, 40).map { runOf(it, starts) })
    }

    @Test fun `the handle is at an end only when the list is`() {
        assertEquals(0f, handleAt(first = -0.5f, bottom = 8f, rows = 100))
        assertEquals(1f, handleAt(first = 92f, bottom = 100f, rows = 100))
    }

    @Test fun `a little scrolling moves the handle a little, one way`() {
        val places = (0..920).map { handleAt(first = it / 10f, bottom = it / 10f + 8f, rows = 100) }
        places.zipWithNext().forEach { (a, b) -> assertTrue(b > a && b - a < 0.002f) }
    }

    @Test fun `dragging to a place and reading it back agree`() {
        listOf(0f, 0.001f, 0.37f, 0.5f, 0.99f, 1f).forEach {
            val first = rowAt(it, span = 8f, rows = 100)
            assertEquals(it, handleAt(first, first + 8f, rows = 100), 0.0001f)
        }
    }
}
