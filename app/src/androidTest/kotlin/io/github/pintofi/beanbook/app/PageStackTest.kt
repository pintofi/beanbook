package io.github.pintofi.beanbook.app

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pages over the app: Back draws one out by hand, closes it once, and asks what is inside it first. */
@RunWith(AndroidJUnit4::class)
class PageStackTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var pages by mutableStateOf(listOf<String>())
    private val closed = mutableListOf<String>()
    private var insideBacks = 0

    private fun show(handlesBackInside: Boolean = false) {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    PageStack(
                        pages = pages,
                        onBack = {
                            closed += it
                            pages = pages - it
                        },
                        preview = { true },
                        base = { Text("base") },
                    ) { page ->
                        var seen by remember { mutableStateOf(false) }
                        androidx.compose.runtime.SideEffect { if (!seen) seen = true }
                        Text("$page $seen")
                        if (handlesBackInside) BackHandler(enabled = !LocalPeeked.current) { insideBacks++ }
                    }
                }
            }
        }
    }

    private val dispatcher get() = compose.activity.onBackPressedDispatcher

    private fun swipe(part: Float) {
        compose.runOnUiThread {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, part, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
    }

    private fun left(text: String) = compose.onNodeWithText(text).getBoundsInRoot().left

    private fun open(page: String) {
        pages = pages + page
        compose.waitForIdle()
    }

    @Test fun aGestureDrawsThePageBackAndCancellingPutsItBack() {
        show()
        open("one")
        swipe(0.5f)
        assertTrue("the page did not follow the finger", left("one true") > 5.dp)

        compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()

        assertEquals(emptyList<String>(), closed)
        assertEquals(0f, left("one true").value, 0.5f)
    }

    @Test fun aCompletedGestureClosesOnlyTheTopPage() {
        show()
        open("one")
        open("two")
        swipe(0.5f)

        compose.runOnUiThread { dispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(listOf("two"), closed)
        compose.onNodeWithText("two true").assertDoesNotExist()
        compose.onNodeWithText("one true").assertExists()
    }

    /** A wide window takes the page into the base: drawn in both at once, its saved state would clash. */
    @Test fun aPageMovesIntoTheBaseAndOutAgain() {
        var wide by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    val kept = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                    PageStack(
                        pages = if (wide) emptyList() else listOf("one"),
                        onBack = {},
                        preview = { true },
                        base = { if (wide) kept.SaveableStateProvider("one") { Text("beside") } },
                        arrangement = wide,
                    ) { kept.SaveableStateProvider("one") { Text("over") } }
                }
            }
        }
        wide = true
        compose.onNodeWithText("beside").assertExists()
        compose.onNodeWithText("over").assertDoesNotExist()
        wide = false
        compose.onNodeWithText("over").assertExists()
    }

    @Test fun whatIsUnderAPageIsNotReadOut() {
        show()
        open("one")
        compose.onNodeWithText("base").assertDoesNotExist()
    }

    @Test fun backInsideAPageIsAskedBeforeThePageCloses() {
        show(handlesBackInside = true)
        open("one")

        compose.runOnUiThread { dispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(1, insideBacks)
        assertEquals(emptyList<String>(), closed)
    }

    /** A suggestion menu is its own window and hangs behind a moving page unless its field lets go. */
    @Test fun aFieldLetsGoWhenTheSwipeStarts() {
        var focused = false
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    PageStack(pages = pages, onBack = {}, preview = { true }, base = {}) {
                        val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            androidx.compose.runtime.withFrameNanos {}
                            focus.requestFocus()
                        }
                        androidx.compose.foundation.text.BasicTextField(
                            "",
                            {},
                            androidx.compose.ui.Modifier
                                .focusRequester(focus)
                                .onFocusChanged { focused = it.isFocused },
                        )
                    }
                }
            }
        }
        open("one")
        compose.waitUntil { focused }

        swipe(0.2f)

        assertEquals(false, focused)
    }
}
