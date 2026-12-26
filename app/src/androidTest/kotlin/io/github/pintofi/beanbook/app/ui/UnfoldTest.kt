package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A group opens downwards from its heading, and what follows it only ever moves one way. */
class UnfoldTest {
    @get:Rule val compose = createComposeRule()

    @Test fun rowsOpenUnderTheHeadingAndTheNextHeadingOnlyMovesDown() {
        var open by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Column {
                Text("Heading", Modifier.height(20.dp))
                Unfold(open) { Column { repeat(12) { Text("Row $it", Modifier.height(20.dp)) } } }
                Text("Next", Modifier.height(20.dp))
            }
        }
        val closed = compose.onNodeWithText("Next").getBoundsInRoot().top
        open = true
        var last = closed
        var halfway = false
        repeat(60) {
            compose.mainClock.advanceTimeByFrame()
            val next = compose.onNodeWithText("Next").getBoundsInRoot().top
            assertTrue("moved back up", next >= last)
            if (!halfway && next > closed + 40.dp && next < closed + 200.dp) {
                halfway = true
                compose.onNodeWithText("Row 0").assertIsDisplayed()
                compose.onNodeWithText("Row 11").assertIsNotDisplayed()
                assertEquals(20f, compose.onNodeWithText("Row 0").getBoundsInRoot().top.value, 1f)
            }
            last = next
        }
        assertTrue("never seen part open", halfway)
        assertEquals(compose.onNodeWithText("Row 11").getBoundsInRoot().bottom.value, last.value, 1f)
    }

    @Test fun withMotionOffTheGroupIsOpenAtOnce() {
        var open by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides false) {
                Unfold(open) { Text("Row", Modifier.height(20.dp)) }
            }
        }
        open = true
        // One frame to compose the row and one for it to take its height.
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("Row").assertIsDisplayed()
    }
}
