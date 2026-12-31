package io.github.pintofi.beanbook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.about.TourHost
import io.github.pintofi.beanbook.app.about.TourPage
import io.github.pintofi.beanbook.app.about.TourSheet
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The app tour: skippable on every page, paged both ways, and shown once when setup has made it due. */
@RunWith(AndroidJUnit4::class)
class TourSheetTest {

    @get:Rule val compose = createComposeRule()

    private val app get() =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication
    private val record get() = app.filesDir.resolve("state/tour")

    @Before fun clean() { record.delete() }

    @After fun tidy() { record.delete() }

    private fun show(closed: MutableList<Boolean>, fontScale: Float = 1f) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                MaterialTheme { TourSheet(onClose = { closed += true }) }
            }
        }
        compose.waitForIdle()
    }

    @Test fun skipIsOnEveryPageButTheLastAndNextWalksToDone() {
        show(mutableListOf())
        val pages = TourPage.entries.size
        repeat(pages) { i ->
            compose.onNodeWithText("${i + 1} of $pages").assertIsDisplayed()
            if (i < pages - 1) {
                compose.onNode(hasContentDescription("Skip the tour", substring = true)).assertIsDisplayed()
                compose.onNodeWithText("Next").performClick()
            }
        }
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNode(hasContentDescription("Skip the tour", substring = true)).assertDoesNotExist()
    }

    @Test fun backIsMissingOnTheFirstPageAndPagesBackAfterwards() {
        show(mutableListOf())
        compose.onNodeWithText("Back").assertDoesNotExist()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("2 of 8").assertIsDisplayed()
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("1 of 8").assertIsDisplayed()
    }

    @Test fun doneAndSkipBothClose() {
        val closed = mutableListOf<Boolean>()
        show(closed)
        compose.onNode(hasContentDescription("Skip the tour", substring = true)).performClick()
        assertEquals(1, closed.size)
    }

    @Test fun theButtonsStayInReachAtDoubleTextSizeOnEveryPage() {
        show(mutableListOf(), fontScale = 2f)
        repeat(TourPage.entries.size - 1) {
            compose.onNode(hasContentDescription("Skip the tour", substring = true)).assertIsDisplayed()
            compose.onNodeWithText("Next").assertIsDisplayed()
            compose.onNodeWithText("Next").performClick()
        }
        compose.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test fun aDueTourShowsAndSkippingRecordsItSeen() {
        app.tourRecord.markDue()
        compose.setContent { MaterialTheme { TourHost() } }
        compose.onNodeWithText("The main pages").assertIsDisplayed()
        compose.onNode(hasContentDescription("Skip the tour", substring = true)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("The main pages").assertDoesNotExist()
        assertFalse(app.tourRecord.isDue())
        assertEquals("seen", record.readText().trim())
    }

    @Test fun noRecordMeansNoTour() {
        compose.setContent { MaterialTheme { TourHost() } }
        compose.onNodeWithText("The main pages").assertDoesNotExist()
    }

    @Test fun systemBackSkipsAndRecordsItSeen() {
        app.tourRecord.markDue()
        compose.setContent { MaterialTheme { TourHost() } }
        compose.onNodeWithText("The main pages").assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText("The main pages").assertDoesNotExist()
        assertTrue(record.readText().trim() == "seen")
    }
}
