package io.github.pintofi.beanbook.app.ui

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The screen shows the log as it is now, not as it was at start-up.
 *
 * The first build read the file where the screen's values were assembled, which is at app
 * start: the screen then reported a single "app started" line for the rest of the run, which
 * is the one moment a diagnostics screen must not be wrong about.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DiagnosticsScreenTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val lines = mutableListOf("first line")
    private var reads = 0

    private val copied = mutableListOf<String>()
    private val copiedLines = mutableListOf<String>()
    private val shared = mutableListOf<String>()
    private var systemReads = 0

    private fun show() {
        compose.setContent {
            MaterialTheme {
                DiagnosticsScreen(
                    read = {
                        reads++
                        DiagnosticsRecord(lines.toList(), lines.sumOf { it.length + 1 }.toLong())
                    },
                    onCopy = {},
                    onShare = {},
                    onClear = { lines.clear() },
                    readSystem = {
                        systemReads++
                        listOf("12-12 19:20:53.706 W/Other( 12): from android")
                    },
                    onCopyLine = { copied += it },
                    onCopyLines = { copiedLines += it },
                    onShareText = { shared += it },
                )
            }
        }
    }

    @Test fun readsTheLogWhenTheScreenOpens() {
        lines += "written after the screen was built"
        show()

        compose.waitUntilAtLeastOneExists(hasText("written after the screen was built"))
        compose.onNodeWithText("written after the screen was built").assertIsDisplayed()
        assertEquals("read once for the opening", 1, reads)
    }

    @Test fun countsAndSizeAreReadable() {
        show()

        compose.waitUntilAtLeastOneExists(hasText("1 line · 11 bytes kept on this device"))
        compose.onNodeWithText("1 line · 11 bytes kept on this device").assertIsDisplayed()
    }

    @Test fun clearingReadsAgain() {
        show()

        compose.waitUntilAtLeastOneExists(hasText("first line"))
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Clear it").performClick()

        compose.waitUntilAtLeastOneExists(hasText("Nothing recorded yet."))
        assertEquals("read again after clearing", 2, reads)
    }

    private fun entries() {
        lines.clear()
        lines += "2026-12-12 19:14:48.266 E/Engine: engine failed"
        lines += "    at a.b(C.kt:1)"
        lines += "2026-12-12 19:14:49.000 I/Ledger: ledger loaded"
    }

    @Test fun tapOpensTheWholeLineAndTheButtonCopiesItAsWritten() {
        entries()
        show()
        compose.waitUntilAtLeastOneExists(hasText("ledger loaded"))

        compose.onNodeWithText("engine failed", substring = true).performClick()
        compose.onNodeWithText("Copy line").performClick()

        assertEquals(listOf(lines.take(2).joinToString("\n")), copied)
    }

    @Test fun longPressSelectsAndCopyJoinsTheChosenLinesOldestFirst() {
        entries()
        show()
        compose.waitUntilAtLeastOneExists(hasText("ledger loaded"))

        compose.onNodeWithText("ledger loaded").performTouchInput { longClick() }
        compose.onNodeWithText("1 selected").assertIsDisplayed()
        compose.onNodeWithText("engine failed", substring = true).performClick()
        compose.onNodeWithText("2 selected").assertIsDisplayed()
        compose.onNodeWithContentDescription("Copy").performClick()

        assertEquals(listOf(lines.joinToString("\n")), copiedLines)
        compose.onNodeWithContentDescription("Share").performClick()
        assertEquals(listOf(lines.joinToString("\n")), shared)
        assertEquals("a selection copies nothing as a single line", emptyList<String>(), copied)
    }

    @Test fun doneAndSwitchingTabsEndTheSelection() {
        entries()
        show()
        compose.waitUntilAtLeastOneExists(hasText("ledger loaded"))

        compose.onNodeWithText("ledger loaded").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Done").performClick()
        compose.onAllNodesWithText("1 selected").assertCountEquals(0)

        compose.onNodeWithText("ledger loaded").performTouchInput { longClick() }
        compose.onNodeWithText("System").performClick()
        compose.onAllNodesWithText("1 selected").assertCountEquals(0)
    }

    @Test fun aCrashInTheLogShowsABannerAboveTheLines() {
        lines.clear()
        lines += "2026-12-12 19:14:48.266 E/Diagnostics: crash on main: boom"
        show()

        compose.waitUntilAtLeastOneExists(hasText("The app stopped unexpectedly", substring = true))
    }

    @Test fun anEmptyLogSaysSoInANotice() {
        lines.clear()
        show()

        compose.waitUntilAtLeastOneExists(hasText("Nothing recorded yet."))
    }

    @Test fun turningOffAnErrorChipHidesErrors() {
        entries()
        show()
        compose.waitUntilAtLeastOneExists(hasText("engine failed", substring = true))

        compose.onNodeWithText("1 error").performClick()

        compose.onNodeWithText("ledger loaded").assertIsDisplayed()
        compose.onAllNodesWithText("engine failed", substring = true).assertCountEquals(0)
    }

    @Test fun searchNarrowsTheList() {
        entries()
        show()
        compose.waitUntilAtLeastOneExists(hasText("ledger loaded"))

        compose.onNodeWithText("Search the log").performTextInput("failed")

        compose.onAllNodesWithText("ledger loaded").assertCountEquals(0)
    }

    @Test fun systemIsReadOnlyWhenOpened() {
        show()
        compose.waitUntilAtLeastOneExists(hasText("first line"))
        assertEquals(0, systemReads)

        compose.onNodeWithText("System").performClick()

        compose.waitUntilAtLeastOneExists(hasText("from android"))
        assertEquals(1, systemReads)
    }
}
