package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Turning on installing by themselves asks first and says what it means; turning it off does not ask. */
@RunWith(AndroidJUnit4::class)
class AutoInstallSwitchTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val changes = mutableListOf<Boolean>()

    // After Turn on the switch asks Android for the battery exemption, which opens a system screen over the test
    // and takes the activity away. With the exemption already given it does not ask.
    private fun deviceIdle(change: String) {
        val id = InstrumentationRegistry.getInstrumentation()
        val app = id.targetContext.packageName
        val shell = id.uiAutomation.executeShellCommand("dumpsys deviceidle whitelist $change$app")
        java.io.FileInputStream(shell.fileDescriptor).use { val _ = it.readBytes() }
    }

    @Before fun grantTheBatteryExemption() = deviceIdle("+")

    @After fun takeTheBatteryExemptionBack() = deviceIdle("-")

    private fun render(startOn: Boolean) {
        compose.setContent {
            var on by remember { mutableStateOf(startOn) }
            MaterialTheme {
                AutoInstallSwitch(
                    title = "Install plugin updates by themselves",
                    detail = "Only on Wi-Fi.",
                    confirmText = "New plugin code will run without you seeing it first.",
                    checked = on,
                    onChange = { on = it; changes += it },
                )
            }
        }
    }

    @Test
    fun turningOnAsksFirstAndCancelLeavesItOff() {
        render(startOn = false)
        compose.onNodeWithText("Install plugin updates by themselves").performClick()
        compose.onNodeWithText("New plugin code will run without you seeing it first.").assertIsDisplayed()
        assertEquals("nothing changes before the answer", emptyList<Boolean>(), changes)
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(emptyList<Boolean>(), changes)
    }

    @Test
    fun turnOnInTheDialogTurnsItOn() {
        render(startOn = false)
        compose.onNodeWithText("Install plugin updates by themselves").performClick()
        compose.onNodeWithText("Turn on").performClick()
        compose.waitForIdle()
        assertEquals(listOf(true), changes)
    }

    @Test
    fun turningOffDoesNotAsk() {
        render(startOn = true)
        compose.onNodeWithText("Install plugin updates by themselves").performClick()
        compose.waitForIdle()
        assertEquals(listOf(false), changes)
    }

    @Test
    fun theSwitchReportsItsStateToTalkBack() {
        render(startOn = false)
        compose.onNodeWithText("Install plugin updates by themselves").assertIsOff()
        compose.onNodeWithText("Install plugin updates by themselves").performClick()
        compose.onNodeWithText("Turn on").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Install plugin updates by themselves").assertIsOn()
    }
}
