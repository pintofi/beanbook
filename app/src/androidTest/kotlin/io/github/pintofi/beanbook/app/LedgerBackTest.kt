package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.ui.paneShare
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.ui.ListAndPage
import io.github.pintofi.beanbook.app.ui.Move
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import io.github.pintofi.beanbook.app.ui.LocalSharedEntry
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The shell's Back gesture, and the list beside its page. */
@RunWith(AndroidJUnit4::class)
class LedgerBackTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private companion object {
        /** Longer than the release and the fade after it. */
        const val FRAMES = 60
    }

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
        // Past the trigger, so the page has played out by itself with the finger still down.
        assertEquals(1f, progress(), 0.01f)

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

    /** A page over the one below, in either container, and how often each was composed afresh. */
    private fun showPages(layered: Boolean, composed: MutableMap<String, Int>) {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    var page by remember { mutableStateOf("third") }
                    val below = mapOf("third" to "second", "second" to "first")[page]
                    val drag = ledgerBack(enabled = below != null, preview = true) { backs++; page = below!! }
                    val content: @Composable (String) -> Unit = { shown ->
                        DisposableEffect(Unit) {
                            composed[shown] = (composed[shown] ?: 0) + 1
                            onDispose {}
                        }
                        Text(shown)
                    }
                    if (layered) {
                        BackLayers(drag, page, below, content = content)
                    } else {
                        BackContent(drag, below?.let { Back(it) }, page, { _, _ -> Move.back() }) { content(it) }
                    }
                }
            }
        }
    }

    /** A released page only goes on leaving: it never jumps back to slide off a second time. */
    @Test fun aReleasedPageLeavesOnce() {
        var leaving: LayoutCoordinates? = null
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    var page by remember { mutableStateOf("second") }
                    val below = "first".takeIf { page == "second" }
                    val drag = ledgerBack(enabled = below != null, preview = true) { page = "first" }
                    BackContent(drag, below?.let { Back(it) }, page, { _, _ -> Move.back() }) { shown ->
                        Text(shown, Modifier.onGloballyPositioned { if (shown == "second") leaving = it })
                    }
                }
            }
        }
        swipeHalfway()

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        var last = compose.runOnUiThread { leaving!!.positionInRoot().x }
        repeat(FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            val now = compose.runOnUiThread { leaving!!.takeIf { it.isAttached }?.positionInRoot()?.x }
            if (now != null) {
                assertTrue("jumped back from $last to $now", now >= last - 1f)
                last = now
            }
        }
    }

    /** The row-into-page animation stays off until a released page is gone, or it plays as a second exit. */
    @Test fun aReleasedPageDoesNotAlsoShrinkIntoItsRow() {
        var rejoined = false
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    var open by remember { mutableStateOf<String?>("page") }
                    ListAndPage(
                        twoPane = false, open = open, onBack = { open = null }, key = { it },
                        list = { Text("list") },
                    ) {
                        val shared = LocalSharedEntry.current
                        SideEffect { if (open == null && shared != null) rejoined = true }
                        Text(it)
                    }
                }
            }
        }
        swipeHalfway()

        commit()

        assertEquals(false, rejoined)
        compose.onNodeWithText("list").assertExists()
    }

    private fun cancel() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
    }

    private fun commit() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun drawsBeneath(layered: Boolean) {
        val composed = mutableMapOf<String, Int>()
        showPages(layered, composed)

        swipeHalfway()
        compose.onNodeWithText("third").assertExists()
        // Drawn, but no part of the page for a screen reader.
        compose.onNodeWithText("second").assertDoesNotExist()
        assertEquals(1, composed["second"])

        cancel()
        compose.onNodeWithText("third").assertExists()
        assertEquals(0, backs)

        swipeHalfway()
        commit()
        compose.onNodeWithText("second").assertExists()
        compose.onNodeWithText("third").assertDoesNotExist()
        // The page shown beneath is the page arrived at, not a second one.
        assertEquals(2, composed["second"])

        swipeHalfway()
        commit()
        compose.onNodeWithText("first").assertExists()
        compose.onNodeWithText("second").assertDoesNotExist()
        assertEquals(1, composed["first"])
    }

    @Test fun anAnimatedPageShowsTheOneBelowUnderTheGesture() = drawsBeneath(layered = false)

    @Test fun aLayeredPageShowsTheOneBelowUnderTheGesture() = drawsBeneath(layered = true)

    @Test fun neitherPaneCanBeDraggedAway() {
        assertEquals(0.35f, paneShare(0f), 0f)
        assertEquals(0.65f, paneShare(1f), 0f)
    }

    @Test fun twoPanesShowTheListBesideThePage() {
        compose.setContent {
            MaterialTheme {
                ListAndPage(
                    twoPane = true, open = "one", onBack = {}, key = { it }, list = { Text("list") },
                ) { Text(it) }
            }
        }

        compose.onNodeWithText("list").assertExists()
        compose.onNodeWithText("one").assertExists()
    }
}
