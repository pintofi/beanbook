package io.github.pintofi.beanbook.app

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PageSidewaysTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var pages by mutableStateOf(emptyList<String>())

    private var started = false

    private fun swipe(part: Float) {
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.apply {
                if (!started) dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
                started = true
                dispatchOnBackProgressed(BackEventCompat(0f, 0f, part, BackEventCompat.EDGE_LEFT))
            }
        }
        if (compose.mainClock.autoAdvance) compose.waitForIdle()
    }

    private fun left() = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.left

    @Test fun aSidewaysPageFollowsTheFingerAlongAndNotDown() {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    PageStack(pages, onBack = {}, preview = { true }, base = {}, sideways = true) {
                        Box(Modifier.fillMaxSize().testTag("page"))
                    }
                }
            }
        }
        compose.runOnUiThread { pages = listOf("step") }
        compose.waitForIdle()
        val rest = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot

        swipe(SHORT)
        val drawn = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot

        assertTrue("the page did not move along", drawn.left > rest.left)
        assertEquals(rest.top, drawn.top, 1f)

        swipe(PAST_THE_TRIGGER)
        // Gone off the side by itself, though the finger is still down and part of the way across.
        assertEquals(rest.right, compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.left, 1f)

        // Pulled back, with the finger never still: the page comes home while it is still down.
        compose.mainClock.autoAdvance = false
        repeat(MOVES) {
            swipe(SHORT + it * JITTER)
            compose.mainClock.advanceTimeByFrame()
        }
        assertTrue("the page did not come back before the release", left() < rest.right / 10)
    }

    private companion object {
        const val SHORT = 0.02f
        const val MOVES = 30
        const val JITTER = 0.0001f
        const val PAST_THE_TRIGGER = 0.3f
    }
}
