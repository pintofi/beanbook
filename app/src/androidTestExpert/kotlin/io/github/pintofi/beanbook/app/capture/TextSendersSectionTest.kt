package io.github.pintofi.beanbook.app.capture

import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.createComposeRule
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
        compose.onNodeWithText("Sender or number, such as HDFCBK or 1234").performTextInput("A".repeat(31))
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithText("Type a name of up to 30 characters.").assertExists()
        assertTrue(app.smsSenderStore.load().senders.isEmpty())

        compose.onNodeWithText("Sender or number, such as HDFCBK or 1234").performTextReplacement("HDFCBK")
        compose.onNodeWithText("Add").performClick()
        assertEquals(listOf("HDFCBK"), app.smsSenderStore.load().senders)
        compose.onNodeWithText("HDFCBK").assertExists()

        assertFalse(app.smsSenderStore.load().enabled)
        compose.onNodeWithText("Read bank texts").performClick()
        compose.waitForIdle()
        assertTrue(app.smsSenderStore.load().enabled)
        assertTrue(receiverOn())

        compose.onNodeWithText("Read bank texts").performClick()
        compose.waitForIdle()
        assertFalse(app.smsSenderStore.load().enabled)
        assertFalse(receiverOn())

        compose.onNodeWithContentDescription("Remove HDFCBK").performClick()
        assertTrue(app.smsSenderStore.load().senders.isEmpty())
    }
}
