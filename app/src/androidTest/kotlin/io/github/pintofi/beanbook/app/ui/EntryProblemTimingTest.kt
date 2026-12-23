package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** When the entry form says something is wrong: not before the field is reached, and everything on Save. */
@RunWith(AndroidJUnit4::class)
class EntryProblemTimingTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val vocabulary = LedgerVocabulary(
        accounts = listOf("Expenses:Food", "Assets:Cash"),
        payees = emptyList(),
        narrations = emptyList(),
        currencies = listOf("EUR"),
        tags = emptyList(),
        declaredAccounts = setOf("Expenses:Food", "Assets:Cash"),
    )

    private val saved = mutableListOf<TransactionDraft>()

    private fun show() {
        compose.setContent {
            MaterialTheme {
                QuickAddScreen(
                    vocabulary = vocabulary,
                    onSave = { saved += it },
                    today = LocalDate.parse("2026-09-01"),
                )
            }
        }
        compose.waitForIdle()
    }

    private fun said(text: String) = compose.onAllNodesWithText(text, substring = true, ignoreCase = true)

    @Test fun nothingIsCalledWrongWhileTheFirstAccountIsBeingTyped() {
        show()

        compose.onNodeWithContentDescription("Account for posting 1").performTextInput("Exp")
        compose.waitForIdle()

        said("needs at least two postings").assertCountEquals(0)
        said("not a valid account").assertCountEquals(0)
    }

    @Test fun savingWithProblemsSaysAllOfThemAndWritesNothing() {
        show()
        compose.onNodeWithContentDescription("Account for posting 1").performTextInput("Exp")

        compose.onNodeWithText("Save entry").assertIsEnabled().performClick()
        compose.waitForIdle()

        said("needs at least two postings").assertCountEquals(1)
        assertEquals("nothing may be written", 0, saved.size)
    }

    @Test fun saveOnAnEmptyFormSaysWhatIsMissing() {
        show()

        compose.onNodeWithText("Save entry").performClick()
        compose.waitForIdle()

        said("needs at least two postings").assertCountEquals(1)
        // Brought into view, not left somewhere down the scroll.
        said("needs at least two postings").onFirst().assertIsDisplayed()
        assertEquals(0, saved.size)
    }

    @Test fun theKeyboardCarriesAnEntryFromTheFirstAccountToTheLastAmount() {
        show()
        val account1 = compose.onNode(hasContentDescription("Account for posting 1"))
        account1.performClick()
        account1.performTextInput("Expenses:Fo")
        compose.onNodeWithContentDescription("Use Expenses:Food").performClick()
        compose.waitForIdle()

        // Choosing the account moves on to its amount.
        compose.onNode(isFocused()).assert(hasText("Amount"))
        compose.onNode(isFocused()).performTextInput("12")
        compose.onNode(isFocused()).performImeAction()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Account for posting 2").assertIsFocused()
    }

    @Test fun withTheAmountTypedFirstTheFirstAccountLeadsToTheSecond() {
        show()
        compose.onAllNodesWithText("Amount")[0].performTextInput("12")
        val account1 = compose.onNodeWithContentDescription("Account for posting 1")
        account1.performClick()
        account1.performTextInput("Expenses:Fo")
        compose.onNodeWithContentDescription("Use Expenses:Food").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Account for posting 2").assertIsFocused()
    }

    @Test fun anEntryThatDoesNotBalanceIsSaidOnce() {
        show()
        compose.onNodeWithContentDescription("Account for posting 1").performTextInput("Expenses:Food")
        compose.onAllNodesWithText("Amount")[0].performTextInput("10")
        compose.onNodeWithContentDescription("Account for posting 2").performTextInput("Assets:Cash")
        compose.onAllNodesWithText("Amount")[1].performTextInput("5")
        compose.onNodeWithText("Save entry").performClick()
        compose.waitForIdle()

        said("does not balance").assertCountEquals(1)
        assertEquals(0, saved.size)
    }
}
