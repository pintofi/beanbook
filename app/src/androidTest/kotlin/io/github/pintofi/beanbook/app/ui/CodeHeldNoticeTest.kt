package io.github.pintofi.beanbook.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CodeHeldNoticeTest {

    @get:Rule val compose = createComposeRule()

    private val names = listOf("one", "two", "three", "four", "five")

    @Test fun namesWhatIsOffAndSaysWhenItIsOn() {
        var allowed = 0
        compose.setContent { BeancountTheme { CodeHeldNotice(names, "p", { allowed++; null }, onNotNow = {}) } }
        compose.onNodeWithText("one, two, three and 2 more", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Allow code").performClick()
        compose.onNodeWithText("Code is on for this ledger.").assertIsDisplayed()
        assertEquals(1, allowed)
    }

    @Test fun codeHeldAgainIsAskedAboutAgain() {
        var held by mutableStateOf(names)
        compose.setContent {
            BeancountTheme {
                val (later, notNow) = rememberNotNow("p", held)
                if (!later) CodeHeldNotice(held, "p", { null }, onNotNow = notNow)
            }
        }
        compose.onNodeWithText("Allow code").performClick()
        held = emptyList()
        compose.waitForIdle()
        held = names
        compose.onNodeWithText("Allow code").assertIsDisplayed()
        compose.onNodeWithText("Code is on for this ledger.").assertDoesNotExist()

        compose.onNodeWithText("Not now").performClick()
        compose.onNodeWithText("Allow code").assertDoesNotExist()
        held = emptyList()
        compose.waitForIdle()
        held = names
        compose.onNodeWithText("Allow code").assertIsDisplayed()
    }

    @Test fun aFailureOpensTheErrorDialog() {
        compose.setContent { BeancountTheme { CodeHeldNotice(names, "p", { "Disk full" }) } }
        compose.onNodeWithText("Allow code").performClick()
        compose.onNodeWithText("Could not allow the code: Disk full").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Code in this ledger is off").assertIsDisplayed()
    }
}
