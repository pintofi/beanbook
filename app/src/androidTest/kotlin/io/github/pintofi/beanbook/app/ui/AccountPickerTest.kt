package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.AccountBalance
import io.github.pintofi.beanbook.core.domain.AccountNames
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The accounts behind an account field: chosen at any depth, or opened and brought back. */
@RunWith(AndroidJUnit4::class)
class AccountPickerTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    // A ledger that renames its categories, with a parent that is itself an account and one closed account.
    private val names = AccountNames(assets = "Aktiva", expenses = "Aufwand")
    private val accounts = listOf(
        AccountBalance("Aktiva:Bank", emptyList()),
        AccountBalance("Aktiva:Bank:Birch", emptyList()),
        AccountBalance("Aktiva:Bank:Old", emptyList(), closed = "2020-01-01"),
        AccountBalance("Aufwand:Food:Bread", emptyList()),
    )
    private var picked: String? = null
    private var asked: AccountRequest? = null

    private fun show(canOpen: Boolean = true) {
        val choosing = AccountChoosing(accounts, names, if (canOpen) ({ asked = it }) else null)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalAccountChoosing provides choosing) {
                    accountPickerButton("the account", "2026-01-05") { picked = it }?.invoke()
                }
            }
        }
        compose.onNodeWithContentDescription("Choose the account from your accounts").performClick()
    }

    private fun tap(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    @Test fun anAccountIsChosenThreeLevelsDown() {
        show()
        compose.onNodeWithText("Aufwand").performScrollTo().performClick()
        tap("Show the accounts in Aufwand:Food")
        tap("Choose Aufwand:Food:Bread")
        compose.waitForIdle()
        assertEquals("Aufwand:Food:Bread", picked)
    }

    @Test fun aParentThatIsAnAccountIsChosenByItsNameAndClosedOnesAreLeftOut() {
        show()
        compose.onNodeWithText("Aktiva").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Show the accounts in Aktiva:Bank").performClick()
        compose.onNodeWithContentDescription("Choose Aktiva:Bank:Birch").assertExists()
        compose.onNodeWithContentDescription("Choose Aktiva:Bank:Old").assertDoesNotExist()
        tap("Choose Aktiva:Bank")
        compose.waitForIdle()
        assertEquals("Aktiva:Bank", picked)
    }

    @Test fun aNewAccountStartsInTheCategoryLookedInto() {
        show()
        compose.onNodeWithText("Aufwand").performScrollTo().performClick()
        compose.onNodeWithText("New account").performClick()
        compose.waitForIdle()
        assertEquals("Aufwand", asked?.root)
        assertEquals("2026-01-05", asked?.date)
    }

    @Test fun whereNoAccountCanBeOpenedNoneIsOffered() {
        show(canOpen = false)
        compose.onNodeWithText("New account").assertDoesNotExist()
    }

    @Test fun anAccountOpenedForTheFormIsHandedBack() {
        var listed by mutableStateOf(accounts)
        var used: String? = null
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalAccountRequest provides AccountRequest("Aufwand", "2026-01-05") { used = it },
                ) {
                    AccountsScreen(accounts = listed, names = names, onSave = {}, message = null)
                }
            }
        }
        // Unfolded, on the entry's own date.
        compose.onNodeWithText("2026-01-05").assertExists()
        compose.onNodeWithText("in your entry", substring = true).assertDoesNotExist()

        listed = accounts + AccountBalance("Aufwand:Tea", emptyList())
        compose.onNodeWithText("Use Aufwand:Tea in your entry").performClick()
        compose.waitForIdle()
        assertEquals("Aufwand:Tea", used)
    }
}
