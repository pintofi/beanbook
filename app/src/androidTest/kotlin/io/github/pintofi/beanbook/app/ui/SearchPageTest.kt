package io.github.pintofi.beanbook.app.ui

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

/** The search's Back shrinks the page as a picture into its pill: nothing in it is laid out again. */
class SearchPageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var back: OnBackPressedDispatcher? = null

    @Test fun backShrinksTheSearchWithoutLayingItOutAgain() {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    SearchPill(describe = "Find", placeholder = "Find") { _, _ ->
                        back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                        Box(Modifier.fillMaxWidth().height(48.dp).testTag("result"))
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Find").performClick()
        compose.waitForIdle()
        val laidOut = compose.onNodeWithTag("result").fetchSemanticsNode().size.width
        val page = foot()

        // Held past the trigger, the page draws back all the way while the finger is still down.
        compose.runOnUiThread {
            back!!.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            back!!.dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.8f, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
        val held = compose.onNodeWithTag("result").fetchSemanticsNode()
        assertEquals(laidOut, held.size.width)
        assertNotEquals("the page did not shrink away from the foot of the window", page, foot())

        compose.runOnUiThread { back!!.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag("result").assertDoesNotExist()
        compose.onNodeWithContentDescription("Find").assertIsDisplayed()
    }

    /** What the search's own window shows near its foot, which only the whole page covers. */
    private fun foot(): Color {
        val image = compose.onNode(isDialog()).captureToImage().toPixelMap()
        return image[image.width / 2, image.height * 9 / 10]
    }
}
