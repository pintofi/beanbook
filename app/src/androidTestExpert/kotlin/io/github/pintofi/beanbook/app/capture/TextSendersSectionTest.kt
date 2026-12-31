package io.github.pintofi.beanbook.app.capture

import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.core.domain.SmsSenders
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextSendersSectionTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as BeancountApplication
    private var before = SmsSenders()

    @Before fun remember() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, android.Manifest.permission.RECEIVE_SMS)
        before = app.smsSenderStore.load()
        app.smsSenderStore.save(SmsSenders())
    }

    @After fun restore() {
        app.smsSenderStore.save(before)
        SmsReceiver.setEnabled(context, before.enabled)
    }

    private fun receiverOn() = context.packageManager.getComponentEnabledSetting(
        ComponentName(context, SmsReceiver::class.java),
    ) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    @Test fun sendersAreAddedValidatedAndRemovedAndTheSwitchTurnsTheReceiverOnAndOff() {
        compose.setContent { androidx.compose.foundation.layout.Column { TextSendersSection() } }
        compose.onNodeWithText("Add a sender").performClick()
        compose.onNodeWithText("Sender or number").performTextInput("A".repeat(31))
        compose.onNodeWithText("Type a name of up to 30 characters.").assertExists()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        assertTrue(app.smsSenderStore.load().senders.isEmpty())

        compose.onNodeWithText("Sender or number").performTextReplacement("HDFCBK")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertEquals(listOf("HDFCBK"), app.smsSenderStore.load().senders)
        compose.onNodeWithText("HDFCBK").assertExists()

        assertFalse(app.smsSenderStore.load().enabled)
        compose.onNodeWithText("Read bank texts").performClick()
        compose.waitForIdle()
        assertTrue(app.smsSenderStore.load().enabled)
        assertTrue(receiverOn())

        // The sender's own switch, on the row under the sender's name.
        compose.onNodeWithText("HDFCBK").performClick()
        assertEquals(setOf("HDFCBK"), app.smsSenderStore.load().off)
        compose.onNodeWithText("HDFCBK").performClick()
        assertTrue(app.smsSenderStore.load().off.isEmpty())

        compose.onNodeWithText("Read bank texts").performClick()
        compose.waitForIdle()
        assertFalse(app.smsSenderStore.load().enabled)
        assertFalse(receiverOn())

        compose.onNodeWithContentDescription("More for HDFCBK").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Edit sender").assertExists()
        compose.onNode(hasText("HDFCBK") and hasSetTextAction()).performTextReplacement("ICICIB")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertEquals(listOf("ICICIB"), app.smsSenderStore.load().senders)

        compose.onNodeWithContentDescription("More for ICICIB").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete ICICIB?").assertExists()
        assertEquals(listOf("ICICIB"), app.smsSenderStore.load().senders)
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        assertTrue(app.smsSenderStore.load().senders.isEmpty())
    }

    @Test fun renamingASwitchedOffSenderToAListedOneLeavesThatOneOn() {
        app.smsSenderStore.save(SmsSenders(senders = listOf("AAA", "BBB"), off = setOf("AAA")))
        compose.setContent { androidx.compose.foundation.layout.Column { TextSendersSection() } }
        compose.onNodeWithContentDescription("More for AAA").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNode(hasText("AAA") and hasSetTextAction()).performTextReplacement("bbb")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertEquals(listOf("BBB"), app.smsSenderStore.load().senders)
        assertTrue(app.smsSenderStore.load().off.isEmpty())
    }
}
