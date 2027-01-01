package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.capture.NOTIFICATION_SAMPLES
import androidx.activity.ComponentActivity
import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import io.github.pintofi.beanbook.core.domain.DateStyle
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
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

    /**
     * Presses Back and waits for [text]. The page is a window of its own: until it has the focus, Back goes to the
     * screen under it, and a keyboard left up by an earlier test would take the press.
     */
    private fun backTo(text: String) {
        Espresso.closeSoftKeyboard()
        compose.waitUntil(5_000) { !compose.activity.hasWindowFocus() }
        compose.waitForIdle()
        Espresso.pressBack()
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun show(onSave: (MessageLayout) -> Unit) = compose.setContent {
        LayoutBuilderDialog(sample, accounts = listOf("Assets:Bank"), currency = "USD", onDismiss = {}, onSave = onSave)
    }

    @Test fun savingWaitsForANameAndKeepsALayoutThatReadsTheMessage() {
        var saved: MessageLayout? = null
        show { saved = it }
        compose.onNode(hasText("AMAZON") and hasClickAction()).performClick()
        compose.onNodeWithText("Next").performClick()
        // Nothing is said until Save is pressed; then it says what is missing, and saves nothing.
        compose.onNodeWithText("Give the layout a name.").assertDoesNotExist()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Give the layout a name.").assertIsDisplayed()
        assertNull(saved)
        compose.onNodeWithText("Name of this layout").performTextInput("Card spend")
        compose.onNodeWithText("Give the layout a name.").assertDoesNotExist()
        // The keyboard moving would move the button under the tap.
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        compose.waitUntil(5_000) { saved != null }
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
        Espresso.closeSoftKeyboard()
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
        Espresso.closeSoftKeyboard()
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
        compose.onNodeWithText("Not marked").performScrollTo().assertIsDisplayed()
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
        var saved: MessageLayout? = null
        show { saved = it }
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Name of this layout").performTextInput("Card spend")
        compose.onNodeWithText("Bank account").performTextInput("Bank")
        compose.onNodeWithText("Use a full account name, such as Assets:Bank.").assertDoesNotExist()
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Use a full account name, such as Assets:Bank.").performScrollTo().assertIsDisplayed()
        assertNull(saved)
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
        compose.setContent { Column { MessageLayoutsSection(layouts, listOf("Assets:Bank")) { layouts = it } } }
        compose.onNodeWithContentDescription("More for One").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Edit layout").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Renamed")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(listOf(one.copy(name = "Renamed"), two), layouts)
    }

    @Test fun theListSwitchesAndDeletesLayouts() {
        val one = MessageLayout("One", "Rs.{amount} paid", currency = "USD")
        val two = MessageLayout("Two", "Rs.{amount} sent", currency = "USD")
        var layouts by mutableStateOf(listOf(one, two))
        compose.setContent { Column { MessageLayoutsSection(layouts) { layouts = it } } }
        compose.onNodeWithText("Two").assertIsDisplayed()
        compose.onNodeWithText("One").assertIsDisplayed()
        compose.onNodeWithContentDescription("More for One").performClick()
        compose.onNodeWithText("Delete").performClick()
        // Nothing goes until the question is answered.
        assertEquals(listOf(one, two), layouts)
        compose.onNodeWithText("Delete the layout One?").assertIsDisplayed()
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf(two), layouts)
    }

    @Test fun backAndCancelAskBeforeANewLayoutIsLost() {
        var dismissed = false
        compose.setContent {
            LayoutBuilderDialog(sample, emptyList(), "USD", { dismissed = true }, {})
        }
        compose.onNodeWithText("Next").performClick()
        // Back from the second step goes to the first, not out.
        backTo("Pick a mark")
        backTo("Discard what you changed?")
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Discard").performClick()
        compose.waitUntil(5_000) { dismissed }
    }

    @Test fun anUntouchedEditClosesWithoutAsking() {
        val layout = MessageLayout("One", "Rs.{amount} paid", currency = "USD")
        var dismissed = false
        compose.setContent { LayoutBuilderDialog("", emptyList(), "USD", { dismissed = true }, {}, editing = layout) }
        Espresso.pressBack()
        compose.waitUntil(5_000) { dismissed }
    }

    @Test fun aChangedEditAsksOnBack() {
        val layout = MessageLayout("One", "Rs.{amount} paid", currency = "USD")
        compose.setContent { LayoutBuilderDialog("", emptyList(), "USD", {}, {}, editing = layout) }
        compose.onNodeWithText("Next").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Renamed")
        Espresso.closeSoftKeyboard()
        backTo("Pick a mark")
        backTo("Discard what you changed?")
    }

    @Test
    fun newLayoutOpensTheBuilderOnAPastedMessage() {
        var saved = emptyList<MessageLayout>()
        compose.setContent { Column { MessageLayoutsSection(emptyList(), currency = "EUR") { saved = it } } }
        compose.onNodeWithText("New layout").performClick()
        if (NOTIFICATION_SAMPLES) compose.onNodeWithText("Paste a message").performClick()
        compose.onNodeWithText("Next").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("You spent 12.50 EUR at Corner Shop")
        Espresso.closeSoftKeyboard()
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
        compose.setContent { Column { MessageLayoutsSection(emptyList(), currency = "USD") { saved = it } } }
        compose.onNodeWithText("New layout").performClick()
        if (NOTIFICATION_SAMPLES) compose.onNodeWithText("Paste a message").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("You spent 12.50 EUR at Corner Shop")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Corner").performClick()
        compose.onNodeWithText("Shop").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Card")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        compose.waitUntil(5_000) { saved.isNotEmpty() }
        assertEquals("You spent {amount} EUR at {payee}", saved.single().template)
        // The message says EUR, though the ledger is in USD.
        assertEquals("EUR", saved.single().currency)
    }

    private fun build(message: String, currency: String = "INR", onSave: (MessageLayout) -> Unit = {}) =
        compose.setContent { LayoutBuilderDialog(message, emptyList(), currency, {}, onSave) }

    private fun piece(text: String) = compose.onNode(hasText(text) and hasClickAction())

    /** The mark button; its result row carries the same word but cannot be pressed. */
    private fun mark(name: String) = compose.onNode(hasText(name) and hasClickAction()).performClick()

    private fun noProblem() = compose.onAllNodesWithContentDescription("Needs a change").assertCountEquals(0)

    @Test fun aDateWithTheMonthFirstIsReadAndNeitherStepOpensWithAnError() {
        build("INR 450.00 paid on Jan 01, 2027 at Corner Shop")
        noProblem()
        val long = LocalDate.of(2027, 1, 1).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
        compose.onNodeWithText("Read as $long", substring = true).assertExists()
        compose.onNodeWithText("Next").performClick()
        noProblem()
        compose.onNodeWithText("Reads 450.00 INR", substring = true).assertExists()
        compose.onNodeWithText("Beanbook cannot make a layout", substring = true).assertDoesNotExist()
    }

    @Test fun aHalfMarkedDateIsAHintUntilThePersonMovesOn() {
        build("INR 450.00 paid on Jan 01, 2027 ref")
        mark("Date")
        // Unmark the guess, then mark only the month.
        listOf("Jan", "01", ",", "2027").forEach { piece(it).performClick() }
        mark("Date")
        piece("Jan").performClick()
        compose.onNodeWithText("Tap the rest of the date", substring = true).assertExists()
        noProblem()
        mark("Payee")
        compose.onNodeWithText("is not a full date", substring = true).assertExists()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Make a layout").assertIsDisplayed()
        mark("Date")
        listOf("01", "2027").forEach { piece(it).performClick() }
        noProblem()
    }

    @Test fun dayOrMonthFirstIsAskedAndTheAnswerOutlivesARestore() {
        var saved: MessageLayout? = null
        val restore = StateRestorationTester(compose)
        restore.setContent { LayoutBuilderDialog("INR 450.00 on 01/02/2027 ref", emptyList(), "INR", {}, { saved = it }) }
        compose.onNodeWithText("Is the day or the month first", substring = true).assertExists()
        noProblem()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Needs a change", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Month first").assertIsDisplayed().performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Name of this layout").performTextInput("Card")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(5_000) { saved != null }
        assertEquals(DateStyle.MONTH_FIRST, saved!!.dates)
    }

    @Test fun changingTheCurrencyCanMakeTheAmountUnclearAndSaveSaysSo() {
        var saved: MessageLayout? = null
        build("Paid 1.234 EUR at Shop", "EUR") { saved = it }
        // Without one or two decimals the first guess leaves the amount for the person.
        piece("1.234").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Name of this layout").performTextInput("Card")
        compose.onNodeWithText("Currency").performTextReplacement("KWD")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("can be two amounts in KWD", substring = true).assertExists()
        assertNull(saved)
    }

    @Test fun anotherMarkDoesNotTurnAnUntouchedQuestionIntoAProblem() {
        build("INR 450.00 on 01/02/2027 at Shop")
        piece("Shop").performClick()
        mark("Amount")
        noProblem()
        compose.onNodeWithText("Next").performClick()
        compose.onAllNodesWithContentDescription("Needs a change").assertCountEquals(1)
    }

    @Test fun aRefusedSaveIsForgottenAfterGoingBack() {
        show {}
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("Next").performClick()
        noProblem()
    }

    @Test fun aRefusedNextPutRightIsAFreshPageAgain() {
        build("INR 450.00 on 01/02/2027 at Shop")
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Day first").performScrollTo().performClick()
        noProblem()
        piece("450.00").performScrollTo().performClick()
        noProblem()
    }
}
