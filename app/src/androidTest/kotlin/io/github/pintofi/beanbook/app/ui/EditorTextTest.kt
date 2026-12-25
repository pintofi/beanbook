package io.github.pintofi.beanbook.app.ui

import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The file editor writes the person's ledger: what is typed is what is kept and saved, and nothing else changes. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class EditorTextTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(opened("a.beancount", "", 1))
    private var savedText: String? = null
    private val told = mutableListOf<String>()

    private fun opened(name: String, text: String, opening: Int) = EditorState.Editing(
        EditableFile(name, "/x/$name", 0), text, "sha", restoredDraft = false, draftIsStale = false, opening = opening,
    )

    /** [echo] false: the caller's copy of the text never catches up with the typing. */
    private fun show(
        text: String,
        echo: Boolean = true,
        around: @Composable (@Composable () -> Unit) -> Unit = { it() },
    ) {
        state = opened("a.beancount", text, 1)
        compose.setContent {
            around {
                MaterialTheme {
                    RawEditorScreen(
                        state = state,
                        errors = emptyList(),
                        message = null,
                        onOpen = {},
                        onClose = {},
                        onTextChanged = { told += it; if (echo) state = state.copy(text = it) },
                        onSave = { savedText = told.lastOrNull() },
                        onDiscardDraft = {},
                    )
                }
            }
        }
    }

    private fun field(name: String = "a.beancount") = compose.onNodeWithContentDescription("Source of $name")

    @Test fun everyCharacterOutsideTheTypingIsKept() {
        val before = "2026-01-01 open Assets:Cash\r\n\t; tab, trailing spaces  \r\n\n  é 漢字 👩‍👩‍👧 \"a\\\"b\"\nno newline at the end"
        show(before)
        field().performTextInputSelection(TextRange(before.length))
        field().performTextInput("!")
        compose.onNodeWithText("Save").performClick()
        assertEquals("$before!", savedText)
        field().assertTextEquals("$before!")
    }

    @Test fun typingIsNotUndoneByACallerThatLags() {
        show("", echo = false)
        field().performTextInput("a")
        field().performTextInput("b")
        field().assertTextEquals("ab")
        assertEquals(listOf("a", "ab"), told)
    }

    @Test fun openingAnotherFileNeverSendsItTheTextOfTheFirst() {
        show("first")
        field().performTextInput("typed ")
        assertEquals(listOf("typed first"), told)
        told.clear()
        state = opened("b.beancount", "second", 2)
        field("b.beancount").assertTextEquals("second")
        assertTrue("the second file was given $told", told.all { it == "second" })
    }

    @Test fun theSameFileOpenedAfreshShowsItsOwnText() {
        show("on disk")
        field().performTextInput("typed ")
        state = opened("a.beancount", "on disk", 2) // as Discard restored changes does
        field().assertTextEquals("on disk")
    }

    @Test fun undoFromTheKeyboardIsKeptToo() {
        show("on disk")
        field().performTextInput("typed ")
        field().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
        field().assertTextEquals("on disk")
        compose.onNodeWithText("Save").performClick()
        assertEquals("on disk", savedText)
    }

    @Test fun aWordBeingComposedByTheKeyboardIsReplacedNotRepeated() {
        // The device's own keyboard is kept out: it may end the word being composed at any moment.
        val asked = MutableStateFlow<PlatformTextInputMethodRequest?>(null)
        val instead = PlatformTextInputInterceptor { request, _ ->
            asked.value = request
            awaitCancellation()
        }
        show("2026-01-01 open ") { InterceptPlatformTextInput(instead, it) }
        field().performClick()
        field().performTextInputSelection(TextRange(16))
        compose.waitUntil(5_000) { asked.value != null }
        val connection = compose.runOnUiThread { asked.value!!.createInputConnection(EditorInfo()) }
        for (typed in listOf("A", "As", "Ass", "Assets:")) {
            compose.runOnUiThread { connection.setComposingText(typed, 1) }
            compose.waitForIdle()
        }
        compose.runOnUiThread { connection.finishComposingText() }
        field().assertTextEquals("2026-01-01 open Assets:")
        assertEquals("2026-01-01 open Assets:", told.last())
    }
}
