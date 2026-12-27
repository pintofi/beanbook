package io.github.pintofi.beanbook.app

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PageMorphTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var pages by mutableStateOf(emptyList<String>())
    private var there by mutableStateOf(true)
    private var closed = 0

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme(lightColorScheme(background = Color.White)) {
                    PageStack(
                        pages = pages,
                        onBack = { closed++; pages = emptyList() },
                        preview = { true },
                        base = {
                            Box(Modifier.fillMaxSize().background(Color.White)) {
                                if (there) {
                                    Box(
                                        Modifier.testTag("control").opensPage(Color.Red, 8.dp).size(80.dp)
                                            .background(Color.Red).clickable { pages = listOf("page") },
                                    )
                                }
                            }
                        },
                    ) { Box(Modifier.fillMaxSize()) }
                }
            }
        }
        compose.onNodeWithTag("control").performClick()
        compose.waitForIdle()
    }

    private fun swipe(part: Float) {
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.apply {
                dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
                dispatchOnBackProgressed(BackEventCompat(0f, 0f, part, BackEventCompat.EDGE_LEFT))
            }
        }
        compose.waitForIdle()
    }

    /** The colour a tenth of the way in from the window's top left, where the control is. */
    private fun corner(): Color {
        val image = compose.onRoot().captureToImage().toPixelMap()
        return image[image.width / 10, image.height / 10]
    }

    @Test fun thePageTurnsBackIntoItsControlUnderTheFinger() {
        show()
        assertEquals(1f, corner().green, 0.05f)

        // The pull is past the trigger, so the page plays out by itself: looked at part way through.
        compose.mainClock.autoAdvance = false
        swipe(0.8f)
        compose.mainClock.advanceTimeBy(PART_WAY_MS)
        assertTrue("the control's colour did not come through", corner().green < 0.6f)

        compose.mainClock.autoAdvance = true
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        assertEquals(1f, corner().green, 0.05f)
    }

    @Test fun aControlGoneByThenStillLetsThePageClose() {
        show()
        there = false
        compose.waitForIdle()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(1, closed)
        compose.onNodeWithTag("control").assertDoesNotExist()
    }

    private companion object {
        const val PART_WAY_MS = 150L
    }
}
