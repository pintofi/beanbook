package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.data.EntryDraft
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The entry being typed is handed over as it is typed, and put back, visibly, when the form opens again. */
@RunWith(AndroidJUnit4::class)
class EntryDraftTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val vocabulary = LedgerVocabulary(
        accounts = listOf("Expenses:Food", "Assets:Cash"),
        payees = emptyList(),
        narrations = emptyList(),
        currencies = listOf("EUR"),
        tags = emptyList(),
        declaredAccounts = setOf("Expenses:Food", "Assets:Cash"),
    )

    private val kept = mutableListOf<EntryDraft?>()
    private var discarded = 0

    private fun show(restored: EntryDraft?) {
        val handle = EntryDraftHandle({ restored }, onChange = { kept += it }, onDiscard = { discarded++ })
        compose.setContent {
            MaterialTheme {
                QuickAddScreen(
                    vocabulary = vocabulary,
                    onSave = {},
                    today = LocalDate.parse("2026-09-01"),
                    entryDraft = handle,
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun whatIsTypedIsKeptAfterATypingPause() {
        show(restored = null)

        compose.onNodeWithText("Payee").performTextInput("Corner grocer")
        compose.onNodeWithContentDescription("Account for posting 1").performTextInput("Expenses:Fo")
        compose.waitUntil(5_000) { kept.lastOrNull()?.postings?.firstOrNull()?.account == "Expenses:Fo" }

        assertEquals("Corner grocer", kept.last()?.payee)
    }

    @Test fun anEntryKeptEarlierIsPutBackAndSaidSo() {
        val earlier = EntryDraft(
            date = "2026-08-30", flag = "*", payee = "Bakery", narration = "", commodity = "EUR",
            tags = emptyList(), links = emptyList(), metadata = emptyList(),
            postings = listOf(EntryDraft.Posting("Expenses:Food", "3.5", "", ""), EntryDraft.Posting("", "", "", "")),
        )

        show(restored = earlier)

        compose.onNodeWithText("Picked up where you left off.").assertExists()
        compose.onNodeWithText("Bakery").assertExists()
        compose.onNodeWithText("2026-08-30").assertExists()
        compose.onNodeWithText("3.5").assertExists()
    }

    @Test fun discardEmptiesTheFormAndForgetsTheKeptEntry() {
        show(
            restored = EntryDraft(
                "2026-08-30", "*", "Bakery", "", "EUR", emptyList(), emptyList(), emptyList(), emptyList(),
            ),
        )

        compose.onNodeWithText("Discard").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(1, discarded)
        compose.onAllNodesWithText("Bakery").assertCountEquals(0)
        compose.onAllNodesWithText("Picked up where you left off.").assertCountEquals(0)
        // The empty form is handed over as "nothing to keep", which removes the file.
        compose.waitUntil(5_000) { kept.isNotEmpty() && kept.last() == null }
    }

    @Test fun aDiscardedEntryDoesNotComeBackWhenTheFormOpensAgain() {
        var waiting: EntryDraft? = EntryDraft(
            "2026-08-30", "*", "Bakery", "", "EUR", emptyList(), emptyList(), emptyList(), emptyList(),
        )
        // One handle for both openings, as the screen holding the form keeps it.
        val handle = EntryDraftHandle({ waiting }, onChange = { waiting = it }, onDiscard = { waiting = null })
        var open by mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                if (open) {
                    QuickAddScreen(
                        vocabulary = vocabulary,
                        onSave = {},
                        today = LocalDate.parse("2026-09-01"),
                        entryDraft = handle,
                    )
                }
            }
        }
        compose.onNodeWithText("Discard").performScrollTo().performClick()
        compose.waitForIdle()

        open = false
        compose.waitForIdle()
        open = true
        compose.waitForIdle()

        compose.onAllNodesWithText("Bakery").assertCountEquals(0)
        compose.onAllNodesWithText("Picked up where you left off.").assertCountEquals(0)
    }

    @Test fun aFormThatOpensWithNothingKeptSaysNothing() {
        show(restored = null)

        compose.onAllNodesWithText("Picked up where you left off.").assertCountEquals(0)
    }
}
