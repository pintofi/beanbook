package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.JournalEntry
import io.github.pintofi.beanbook.core.domain.JournalPosting
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Select all takes what was written by hand and nothing Beancount generated. */
@RunWith(AndroidJUnit4::class)
class JournalSelectionTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun entry(narration: String, line: Int, flag: String = "*") = JournalEntry(
        date = "2026-03-01",
        flag = flag,
        payee = null,
        narration = narration,
        tags = emptyList(),
        links = emptyList(),
        postings = listOf(JournalPosting("Assets:Bank", Amount(BigDecimal("1.00"), "USD"))),
        file = "main.beancount",
        line = line,
    )

    @Test fun selectAllLeavesGeneratedEntries() {
        val journal = listOf(
            entry("Written", line = 30),
            entry("Also written", line = 25),
            entry("Padding", line = 20, flag = "P"),
            entry("Summary", line = 15, flag = "S"),
            entry("Generated one", line = 10),
            entry("Generated two", line = 10),
        )
        val snapshot = LedgerSnapshot(
            title = "Test",
            operatingCurrencies = listOf("USD"),
            entryCount = journal.size,
            entryCounts = emptyMap(),
            accounts = emptyList(),
            journal = journal,
            errors = emptyList(),
            includedFiles = emptyList(),
            loadMillis = 0,
        )
        var deleted = emptyList<JournalEntry>()
        compose.setContent { MaterialTheme { JournalScreen(snapshot, onDeleteEntries = { deleted = it }) } }

        compose.onNodeWithText("Written").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Select all entries shown").performClick()
        compose.onNodeWithContentDescription("Delete the selected entries").performClick()
        compose.onNodeWithContentDescription("Delete these 2 entries").performClick()

        assertEquals(listOf("Written", "Also written"), deleted.map { it.narration })
    }
}
