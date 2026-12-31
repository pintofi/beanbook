package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.AccountBalance
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.JournalEntry
import io.github.pintofi.beanbook.core.domain.JournalPosting
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Balances folds, and folding hides rows rather than money.
 *
 * The dangerous failure is not a branch that will not open — it is a collapsed branch whose
 * figures vanish from the screen, which reads as a ledger that has lost something.
 */
@RunWith(AndroidJUnit4::class)
class BalancesTreeTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun balance(name: String, value: String) =
        AccountBalance(name, listOf(Amount(BigDecimal(value), "USD")))

    private val snapshot = LedgerSnapshot(
        title = "Test",
        operatingCurrencies = listOf("USD"),
        entryCount = 0,
        entryCounts = emptyMap(),
        accounts = listOf(
            balance("Assets:Bank:Checking", "100.00"),
            balance("Assets:Bank:Savings", "250.00"),
            balance("Assets:Cash", "20.00"),
            balance("Expenses:Food", "5.00"),
        ),
        journal = emptyList(),
        errors = emptyList(),
        includedFiles = emptyList(),
        loadMillis = 0,
    )

    private fun render() {
        compose.setContent { MaterialTheme { BalancesScreen(snapshot) } }
        compose.waitForIdle()
    }

    @Test fun aBranchOpensAndTheAccountsUnderItAppear() {
        render()
        compose.onNodeWithText("Checking").assertDoesNotExist()
        compose.onNodeWithContentDescription("Assets:Bank, collapsed").performClick()
        compose.onNodeWithText("Checking").assertIsDisplayed()
        compose.onNodeWithText("Savings").assertIsDisplayed()
    }

    @Test fun aFoldedBranchStillShowsWhatIsInsideIt() {
        render()
        // Assets:Bank is collapsed, and 100.00 + 250.00 is the figure standing in for the
        // two rows it hides. The root above it totals 370.00, so this figure is the folded
        // branch's own and nothing else's.
        compose.onNodeWithText("350.00 USD").assertIsDisplayed()
        compose.onNodeWithText("370.00 USD").assertIsDisplayed()
    }

    @Test fun aRootCanBeFoldedAway() {
        render()
        compose.onNodeWithText("Food").assertIsDisplayed()
        compose.onNodeWithContentDescription("Expenses, expanded").performClick()
        compose.onNodeWithText("Food").assertDoesNotExist()
        // The root's own total stays: the money is folded out of sight, not out of the books.
        compose.onNodeWithText("Expenses").assertIsDisplayed()
    }

    @Test fun aBranchStillFoldsUnderAFilterThatIsNotOnAccounts() {
        val spent = JournalEntry(
            date = "2026-08-01", flag = "*", payee = "Grocer", narration = null, tags = emptyList(),
            links = emptyList(), file = "main.beancount", line = 1,
            postings = listOf(
                JournalPosting("Assets:Bank:Checking", Amount(BigDecimal("-5.00"), "USD")),
                JournalPosting("Expenses:Food", Amount(BigDecimal("5.00"), "USD")),
            ),
        )
        compose.setContent { MaterialTheme { BalancesScreen(snapshot.copy(journal = listOf(spent))) } }
        compose.onNodeWithContentDescription("Filters: period, text, tags, amount and account").performClick()
        compose.onNodeWithContentDescription("Filter by payee").performScrollTo().performTextInput("Grocer")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithContentDescription("Expenses, expanded").performClick()
        compose.onNodeWithText("Food").assertDoesNotExist()
    }

    @Test fun filteringOpensEveryBranchItMatches() {
        render()
        compose.onNodeWithContentDescription("Filters: period, text, tags, amount and account").performClick()
        compose.onNodeWithContentDescription("Filter by account").performScrollTo().performTextInput("Savings")
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        // A search that hid its own result behind a fold would have answered nothing. By
        // content description, because the filter chip now holds the word "Savings" too.
        compose.onNodeWithContentDescription("Assets:Bank:Savings").assertIsDisplayed()
    }

    @Test fun aBranchOpensFromItsRowAndEndsWithAllOfThem() {
        render()
        val cash = { compose.onNodeWithText("Cash").getBoundsInRoot().top }
        val closed = cash()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Assets:Bank, collapsed").performClick()
        var last = closed
        var partWay = false
        repeat(60) {
            compose.mainClock.advanceTimeByFrame()
            val now = cash()
            assertTrue("moved back up", now >= last)
            if (now > closed && now < closed + 60.dp) partWay = true
            last = now
        }
        assertTrue("never seen part open", partWay)
        compose.onNodeWithText("Checking").assertIsDisplayed()
        compose.onNodeWithText("Savings").assertIsDisplayed()
    }

    /** A search holds every branch open, so tapping one must not fold what it found. */
    @Test fun tappingABranchDuringASearchLeavesTheFoundRows() {
        render()
        compose.onNodeWithContentDescription("Filters: period, text, tags, amount and account").performClick()
        compose.onNodeWithContentDescription("Filter by account").performScrollTo().performTextInput("Assets")
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        fun found() = compose.onNodeWithContentDescription("Assets:Bank:Savings").getBoundsInRoot()
        val savings = found()
        compose.mainClock.autoAdvance = false
        for (branch in listOf("Assets:Bank, expanded", "Assets, expanded")) {
            compose.onNodeWithContentDescription(branch).performClick()
            repeat(30) {
                compose.mainClock.advanceTimeByFrame()
                assertEquals(savings, found())
            }
        }
    }
}
