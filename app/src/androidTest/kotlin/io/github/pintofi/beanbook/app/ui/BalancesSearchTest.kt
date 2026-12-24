package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.AccountBalance
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Balances' search looks an account up without narrowing the page underneath. */
@RunWith(AndroidJUnit4::class)
class BalancesSearchTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun usd(name: String) = AccountBalance(name, listOf(Amount(BigDecimal("4"), "USD")))

    private val ledger = LedgerSnapshot(
        title = "Test",
        operatingCurrencies = listOf("USD"),
        entryCount = 0,
        entryCounts = emptyMap(),
        accounts = listOf(usd("Assets:Cash"), usd("Expenses:Food:Bread")),
        journal = emptyList(),
        errors = emptyList(),
        includedFiles = emptyList(),
        loadMillis = 0,
    )

    /** The search is a window over the page, whose own rows carry the same names. */
    private fun inSearch(name: String) =
        compose.onNode(hasContentDescription(name) and hasAnyAncestor(isDialog()))

    @Test fun anAccountIsFoundByPartOfItsNameParentsIncluded() {
        compose.setContent { MaterialTheme { BalancesScreen(ledger) } }

        compose.onNodeWithContentDescription("Search accounts").performClick()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("foo")
        compose.waitForIdle()

        // Nothing was posted to the parent itself; its row in the tree exists, so it is found too.
        inSearch("Expenses:Food").assertExists()
        inSearch("Expenses:Food:Bread").assertExists()
        inSearch("Assets:Cash").assertDoesNotExist()
    }
}
