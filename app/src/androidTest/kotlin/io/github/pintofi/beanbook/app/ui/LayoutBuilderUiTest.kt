package io.github.pintofi.beanbook.app.ui

import androidx.test.espresso.Espresso
import io.github.pintofi.beanbook.app.capture.NOTIFICATION_SAMPLES
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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
        compose.onNode(hasText("AMAZON") and hasClickAction()).performClick()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Name of this layout").performTextInput("Card spend")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        val layout = saved!!
        assertEquals("Card spend", layout.name)
        assertEquals(
            "Rs.{amount} spent on card ending {ignore} at {payee} on {date}. Avl bal {ignore}",
            layout.template,
        )
        assertEquals("AMAZON", MessageLayouts.read(layout, sample)?.payee)
    }

    @Test fun turningThePhoneKeepsThePastedMessageAndItsMarks() {
        val restore = StateRestorationTester(compose)
        restore.setContent { NewLayout(emptyList(), "USD", full = false) {} }
        compose.onNodeWithText("New layout").performClick()
        if (NOTIFICATION_SAMPLES) compose.onNodeWithText("Paste a message").performClick()
        compose.onNode(hasSetTextAction()).performTextInput(sample)
        compose.onNodeWithText("Next").performClick()
        compose.onNode(hasText("AMAZON") and hasClickAction()).performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.onNode(hasText("AMAZON") and hasClickAction() and hasStateDescription("Payee")).assertIsDisplayed()
    }

    @Test fun leavingThePageForgetsThePastedMessage() {
        var onPage by mutableStateOf(true)
        compose.setContent { if (onPage) NewLayout(emptyList(), "USD", full = false) {} }
        compose.onNodeWithText("New layout").performClick()
        if (NOTIFICATION_SAMPLES) compose.onNodeWithText("Paste a message").performClick()
        compose.onNode(hasSetTextAction()).performTextInput(sample)
        compose.onNodeWithText("Next").performClick()
        onPage = false
        compose.waitForIdle()
        Thread.sleep(1500)
        onPage = true
        compose.onNodeWithText("New layout").assertIsDisplayed()
        compose.onNodeWithText("Next").assertDoesNotExist()
    }

    @Test fun noAmountMeansNoNextStep() {
        var saved: MessageLayout? = null
        show { saved = it }
        compose.onNode(hasText("99.50") and hasClickAction()).performClick()
        compose.onNodeWithText("Next").assertIsNotEnabled()
        compose.onNodeWithText("Tap the amount.").assertIsDisplayed()
        assertNull(saved)
    }

    @Test fun markingAPieceShowsItInWhatTheLayoutReads() {
        show {}
        compose.onNodeWithText("Not marked").assertIsDisplayed()
        compose.onNode(hasText("AMAZON") and hasClickAction()).performClick()
        compose.onAllNodesWithText("AMAZON").assertCountEquals(2)
        compose.onNode(hasText("AMAZON") and hasClickAction() and hasStateDescription("Payee")).assertIsDisplayed()
    }

    @Test fun aBlankInEditCannotBecomeFixedWords() {
        val layout = MessageLayout("One", "Rs.{amount} paid to {payee}", currency = "USD")
        compose.setContent {
            LayoutBuilderDialog("", emptyList(), "USD", {}, {}, editing = layout)
        }
        compose.onNodeWithText("Fixed words").performClick()
        compose.onAllNodes(hasText("…") and hasClickAction()).onFirst().performClick()
        compose.onAllNodes(hasText("…") and hasClickAction() and hasStateDescription("Amount")).onFirst()
            .assertIsDisplayed()
    }

    @Test fun anAccountThatIsNotAFullNameCannotBeSaved() {
        show {}
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Name of this layout").performTextInput("Card spend")
        compose.onNodeWithText("Bank account").performTextInput("Bank")
        compose.onNodeWithText("Use a full account name, such as Assets:Bank.").assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test fun typingTheAccountKeepsThePageStill() {
        show {}
        compose.onNodeWithText("Next").performClick()
        val before = compose.onNodeWithText("Currency").getUnclippedBoundsInRoot()
        compose.onNodeWithText("Bank account").performTextInput("Ass")
        compose.waitForIdle()
        assertEquals(before, compose.onNodeWithText("Currency").getUnclippedBoundsInRoot())
        // Left open, the keyboard outlives this test and takes the next one's first Back press.
        Espresso.closeSoftKeyboard()
    }

    @Test fun editingChangesALayoutInPlaceAndKeepsItsSwitch() {
        val one = MessageLayout("One", "Rs.{amount} paid to {payee}", currency = "USD", enabled = false)
        val two = MessageLayout("Two", "Rs.{amount} sent", currency = "USD")
        var layouts by mutableStateOf(listOf(one, two))
        compose.setContent { MessageLayoutsSection(layouts, listOf("Assets:Bank")) { layouts = it } }
        compose.onAllNodesWithText("Edit")[0].performClick()
        compose.onNodeWithText("Edit layout").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Renamed")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals(listOf(one.copy(name = "Renamed"), two), layouts)
    }

    @Test fun theListSwitchesAndDeletesLayouts() {
        val one = MessageLayout("One", "Rs.{amount} paid", currency = "USD")
        val two = MessageLayout("Two", "Rs.{amount} sent", currency = "USD")
        var layouts by mutableStateOf(listOf(one, two))
        compose.setContent { MessageLayoutsSection(layouts) { layouts = it } }
        compose.onNodeWithText("Two").assertIsDisplayed()
        compose.onNodeWithText("One").assertIsDisplayed()
        compose.onAllNodesWithText("Delete")[0].performClick()
        // Nothing goes until the question is answered.
        assertEquals(listOf(one, two), layouts)
        compose.onNodeWithText("Delete the layout One?").assertIsDisplayed()
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf(two), layouts)
    }

    @Test
    fun newLayoutOpensTheBuilderOnAPastedMessage() {
        var saved = emptyList<MessageLayout>()
        compose.setContent { MessageLayoutsSection(emptyList(), currency = "EUR") { saved = it } }
        compose.onNodeWithText("New layout").performClick()
        if (NOTIFICATION_SAMPLES) compose.onNodeWithText("Paste a message").performClick()
        compose.onNodeWithText("Next").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("You spent 12.50 EUR at Corner Shop")
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Make a layout").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Card")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals(listOf("Card"), saved.map { it.name })
    }

    @Test
    fun aPayeeOfTwoWordsIsMarkedWithTwoTaps() {
        var saved = emptyList<MessageLayout>()
        compose.setContent { MessageLayoutsSection(emptyList(), currency = "USD") { saved = it } }
        compose.onNodeWithText("New layout").performClick()
        if (NOTIFICATION_SAMPLES) compose.onNodeWithText("Paste a message").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("You spent 12.50 EUR at Corner Shop")
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Corner").performClick()
        compose.onNodeWithText("Shop").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Card")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals("You spent {amount} EUR at {payee}", saved.single().template)
        // The message says EUR, though the ledger is in USD.
        assertEquals("EUR", saved.single().currency)
    }
}
