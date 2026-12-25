package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The suggestion list of a field near the bottom of a form, with the keyboard open: it opens where it can be
 * seen and never covers the keyboard. A user reported the list hiding the keys on the Description field.
 */
@RunWith(AndroidJUnit4::class)
class SuggestionsAboveKeyboardTest {

    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun theListStaysClearOfTheKeyboard() {
        val inst = InstrumentationRegistry.getInstrumentation()
        // Without this a headless emulator keeps the soft keyboard hidden while it has a hardware keyboard.
        inst.uiAutomation.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1").close()
        val names = listOf("Amazon pay balance", "Au instapay balance", "Au ixigo balance", "Canara opening balance")
        lateinit var rootView: android.view.View
        inst.runOnMainSync { androidx.core.view.WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false) }
        compose.setContent {
            MaterialTheme {
                rootView = LocalView.current
                var value by remember { mutableStateOf("") }
                Column(Modifier.fillMaxSize().imePadding().padding(16.dp)) {
                    Box(Modifier.weight(1f))
                    SuggestingField(
                        value = value, onValueChange = { value = it }, label = "Description",
                        suggestions = names, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("Description").performClick()
        compose.onNodeWithContentDescription("Description").performTextInput("a")
        compose.waitForIdle()
        Thread.sleep(1500)
        val imeTop = rootView.rootView.height -
            (ViewCompat.getRootWindowInsets(rootView)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0)
        assumeTrue("the emulator did not show a soft keyboard", imeTop < rootView.rootView.height)

        val node = compose.onNodeWithContentDescription("Use Amazon pay balance").fetchSemanticsNode()
        val coordinates = node.layoutInfo.coordinates
        val bottom = coordinates.positionOnScreen().y + coordinates.size.height

        assertTrue("the list ends at $bottom but the keyboard starts at $imeTop", bottom <= imeTop + 1)
    }
}
