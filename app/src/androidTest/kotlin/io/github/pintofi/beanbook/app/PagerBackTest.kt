package io.github.pintofi.beanbook.app

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PagerBackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var pager: PagerState

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                pager = rememberPagerState(initialPage = 2) { 3 }
                PagerBack(pager)
                HorizontalPager(pager, Modifier.fillMaxSize()) { Text("page $it") }
            }
        }
    }

    private val position get() = pager.currentPage + pager.currentPageOffsetFraction

    private fun swipe(part: Float) {
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.apply {
                dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
                dispatchOnBackProgressed(BackEventCompat(0f, 0f, part, BackEventCompat.EDGE_LEFT))
            }
        }
        compose.waitForIdle()
    }

    @Test fun theGestureDrawsThePagesBackAndCancellingPutsThemBack() {
        show()
        swipe(0.02f)
        assertEquals(2f - backStir(0.02f), position, 0.005f)
        // Past the trigger the page turns the rest of the way by itself.
        swipe(0.75f)
        assertEquals(1f, position, 0.01f)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        assertEquals(2f, position, 0.01f)
    }

    @Test fun backTurnsOnePageAtATime() {
        show()
        swipe(0.75f)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1f, position, 0.01f)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(0f, position, 0.01f)
    }
}
