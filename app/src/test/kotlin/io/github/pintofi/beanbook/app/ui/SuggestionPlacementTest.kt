package io.github.pintofi.beanbook.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the suggestion list opens, so it never covers the keyboard. */
class SuggestionPlacementTest {

    private val wanted = 660
    private val min = 264

    @Test fun `with room under the field the list opens below at its full height`() {
        val room = SuggestionRoom(fieldTop = 300, fieldBottom = 420, usableTop = 80, usableBottom = 2300)

        val placement = suggestionPlacement(room, wanted, min)

        assertFalse(placement.above)
        assertEquals(wanted, placement.maxHeightPx)
    }

    @Test fun `with the keyboard close under the field the list opens above, and stays on screen`() {
        // The field is at 1068..1210 and the keyboard starts at 1465: 255 px is less than two rows.
        val room = SuggestionRoom(fieldTop = 1068, fieldBottom = 1210, usableTop = 80, usableBottom = 1465)

        val placement = suggestionPlacement(room, wanted, min)

        assertTrue(placement.above)
        assertEquals(wanted, placement.maxHeightPx)
    }

    @Test fun `a list that does not fit on either side is cut to the larger room`() {
        val room = SuggestionRoom(fieldTop = 400, fieldBottom = 520, usableTop = 100, usableBottom = 700)

        val placement = suggestionPlacement(room, wanted, min)

        // 180 below, 300 above: above is the larger and is under the minimum for neither purpose.
        assertTrue(placement.above)
        assertEquals(300, placement.maxHeightPx)
    }

    @Test fun `a list never takes more than the room below even when that is little`() {
        val room = SuggestionRoom(fieldTop = 100, fieldBottom = 220, usableTop = 80, usableBottom = 400)

        val placement = suggestionPlacement(room, wanted, min)

        assertFalse(placement.above)
        assertEquals(180, placement.maxHeightPx)
    }
}
