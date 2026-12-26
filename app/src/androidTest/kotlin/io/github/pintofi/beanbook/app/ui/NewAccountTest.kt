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
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.AccountBalance
import io.github.pintofi.beanbook.core.domain.AccountNames
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A new account asked for by an account field: opened on Accounts and brought back. */
@RunWith(AndroidJUnit4::class)
class NewAccountTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val names = AccountNames(expenses = "Aufwand")
    private val accounts = listOf(AccountBalance("Aufwand:Food", emptyList()))

    @Test fun theButtonAsksUnderTheCategoryBeingTyped() {
        var asked: AccountRequest? = null
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalNewAccount provides { asked = it }) {
                    newAccountButton("the account", "Aufwand:Te", "2026-01-05") {}?.invoke()
                }
            }
        }
        compose.onNodeWithContentDescription("Open a new account for the account").performClick()
        compose.waitForIdle()
        assertEquals("Aufwand", asked?.root)
        assertEquals("2026-01-05", asked?.date)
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
