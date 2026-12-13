package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class EditorCompletionTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val file = EditableFile("main.beancount", "/x/main.beancount", 0)
    private var text by mutableStateOf("")

    private fun show() {
        val vocabulary = LedgerVocabulary(
            accounts = listOf("Assets:Bank", "Expenses:Food"),
            payees = listOf("Grocer"),
            narrations = emptyList(),
            currencies = listOf("EUR"),
            tags = listOf("trip"),
        )
        compose.setContent {
            MaterialTheme {
                RawEditorScreen(
                    files = listOf(file),
                    state = EditorState.Editing(file, text, "sha", restoredDraft = false, draftIsStale = false),
                    errors = emptyList(),
                    message = null,
                    onOpen = {},
                    onClose = {},
                    onTextChanged = { text = it },
                    onSave = {},
                    onDiscardDraft = {},
                    vocabulary = vocabulary,
                )
            }
        }
    }

    @Test fun typingAnAccountOffersItAndTappingInsertsIt() {
        show()
        compose.onNodeWithContentDescription("Source of main.beancount").performTextInput("2026-01-01 open Exp")

        compose.waitUntilAtLeastOneExists(hasContentDescription("Insert Expenses:Food"))
        compose.onNodeWithContentDescription("Insert Expenses:Food").assertIsDisplayed().performClick()

        assertEquals("2026-01-01 open Expenses:Food", text)
    }
}
