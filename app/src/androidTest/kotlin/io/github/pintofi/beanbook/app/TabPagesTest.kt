package io.github.pintofi.beanbook.app

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.Move
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TabPagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableStateOf(0)

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    val drag = ledgerBack(enabled = page > 0, preview = true) { page = 0 }
                    TabPages(drag, Back(0).takeIf { page > 0 }, page, { from, to -> Move.peer(to > from) }) { Text("page $it") }
                }
            }
        }
    }

    private fun left(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot().left

    @Test fun backRunsTheChangeThatOpenedTheTabInReverse() {
        show()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { page = 1 }
        compose.mainClock.advanceTimeBy(FIRST_PART)
        assertTrue("the tab did not come in from the right", left("page 1") > 0.dp)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(FIRST_PART)
        assertTrue("the tab did not leave the way it came", left("page 1") > 0.dp)

        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("page 0").assertExists()
        compose.onNodeWithText("page 1").assertDoesNotExist()
    }

    @Test fun theGestureDrawsTheSameChangeUnderTheFinger() {
        show()
        compose.runOnUiThread { page = 1 }
        compose.waitForIdle()
        val dispatcher = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, SHORT, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
        val width = compose.onRoot().getBoundsInRoot().right
        // A short pull: the tab is that part of its travel, six hundredths of the width, off its place.
        assertEquals((width * SHORT_TRAVEL).value, left("page 1").value, 1f)

        compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        assertEquals(1, page)
        assertEquals(0f, left("page 1").value, 0.5f)
    }

    private companion object {
        const val FIRST_PART = 110L
        const val SHORT = 0.05f
        const val SHORT_TRAVEL = SHORT * 0.06f
    }
}
