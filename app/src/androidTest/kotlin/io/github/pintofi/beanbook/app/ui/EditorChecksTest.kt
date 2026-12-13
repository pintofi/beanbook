package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.engine.EditorChecks
import io.github.pintofi.beanbook.core.domain.LedgerError
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorChecksTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val file = EditableFile("main.beancount", "/x/main.beancount", 0)
    private var saved = 0

    private fun show(checks: EditorChecks) {
        compose.setContent {
            MaterialTheme {
                RawEditorScreen(
                    files = listOf(file),
                    state = EditorState.Editing(
                        file, "bad line\nnext", "sha", restoredDraft = false, draftIsStale = false,
                    ),
                    errors = emptyList(),
                    message = null,
                    onOpen = {},
                    onClose = {},
                    onTextChanged = {},
                    onSave = { saved++ },
                    onDiscardDraft = {},
                    checks = checks,
                )
            }
        }
    }

    private val boom = EditorChecks(
        listOf(LedgerError("Invalid token: 'bad'", "main.beancount", 1, "ParserSyntaxError")),
    )

    @Test fun theErrorOfTheCaretLineIsSaid() {
        show(boom)
        compose.onNodeWithText("Line 1: Invalid token: 'bad'").assertIsDisplayed()
    }

    @Test fun savingTextWithMoreErrorsThanTheFileHadAsksFirst() {
        show(boom)
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Save with errors?").assertIsDisplayed()
        assertEquals(0, saved)
        compose.onNodeWithText("Save anyway").performClick()
        assertEquals(1, saved)
    }

    @Test fun aFileThatAlreadyHadTheErrorSavesWithoutAsking() {
        show(boom.copy(atOpen = 1))
        compose.onNodeWithText("Save").performClick()
        assertEquals(1, saved)
    }
}
