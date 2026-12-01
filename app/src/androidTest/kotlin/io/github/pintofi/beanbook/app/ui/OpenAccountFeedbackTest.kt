package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.AccountNames
import io.github.pintofi.beanbook.core.domain.DirectiveDraft
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opening an account: what is typed stays until it is opened, and a refusal is beside the button. */
@RunWith(AndroidJUnit4::class)
class OpenAccountFeedbackTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var message by mutableStateOf<String?>(null)
    private val saved = mutableListOf<DirectiveDraft>()

    private fun show() {
        compose.setContent {
            MaterialTheme {
                AccountsScreen(
                    accounts = emptyList(), names = AccountNames.DEFAULT, onSave = { saved += it },
                    message = message, projectKey = "a",
                )
            }
        }
        compose.onNodeWithText("Name under Assets").performScrollTo().performTextInput("Bank:Savings")
    }

    @Test fun aRefusalKeepsWhatWasTypedAndSaysWhyBesideTheButton() {
        show()
        compose.onNodeWithText("Open account").performScrollTo().performClick()
        assertEquals(1, saved.size)

        message = "Not saved: the ledger would have an error. Your ledger is unchanged."
        compose.waitForIdle()

        compose.onNodeWithText("Name under Assets").assertTextContains("Bank:Savings")
        compose.onNodeWithText("Not saved: the ledger would have an error.", substring = true)
            .performScrollTo().assertIsDisplayed()
    }

    @Test fun aSavedAccountClearsTheForm() {
        show()
        compose.onNodeWithText("Open account").performScrollTo().performClick()

        message = "Opened Assets:Bank:Savings."
        compose.waitForIdle()

        compose.onNodeWithText("Name under Assets").performScrollTo().assertTextContains("")
        compose.onNodeWithText("Bank:Savings").assertDoesNotExist()
    }
}
