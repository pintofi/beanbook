package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorReplaceTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val file = EditableFile("main.beancount", "/x/main.beancount", 0)
    private var text by mutableStateOf("10 USD\n20 USD\ncat concat")

    private fun show() {
        compose.setContent {
            MaterialTheme {
                RawEditorScreen(
                    state = EditorState.Editing(file, text, "sha", restoredDraft = false, draftIsStale = false),
                    errors = emptyList(),
                    message = null,
                    onOpen = {},
                    onClose = {},
                    onTextChanged = { text = it },
                    onSave = {},
                    onDiscardDraft = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Find in file").performClick()
    }

    @Test fun findBringsAMatchFarDownTheFileIntoViewAndBack() {
        text = "needle\n" + "filler\n".repeat(200) + "needle"
        show()
        val editor = compose.onNodeWithContentDescription("Source of main.beancount")
        fun top() = editor.getUnclippedBoundsInRoot().top
        val atStart = top()

        compose.onNodeWithText("Find in file").performTextInput("needle")
        compose.onNodeWithContentDescription("Next match").performClick()
        compose.waitForIdle()
        assert(top() < atStart - 500.dp) { "not scrolled to the second match: ${top()} from $atStart" }

        compose.onNodeWithContentDescription("Previous match").performClick()
        compose.waitForIdle()
        assert(top() > atStart - 100.dp) { "not scrolled back to the first match: ${top()} from $atStart" }
    }

    @Test fun replaceAllChangesEveryMatchAndUndoBringsTheTextBack() {
        show()
        compose.onNodeWithText("Find in file").performTextInput("USD")
        compose.onNodeWithText("Replace with").performTextInput("EUR")
        compose.onNodeWithText("Replace all").performClick()
        assertEquals("10 EUR\n20 EUR\ncat concat", text)
        compose.onNodeWithText("Replaced 2 matches.").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        assertEquals("10 USD\n20 USD\ncat concat", text)
    }

    @Test fun replaceChangesOnlyTheCurrentMatch() {
        show()
        compose.onNodeWithText("Find in file").performTextInput("USD")
        compose.onNodeWithText("Replace with").performTextInput("EUR")
        compose.onNodeWithText("Replace", substring = false).performClick()
        assertEquals("10 EUR\n20 USD\ncat concat", text)
    }

    @Test fun wholeWordSkipsMatchesInsideOtherWords() {
        show()
        compose.onNodeWithText("Find in file").performTextInput("cat")
        compose.onNodeWithText("Whole word").performClick()
        compose.onNodeWithText("1 of 1").assertIsDisplayed()
    }

    @Test fun anInvalidPatternSaysSoAndReplacesNothing() {
        show()
        compose.onNodeWithText("Regex").performClick()
        compose.onNodeWithText("Find in file").performTextInput("(")
        compose.onNodeWithText("Not a valid pattern").assertIsDisplayed()
        assertEquals("10 USD\n20 USD\ncat concat", text)
    }

    @Test fun aRegexReplacementCanUseGroups() {
        show()
        compose.onNodeWithText("Regex").performClick()
        compose.onNodeWithText("Find in file").performTextInput("(\\d+) USD")
        compose.onNodeWithText("Replace with").performTextInput("USD $1")
        compose.onNodeWithText("Replace all").performClick()
        assertEquals("USD 10\nUSD 20\ncat concat", text)
    }

    @Test fun goToLineStartsAtTheLineOfTheCaret() {
        show()
        compose.onAllNodes(hasSetTextAction())[0]
            .performTextInputSelection(TextRange(text.indexOf("cat concat")))
        compose.onNodeWithContentDescription("Go to line").performClick()
        compose.onNode(hasSetTextAction() and hasText("3", substring = false)).assertIsDisplayed()
    }

    @Test fun theDiscardButtonOfARestoredDraftIsNotFlushWithTheEdge() {
        compose.setContent {
            MaterialTheme {
                RawEditorScreen(
                    state = EditorState.Editing(file, text, "sha", restoredDraft = true, draftIsStale = false),
                    errors = emptyList(),
                    message = null,
                    onOpen = {},
                    onClose = {},
                    onTextChanged = {},
                    onSave = {},
                    onDiscardDraft = {},
                )
            }
        }
        compose.onNodeWithText("Restored unsaved changes from your last session.").assertIsDisplayed()
        val left = compose.onNodeWithText("Discard restored changes").getUnclippedBoundsInRoot().left
        assertEquals("the button starts ${left} from the edge", true, left >= 12.dp)
    }
}
