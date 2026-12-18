package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.about.Feature
import io.github.pintofi.beanbook.app.about.WhatsNewHost
import io.github.pintofi.beanbook.core.data.WhatsNewRecord
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The order and the memory of What's new followed by the page of new features. */
@RunWith(AndroidJUnit4::class)
class WhatsNewHostTest {
    @get:Rule val compose = createComposeRule()

    private val dir = File(System.getProperty("java.io.tmpdir"), "host-${System.nanoTime()}").apply { mkdirs() }
    private val record = WhatsNewRecord(dir)

    private val page = "1.1.0" to listOf(
        Feature(R.string.captured_heading, R.string.captured_add, R.string.captured_dismiss, android.R.drawable.ic_dialog_info, android.R.drawable.ic_dialog_info),
    )

    @After fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun host(current: String, fresh: Boolean? = false, onHeld: (Boolean) -> Unit = {}) {
        compose.setContent {
            MaterialTheme {
                Column {
                    val held = WhatsNewHost(freshInstall = fresh, current = current, page = page, record = record)
                    onHeld(held)
                    Text(if (held) "held" else "free")
                }
            }
        }
    }

    @Test fun anUpdateIntoTheLineShowsWhatsNewThenTheFeaturesThenHoldsTheOtherNoticeBack() {
        record.markSeen("1.0.8")
        host("1.1.2")

        compose.onNodeWithText("What's new").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Ready to add").assertIsDisplayed()
        compose.onNodeWithText("Skip tour").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Ready to add").assertDoesNotExist()
        compose.onNodeWithText("held").assertIsDisplayed()
        assertEquals("1.1.2", record.seen())
    }

    @Test fun aPatchInsideTheLineShowsWhatsNewOnlyAndAfterwardsNothingShowsAgain() {
        record.markSeen("1.1.0")
        host("1.1.1")

        compose.onNodeWithText("What's new").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ready to add").assertDoesNotExist()
        assertEquals("1.1.1", record.seen())
    }

    @Test fun theSameVersionAgainShowsNothingAndHoldsNothing() {
        record.markSeen("1.1.2")
        host("1.1.2")

        compose.onNodeWithText("What's new").assertDoesNotExist()
        compose.onNodeWithText("free").assertIsDisplayed()
    }

    @Test fun aFreshInstallRecordsTheVersionAndShowsNothing() {
        host("1.1.2", fresh = true)

        compose.onNodeWithText("What's new").assertDoesNotExist()
        compose.onNodeWithText("free").assertIsDisplayed()
        assertEquals("1.1.2", record.seen())
    }

    @Test fun theFeaturePageKeepsItsPlaceWhenTheStateIsSavedAndRestored() {
        record.markSeen("1.0.8")
        val restore = StateRestorationTester(compose)
        restore.setContent {
            MaterialTheme { WhatsNewHost(freshInstall = false, current = "1.1.2", page = page, record = record) }
        }
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Ready to add").assertIsDisplayed()

        restore.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Ready to add").assertIsDisplayed()
        assertEquals("1.0.8", record.seen())
    }
}
