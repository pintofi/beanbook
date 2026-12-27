package io.github.pintofi.beanbook.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class SetupOverAppTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var active by mutableStateOf("first")
    private var adding by mutableStateOf(false)

    private fun show() {
        compose.setContent {
            SetupOverApp(active, adding, onLeave = { adding = false }, setup = { Text("setup") }) {
                var taps by remember { mutableIntStateOf(0) }
                Text("taps $taps", Modifier.clickable { taps++ })
            }
        }
        compose.onNodeWithText("taps 0").performClick()
        adding = true
        compose.waitForIdle()
    }

    @Test fun backFromSetupUncoversTheAppAsItWas() {
        show()
        compose.onNodeWithText("setup").assertExists()
        compose.onNodeWithText("taps 1").assertDoesNotExist()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        compose.onNodeWithText("setup").assertDoesNotExist()
        compose.onNodeWithText("taps 1").assertExists()
    }

    @Test fun aNewLedgerStartsTheAppAfresh() {
        show()
        active = "second"
        compose.waitForIdle()
        adding = false
        compose.waitForIdle()

        compose.onNodeWithText("taps 0").assertExists()
    }
}
