package io.github.pintofi.beanbook.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageControlTest {
    @Test fun aPageOnlyTurnsIntoItsControlInTheWindowItWasPressedIn() {
        val control = PageControl(Rect(0f, 0f, 10f, 10f), Color.Red, 0f, null, IntSize(1080, 2400))

        assertTrue(control.fits(Size(1080f, 2400f)))
        assertFalse(control.fits(Size(2400f, 1080f)))
    }
}
