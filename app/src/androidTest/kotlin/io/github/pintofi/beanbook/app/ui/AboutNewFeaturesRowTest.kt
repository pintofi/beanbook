package io.github.pintofi.beanbook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.about.AboutSection
import io.github.pintofi.beanbook.app.about.Feature
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** About's row that opens the new features page again. */
@RunWith(AndroidJUnit4::class)
class AboutNewFeaturesRowTest {
    @get:Rule val compose = createComposeRule()

    private val page = "1.1.0" to listOf(
        Feature(R.string.captured_heading, R.string.captured_add, R.string.captured_dismiss, specimen = {}),
    )

    @Test fun theRowOpensThePageAndLeavesTheRecordOfTheVersionShownAlone() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication
        val before = app.whatsNewRecord.seen()
        compose.setContent { MaterialTheme { AboutSection(onOpenLicences = {}, page = page) } }

        compose.onNodeWithText("New in 1.1").performScrollTo().performClick()
        compose.onNodeWithText("Ready to add").assertIsDisplayed()
        compose.onNodeWithText("Skip").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Ready to add").assertDoesNotExist()
        assertEquals(before, app.whatsNewRecord.seen())
    }

    @Test fun withNoPageThereIsNoRow() {
        compose.setContent { MaterialTheme { AboutSection(onOpenLicences = {}, page = null) } }

        compose.onNodeWithText("What's new").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("New in 1.1").assertDoesNotExist()
    }
}
