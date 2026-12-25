package io.github.pintofi.beanbook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A sheet with something typed in it asks before it is thrown away. */
@RunWith(AndroidJUnit4::class)
class FormSheetTest {

    @get:Rule val compose = createComposeRule()

    private var dismissed = 0

    private fun show() {
        compose.setContent {
            MaterialTheme { RuleDialog(start = null, onDismiss = { dismissed++ }, onSave = {}) }
        }
        compose.onNodeWithText("When the text contains").performTextInput("Corner grocer")
        // The first Back closes the keyboard.
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
    }

    @Test fun backAsksAndKeepEditingKeepsWhatWasTyped() {
        show()
        Espresso.pressBack()
        compose.onNodeWithText("Keep editing").performClick()

        compose.onNodeWithText("Corner grocer").assertExists()
        assertEquals(0, dismissed)
    }

    @Test fun aSwipeDoesNotTakeItAway() {
        show()
        compose.onNodeWithText("When the text contains").performTouchInput { swipeDown(endY = bottom + 1500f) }
        compose.waitForIdle()

        compose.onNodeWithText("Corner grocer").assertExists()
        assertEquals(0, dismissed)
    }

    @Test fun discardThrowsItAway() {
        show()
        Espresso.pressBack()
        compose.onNodeWithText("Discard").performClick()

        assertEquals(1, dismissed)
    }
}
