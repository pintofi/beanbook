package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import io.github.pintofi.beanbook.core.domain.ViewRequest
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.core.domain.AccountBalance
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.Cost
import io.github.pintofi.beanbook.core.domain.JournalEntry
import io.github.pintofi.beanbook.core.domain.JournalPosting
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import io.github.pintofi.beanbook.core.domain.PriceRate
import io.github.pintofi.beanbook.core.domain.Valuation
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Home, Journal and Balances offer the same Filters button and the same choice of basis. */
@RunWith(AndroidJUnit4::class)
class FiltersAndBasisTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun usd(n: String) = Amount(BigDecimal(n), "USD")

    private val ledger = LedgerSnapshot(
        title = "Brokerage",
        operatingCurrencies = listOf("USD"),
        entryCount = 1,
        entryCounts = mapOf("Transaction" to 1),
        accounts = listOf(AccountBalance("Assets:Broker", listOf(Amount(BigDecimal("10"), "AAPL")))),
        journal = listOf(
            JournalEntry(
                date = "2026-03-01", flag = "*", payee = "Broker", narration = "Buy shares",
                tags = emptyList(), links = emptyList(),
                postings = listOf(
                    JournalPosting(
                        "Assets:Broker", Amount(BigDecimal("10"), "AAPL"),
                        cost = Cost(usd("100"), null, null),
                    ),
                    JournalPosting("Assets:Cash", usd("-1000")),
                ),
                file = "main.beancount", line = 3,
            ),
        ),
        errors = emptyList(), includedFiles = emptyList(), loadMillis = 0,
        rates = listOf(PriceRate("AAPL", "USD", BigDecimal("150"))),
    )

    private fun chooseBasis(basis: Valuation) {
        ValuationPreference(InstrumentationRegistry.getInstrumentation().targetContext).write(basis)
    }

    @Test fun theJournalShowsItsAmountsOnTheChosenBasis() {
        compose.setContent { MaterialTheme { JournalScreen(ledger) } }

        compose.onNodeWithContentDescription("Show amounts Units").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("10 AAPL", substring = true).assertIsDisplayed()

        compose.onNodeWithContentDescription("Show amounts At cost").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("1000", substring = true).assertIsDisplayed()

        compose.onNodeWithContentDescription("Show amounts Market value").performClick()
        compose.waitForIdle()
        // 10 AAPL at 150 USD; the units stay beneath it.
        compose.onNodeWithText("1500", substring = true).assertIsDisplayed()
        compose.onNodeWithText("10 AAPL", substring = true).assertIsDisplayed()
    }

    @Test fun theChoiceIsTheSameOneHomeAndBalancesUse() {
        chooseBasis(Valuation.COST)
        compose.setContent { MaterialTheme { JournalScreen(ledger) } }
        compose.onNodeWithText("1000", substring = true).assertIsDisplayed()
        // Changing it here is changing it for the app.
        compose.onNodeWithContentDescription("Show amounts Units").performClick()
        compose.waitForIdle()
        assertEquals(
            Valuation.UNITS,
            ValuationPreference(InstrumentationRegistry.getInstrumentation().targetContext).read(),
        )
        chooseBasis(Valuation.VALUE)
    }

    private val filtersButton = "Filters: period, text, tags, amount and account"

    @Test fun theJournalOpensTheFiltersSheet() {
        compose.setContent { MaterialTheme { JournalScreen(ledger) } }
        compose.onNodeWithContentDescription(filtersButton).performClick()
        compose.onNodeWithText("Period").assertIsDisplayed()
        compose.onNodeWithContentDescription("Filter by period").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Filter by text").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Filter by tags or links").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Filter by amount").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Filter by account").performScrollTo().assertIsDisplayed()
    }

    @Test fun aPayeeCanBeChosenInTheSheetAndIsSaidAsAChip() {
        val shared = LedgerFilterState()
        compose.setContent {
            CompositionLocalProvider(LocalLedgerFilter provides shared) { MaterialTheme { JournalScreen(ledger) } }
        }
        compose.onNodeWithContentDescription(filtersButton).performClick()
        compose.onNodeWithContentDescription("Filter by payee").performScrollTo().performTextInput("Corner")
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Payee: Corner").assertIsDisplayed()
        assert(shared.filter.payee == "Corner") { "the payee reached the filter as \"${shared.filter.payee}\"" }
    }

    @Test fun thePeriodPickerFillsTheTimeField() {
        compose.setContent { MaterialTheme { JournalScreen(ledger) } }
        compose.onNodeWithContentDescription(filtersButton).performClick()
        compose.onNodeWithText("Choose a period").performScrollTo().performClick()
        compose.onNodeWithText("Year").performClick()
        compose.onNodeWithText("Use this period").performClick()
        compose.onNodeWithContentDescription("Filter by period").performScrollTo()
            .assertTextContains(java.time.LocalDate.now().year.toString())
    }

    @Test fun homeHasTheFiltersButtonToo() {
        compose.setContent { MaterialTheme { HomeScreen(ledger = ledger, hideAmounts = false) } }
        compose.onNodeWithContentDescription(filtersButton).performClick()
        compose.onNodeWithText("Period").assertIsDisplayed()
    }

    @Test fun theSearchRowGivesWayToAScrolledListButNotToASearchInUse() {
        val long = ledger.copy(journal = List(40) { ledger.journal.single().copy(line = it + 1) })
        val shared = LedgerFilterState()
        compose.setContent {
            CompositionLocalProvider(LocalLedgerFilter provides shared) { MaterialTheme { JournalScreen(long) } }
        }
        val search = compose.onNodeWithContentDescription("Search entries by", substring = true)
        compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        search.assertDoesNotExist()

        compose.runOnIdle { shared.setQuery("Buy") }
        search.assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        search.assertIsDisplayed()
    }

    @Test fun aPeriodIsSaidAndCanBeCleared() {
        val shared = LedgerFilterState().apply { setView(ViewRequest(time = "2026-03")) }
        compose.setContent {
            CompositionLocalProvider(LocalLedgerFilter provides shared) { MaterialTheme { JournalScreen(ledger) } }
        }
        compose.onNodeWithText("Time: 2026-03").assertIsDisplayed()
        compose.onNodeWithContentDescription("Remove the period 2026-03").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Time: 2026-03").assertDoesNotExist()
    }
}
