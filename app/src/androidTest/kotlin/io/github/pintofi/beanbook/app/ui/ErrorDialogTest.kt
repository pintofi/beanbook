package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A failure is a dialog the person answers, and a message that is not a failure is not. */
@RunWith(AndroidJUnit4::class)
class ErrorDialogTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(message: String?, closed: MutableList<Boolean>) {
        compose.setContent { MaterialTheme { ErrorDialog(message) { closed += true } } }
        compose.waitForIdle()
    }

    @Test
    fun a_failure_is_shown_in_a_dialog_that_closes() {
        val closed = mutableListOf<Boolean>()
        show("Item 2.8.0 did not load (No module named 'scipy'), so 2.7.0 is back in use.", closed)

        compose.onNodeWithText("did not load", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        assertEquals(listOf(true), closed)
    }

    @Test
    fun a_message_that_is_not_a_failure_shows_no_dialog() {
        show("Installed Item.", mutableListOf())

        compose.onNodeWithText("Installed Item.").assertDoesNotExist()
    }
}
