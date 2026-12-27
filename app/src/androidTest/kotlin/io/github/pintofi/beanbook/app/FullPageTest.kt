package io.github.pintofi.beanbook.app

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A full-screen window of its own: both ways out play the page out, then dismiss it once. */
@RunWith(AndroidJUnit4::class)
class FullPageTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dismissed = 0

    private fun show(motion: Boolean) {
        compose.setContent {
            var open by remember { mutableStateOf(true) }
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                MaterialTheme {
                    if (open) {
                        FullPage({ dismissed++; open = false }) { close -> TextButton(close) { Text("Close") } }
                    }
                }
            }
        }
    }

    private fun gone() {
        compose.waitForIdle()
        assertEquals(1, dismissed)
        compose.onNodeWithText("Close").assertDoesNotExist()
    }

    @Test fun itsOwnCloseButtonDismissesIt() {
        show(motion = true)
        compose.onNodeWithText("Close").performClick()
        gone()
    }

    @Test fun backDismissesIt() {
        show(motion = true)
        compose.onNodeWithText("Close").assertExists()
        Espresso.pressBack()
        gone()
    }

    @Test fun withMotionOffItGoesAtOnce() {
        show(motion = false)
        compose.onNodeWithText("Close").performClick()
        gone()
    }
}
