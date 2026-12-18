package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.about.Feature
import io.github.pintofi.beanbook.app.about.NewFeaturesScreen
import io.github.pintofi.beanbook.app.about.openLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The full-screen page of a release's new features. */
@RunWith(AndroidJUnit4::class)
class NewFeaturesScreenTest {
    @get:Rule val compose = createComposeRule()

    private var closed = 0
    private var opened: String? = null
    private var tapped = 0

    private val features = listOf(
        Feature(R.string.captured_heading, R.string.captured_add, R.string.captured_dismiss, specimen = {
            Text("specimen one", Modifier.clickable { tapped++ })
        }),
        Feature(R.string.what_s_new, R.string.email, R.string.captured_dismiss, open = "MORE:ENTRY_FILES", specimen = {}),
        Feature(R.string.source, R.string.email, R.string.captured_dismiss, specimen = {}),
    )

    private fun show(fontScale: Float = 1f) = compose.setContent {
        MaterialTheme {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                NewFeaturesScreen("1.1.0", features, onClose = { closed++ }, onOpen = { opened = it }, rollFrom = null)
            }
        }
    }

    private fun onPage(n: Int) = compose.onNode(
        androidx.compose.ui.test.SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription,
            "$n of 3",
        ),
    )

    private fun skipIsAtTopRight() {
        val width = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.widthPixels
        val height = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.heightPixels
        val box = compose.onNodeWithText("Skip").fetchSemanticsNode().boundsInWindow
        assertTrue("Skip is not at the end: ${box.left} of $width", box.left > width * 0.6f)
        assertTrue("Skip is not at the top: ${box.top} of $height", box.top < height * 0.2f)
    }

    @Test fun skipIsAtTheTopRightOfEveryPageAndClosesWithoutPaging() {
        show()
        repeat(3) {
            skipIsAtTopRight()
            if (it < 2) compose.onNodeWithText("Next").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("Skip").performClick()
        assertEquals(1, closed)
    }

    @Test fun nextGoesThroughToDoneAndDoneCloses() {
        show()
        compose.onNodeWithText("New in 1.1").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Done").performClick()
        assertEquals(1, closed)
    }

    @Test fun backStepsOnePageAndFromTheFirstPageItCloses() {
        show()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        onPage(2).assertIsDisplayed()
        compose.onNodeWithText("Back").performClick()
        compose.waitForIdle()
        onPage(1).assertIsDisplayed()
        assertEquals(0, closed)
        androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    @Test fun swipingTurnsThePage() {
        show()
        onPage(1).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        onPage(2).assertIsDisplayed()
    }

    @Test fun theOpenButtonNamesThePlaceAndGoesThere() {
        show()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Open Entry files").performClick()
        assertEquals("MORE:ENTRY_FILES", opened)
    }

    @Test fun theSpecimenIsOnePictureWithItsDescriptionAndATapDoesNothing() {
        show()
        compose.onNode(hasContentDescription(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.captured_dismiss))).assertIsDisplayed()
        compose.onNodeWithText("specimen one").assertDoesNotExist()
        assertEquals(0, tapped)
    }

    @Test fun atDoubleTextSizeSkipNextAndTheBodyAreStillThere() {
        show(fontScale = 2f)
        compose.onNodeWithText("Skip").assertIsDisplayed()
        compose.onNodeWithText("Next").assertIsDisplayed()
        compose.onNodeWithText("Add").assertIsDisplayed()
    }

    @Test fun openLabelsCoverSurfacesAndSections() {
        assertEquals("Entry files", openLabel("MORE:ENTRY_FILES"))
        assertEquals("Journal", openLabel("JOURNAL"))
        assertNull(openLabel("MORE:NOPE"))
    }
}
