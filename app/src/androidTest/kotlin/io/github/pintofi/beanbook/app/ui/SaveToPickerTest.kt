package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The "Save to" choice on the entry form: files with any names, and a new file that says what it will include. */
@RunWith(AndroidJUnit4::class)
class SaveToPickerTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val chosen = mutableListOf<String?>()

    private val vocabulary = LedgerVocabulary(
        accounts = emptyList(),
        payees = emptyList(),
        narrations = emptyList(),
        currencies = emptyList(),
        tags = emptyList(),
        declaredAccounts = emptySet(),
    )

    private fun show(selected: String? = null) {
        val targets = SaveTargets(
            files = listOf("ledger.bean", "books/2026.bean"),
            selected = selected,
            defaultFor = { "books/2026.bean" },
            mainFile = "ledger.bean",
            onSelect = { chosen += it },
        )
        compose.setContent {
            MaterialTheme {
                QuickAddScreen(
                    vocabulary = vocabulary,
                    onSave = {},
                    today = LocalDate.parse("2026-09-01"),
                    saveTargets = targets,
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun theDefaultIsNamedAndAnyReadFileCanBePicked() {
        show()

        compose.onNodeWithContentDescription("Choose the file to save to").performClick()
        compose.onNodeWithText("ledger.bean").performClick()

        assertEquals(listOf<String?>("ledger.bean"), chosen)
    }

    @Test fun aNewFileIsCheckedAndTheIncludeLineIsShownBeforeItIsChosen() {
        show()
        compose.onNodeWithContentDescription("Choose the file to save to").performClick()
        compose.onNodeWithText("New file…").performClick()

        compose.onNodeWithText("Use this file").assertIsNotEnabled()
        compose.onNodeWithText("File name").performTextInput("../outside.bean")
        compose.onNodeWithText("Use this file").assertIsNotEnabled()
    }

    @Test fun aValidNewNameShowsTheLineAndIsChosen() {
        show()
        compose.onNodeWithContentDescription("Choose the file to save to").performClick()
        compose.onNodeWithText("New file…").performClick()

        compose.onNodeWithText("File name").performTextInput("books/2027.txt")
        compose.onAllNodesWithText("include \"books/2027.txt\"").assertCountEquals(1)
        compose.onNodeWithText("Use this file").assertIsEnabled().performClick()

        assertEquals(listOf<String?>("books/2027.txt"), chosen)
    }

    @Test fun aChosenFileOutsideTheReadOnesIsLabelledNew() {
        show(selected = "books/2027.txt")

        compose.onNodeWithText("Saves to books/2027.txt").assertExists()
    }
}

/** The settings page: one choice per kind of entry. */
@RunWith(AndroidJUnit4::class)
class EntryFilesScreenTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyKindHasAChoiceAndTheSavedOneIsShown() {
        val set = mutableListOf<Pair<String, String?>>()
        val settings = EntryFilesSettings(
            targets = SaveTargets(
                files = listOf("ledger.bean", "books/2026.bean"),
                selected = null,
                defaultFor = { "books/2026.bean" },
                mainFile = "ledger.bean",
                onSelect = {},
            ),
            defaults = mapOf("NOTE" to "ledger.bean"),
            onSet = { kind, path -> set += kind to path },
        )
        compose.setContent { MaterialTheme { EntryFilesScreen(settings) } }

        compose.onNodeWithText("Transaction").performScrollTo()
        compose.onNodeWithText("Accounts (open and close)").performScrollTo()
        compose.onNodeWithText("ledger.bean").performScrollTo().performClick()
        compose.onAllNodesWithText("books/2026.bean").onFirst().performClick()

        assertEquals(listOf<Pair<String, String?>>("NOTE" to "books/2026.bean"), set)
    }
}
