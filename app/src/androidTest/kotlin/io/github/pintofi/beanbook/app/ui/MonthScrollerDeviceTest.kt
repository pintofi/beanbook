package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.JournalEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The month handle of a dated list: dragged to either end it gets there, and hidden it takes no taps. */
@RunWith(AndroidJUnit4::class)
class MonthScrollerDeviceTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val months = (12 downTo 1).map { month ->
        (1..20).map { day ->
            val date = "2025-%02d-%02d".format(month, day)
            JournalEntry(date, "*", null, "$month/$day", emptyList(), emptyList(), emptyList(), "a", month * 100 + day)
        }
    }
    private var tapped = 0
    private lateinit var list: LazyListState

    private fun render() {
        compose.setContent {
            MaterialTheme {
                list = rememberLazyListState()
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                        months.forEach { run ->
                            item { Text("Heading ${run.first().date.take(7)}") }
                            items(run) { entry ->
                                Text(
                                    entry.narration.orEmpty(),
                                    Modifier.fillParentMaxWidth().height(if (entry.date.endsWith("3")) 96.dp else 48.dp).clickable { tapped++ },
                                )
                            }
                        }
                    }
                    MonthScroller(list, months, headers = 0, modifier = Modifier.matchParentSize())
                }
            }
        }
    }

    private val handle get() = compose.onNodeWithContentDescription("Scroll by month")

    @Test fun draggedToTheBottomAndBackItShowsTheOldestAndNewestMonths() {
        render()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(300)
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 9000f))
            up()
        }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("1/20").assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, -9000f))
            up()
        }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Heading 2025-12").assertIsDisplayed()
    }

    @Test fun aShortDragMovesTheListWithinItsMonth() {
        render()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { swipeUp(durationMillis = 2_000) }
        compose.mainClock.advanceTimeBy(300)
        val before = list.firstVisibleItemIndex
        handle.performTouchInput {
            down(center)
            moveBy(Offset(0f, 40f))
            up()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        // Some rows further on, but not on to the next month's start.
        assertTrue(list.firstVisibleItemIndex - before in 1..20)
    }

    // A row not yet measured was once placed by a guess, so the list jumped back and forth under a slow finger.
    @Test fun draggedUpAPixelAtATimeTheListOnlyEverGoesUp() {
        render()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().performTouchInput { swipeUp(durationMillis = 100) }
        compose.mainClock.advanceTimeBy(300)
        handle.performTouchInput { down(center) }
        var last = Int.MAX_VALUE
        repeat(150) { step ->
            handle.performTouchInput { moveBy(Offset(0f, -1f)) }
            compose.mainClock.advanceTimeByFrame()
            val at = list.firstVisibleItemIndex * 100_000 + list.firstVisibleItemScrollOffset
            assertTrue("step $step went back from $last to $at", at <= last)
            last = at
        }
        handle.performTouchInput { up() }
    }

    @Test fun aScreenReaderCanStepToAMonth() {
        render()
        handle.performSemanticsAction(SemanticsActions.SetProgress) { it(6f) }
        compose.onNodeWithText("Heading 2025-06").assertIsDisplayed()
    }

    @Test fun hiddenItLeavesTheRowUnderItTappable() {
        render()
        handle.performTouchInput { click(topCenter.copy(y = 80f)) }
        compose.waitForIdle()
        assertEquals(1, tapped)
    }
}
