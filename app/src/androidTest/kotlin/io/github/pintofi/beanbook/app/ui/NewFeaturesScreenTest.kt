package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.about.Feature
import io.github.pintofi.beanbook.app.about.NewFeaturesScreen
import io.github.pintofi.beanbook.app.about.openLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The full-screen page of a release's new features: a cover, then one page for each. */
@RunWith(AndroidJUnit4::class)
class NewFeaturesScreenTest {
    @get:Rule val compose = createComposeRule()

    private var closed = 0
    private var opened: String? = null
    private var tapped = 0

    private val features = listOf(
        Feature(R.string.captured_heading, R.string.captured_add, R.string.captured_dismiss, specimen = {
            Text("hero one", Modifier.clickable { tapped++ })
        }),
        Feature(R.string.what_s_new, R.string.email, R.string.source, open = "MORE:ENTRY_FILES", specimen = {}),
        Feature(R.string.source, R.string.email, R.string.source, specimen = {}),
    )

    private fun show(fontScale: Float = 1f, direction: LayoutDirection = LayoutDirection.Ltr) = compose.setContent {
        MaterialTheme {
            val d = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(d.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                NewFeaturesScreen("1.1.0", features, onClose = { closed++ }, onOpen = { opened = it }, rollFrom = null)
            }
        }
    }

    private fun onPage(n: Int) = compose.onNode(
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$n of 3"),
    )

    private val metrics get() = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics

    private fun skipIsAtTheTopEnd(rtl: Boolean = false) {
        val box = compose.onNodeWithText("Skip").fetchSemanticsNode().boundsInWindow
        val width = metrics.widthPixels
        if (rtl) assertTrue("Skip is not at the start", box.right < width * 0.4f) else assertTrue("Skip is not at the end", box.left > width * 0.6f)
        assertTrue("Skip is not at the top", box.top < metrics.heightPixels * 0.2f)
    }

    @Test fun skipIsAtTheTopEndOfTheCoverAndEveryPageAndClosesWithoutPaging() {
        show()
        repeat(4) {
            skipIsAtTheTopEnd()
            if (it < 3) compose.onNodeWithText("Next").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("Skip").performClick()
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    private fun skipClearOfTheMarks(scale: Float, dir: LayoutDirection) {
        show(scale, dir)
        repeat(2) { page ->
            val skip = compose.onNodeWithText("Skip").fetchSemanticsNode().boundsInWindow
            val marks = compose.onNodeWithTag("nf_marks", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
            assertFalse("Skip overlaps the marks ($scale, $dir, page $page)", skip.overlaps(marks))
            val gap = if (dir == LayoutDirection.Ltr) skip.left - marks.right else marks.left - skip.right
            assertTrue("Skip is too close to the marks: $gap ($scale, $dir)", gap >= 8f)
            compose.onNodeWithText("Next").performClick()
            compose.waitForIdle()
        }
        skipIsAtTheTopEnd(dir == LayoutDirection.Rtl)
    }

    @Test fun skipNeverTouchesTheMarksAtNormalSize() = skipClearOfTheMarks(1f, LayoutDirection.Ltr)

    @Test fun skipNeverTouchesTheMarksAtDoubleSize() = skipClearOfTheMarks(2f, LayoutDirection.Ltr)

    @Test fun skipNeverTouchesTheMarksRightToLeft() = skipClearOfTheMarks(1f, LayoutDirection.Rtl)

    @Test fun skipNeverTouchesTheMarksRightToLeftAtDoubleSize() = skipClearOfTheMarks(2f, LayoutDirection.Rtl)

    @Test fun theCoverListsEveryFeatureAndARowJumpsToIt() {
        show()
        compose.onNodeWithText("New in 1.1", substring = true).assertIsDisplayed()
        compose.onNodeWithText("2  What's new").performClick()
        compose.waitForIdle()
        onPage(2).assertIsDisplayed()
    }

    @Test fun nextGoesThroughToDoneAndDoneCloses() {
        show()
        repeat(3) {
            compose.onNodeWithText("Next").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    @Test fun backStepsOnePageAndFromTheCoverItCloses() {
        show()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        onPage(1).assertIsDisplayed()
        compose.onNodeWithText("Back").performClick()
        compose.waitForIdle()
        assertEquals(0, closed)
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        compose.waitForIdle()
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    @Test fun swipingTurnsThePage() {
        show()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        onPage(1).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        onPage(2).assertIsDisplayed()
    }

    @Test fun theOpenButtonNamesThePlaceAndGoesThere() {
        show()
        repeat(2) {
            compose.onNodeWithText("Next").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("Open Entry files").performClick()
        assertEquals("MORE:ENTRY_FILES", opened)
    }

    @Test fun theHeroIsOnePictureWithItsDescriptionAndATapDoesNothing() {
        show()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        val alt = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.captured_dismiss)
        compose.onNode(hasContentDescription(alt)).assertIsDisplayed()
        compose.onNodeWithText("hero one").assertDoesNotExist()
        assertEquals(0, tapped)
    }

    @Test fun atDoubleTextSizeSkipNextAndTheHookAreStillThere() {
        show(fontScale = 2f)
        compose.onNodeWithText("Skip").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Skip").assertIsDisplayed()
        compose.onNodeWithText("Next").assertIsDisplayed()
    }

    @Test fun openLabelsCoverSurfacesAndSections() {
        assertEquals("Entry files", openLabel("MORE:ENTRY_FILES"))
        assertEquals("Journal", openLabel("JOURNAL"))
        assertNull(openLabel("MORE:NOPE"))
    }
}
