package io.github.pintofi.beanbook.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Press and hold in the Journal selects through from the nearest picked entry. */
class SelectThroughTest {

    private val order = listOf("a", "b", "c", "d", "e", "f")

    private fun after(selected: String, target: String): String =
        selectThrough(order, selected.map { "$it" }.toSet(), target).sorted().joinToString("")

    @Test fun nothingPickedTakesOnlyThePressedRow() = assertEquals("c", after("", "c"))

    @Test fun fillsDownFromTheOnePickedAbove() = assertEquals("abcd", after("a", "d"))

    @Test fun fillsUpToTheOnlyOneBelow() = assertEquals("bcde", after("e", "b"))

    @Test fun theNearestAboveWinsAndOtherPicksStay() = assertEquals("abcf", after("af", "c"))

    @Test fun pressingAPickedRowNeverUnpicksIt() {
        assertEquals("abc", after("ac", "c"))
        assertEquals("c", after("c", "c"))
    }

    @Test fun aRowOutsideTheListIsTakenAlone() = assertEquals("az", after("a", "z"))
}
