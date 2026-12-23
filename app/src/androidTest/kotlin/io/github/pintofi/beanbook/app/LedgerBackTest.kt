package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.ui.paneShare
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.ui.ListAndPage
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The shell's Back gesture, and the list beside its page. */
@RunWith(AndroidJUnit4::class)
class LedgerBackTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var backs = 0
    private var progress: () -> Float = { 0f }

    private fun show(preview: Boolean) {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                progress = ledgerBack(enabled = true, preview = preview) { backs++ }
            }
        }
    }

    private fun swipeHalfway() {
        val dispatcher = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.5f, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
    }

    @Test fun aCancelledGestureGoesNowhere() {
        show(preview = true)
        swipeHalfway()
        assertEquals(0.5f, progress(), 0.01f)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()

        assertEquals(0, backs)
        assertEquals(0f, progress(), 0.01f)
    }

    @Test fun aCompletedGestureGoesBackOnce() {
        show(preview = true)
        swipeHalfway()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(1, backs)
        assertEquals(0f, progress(), 0.01f)
    }

    /** What a changed form asks for: no preview, and the commit still runs, where the shell confirms. */
    @Test fun withoutAPreviewThePageHoldsStillAndBackStillArrives() {
        show(preview = false)
        swipeHalfway()
        assertEquals(0f, progress(), 0.01f)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(1, backs)
    }

    @Test fun neitherPaneCanBeDraggedAway() {
        assertEquals(0.35f, paneShare(0f), 0f)
        assertEquals(0.65f, paneShare(1f), 0f)
    }

    @Test fun twoPanesShowTheListBesideThePage() {
        compose.setContent {
            MaterialTheme {
                ListAndPage(twoPane = true, open = "one", key = { it }, list = { Text("list") }) { Text(it) }
            }
        }

        compose.onNodeWithText("list").assertExists()
        compose.onNodeWithText("one").assertExists()
    }
}
