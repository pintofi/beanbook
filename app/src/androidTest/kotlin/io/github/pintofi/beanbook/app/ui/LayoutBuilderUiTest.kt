package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Making a layout from a message: the first guess, marking the payee, and keeping only a layout that reads it. */
@RunWith(AndroidJUnit4::class)
class LayoutBuilderUiTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val sample = "Rs.99.50 spent on card ending 4321 at AMAZON on 15-Dec-26. Avl bal Rs.1000.00"

    private fun show(onSave: (MessageLayout) -> Unit) = compose.setContent {
        LayoutBuilderDialog(sample, accounts = listOf("Assets:Bank"), currency = "USD", onDismiss = {}, onSave = onSave)
    }

    @Test fun savingWaitsForANameAndKeepsALayoutThatReadsTheMessage() {
        var saved: MessageLayout? = null
        show { saved = it }
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("AMAZON").performScrollTo().performClick()
        compose.onNodeWithText("Name of this layout").performScrollTo().performTextInput("Card spend")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        val layout = saved!!
        assertEquals("Card spend", layout.name)
        assertEquals(
            "Rs.{amount} spent on card ending {ignore} at {payee} on {date}. Avl bal Rs.{ignore}",
            layout.template,
        )
        assertEquals("AMAZON", MessageLayouts.read(layout, sample)?.payee)
    }

    @Test fun noAmountMeansNoLayout() {
        var saved: MessageLayout? = null
        show { saved = it }
        compose.onNodeWithText("Name of this layout").performScrollTo().performTextInput("Card spend")
        compose.onNodeWithText("99.50 · Amount").performScrollTo().performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("This does not read the message yet.", substring = true).performScrollTo()
            .assertIsDisplayed()
        assertNull(saved)
    }

    @Test fun theListSwitchesAndDeletesLayouts() {
        val one = MessageLayout("One", "Rs.{amount} paid", currency = "USD")
        val two = MessageLayout("Two", "Rs.{amount} sent", currency = "USD")
        var layouts by mutableStateOf(listOf(one, two))
        compose.setContent { MessageLayoutsSection(layouts) { layouts = it } }
        compose.onNodeWithText("Two").assertIsDisplayed()
        compose.onNodeWithText("One").assertIsDisplayed()
        compose.onAllNodesWithText("Delete")[0].performClick()
        assertEquals(listOf(two), layouts)
    }
}
