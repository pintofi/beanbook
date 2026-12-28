package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.UndoBar
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Undo bar sits above a screen's own controls instead of on them. */
@RunWith(AndroidJUnit4::class)
class UndoBarPlacementTest {

    @get:Rule val compose = createComposeRule()

    private val undo =
        (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication).undo

    @After fun clear() = undo.clearMessage()

    @Test fun theBarRisesAboveAControlAtTheFoot() {
        compose.setContent {
            MaterialTheme {
                val clearance = remember { UndoClearance() }
                Scaffold(snackbarHost = { UndoBar(clearance) }) { padding ->
                    CompositionLocalProvider(LocalUndoClearance provides clearance) {
                        Box(Modifier.fillMaxSize().padding(padding)) {
                            Button(
                                onClick = {},
                                modifier = Modifier.align(Alignment.BottomCenter).keepClearOfUndoBar(),
                            ) { Text("Clone") }
                        }
                    }
                }
            }
        }
        compose.runOnUiThread { undo.tell("Undone.") }
        compose.waitForIdle()

        val bar = compose.onNodeWithText("Undone.").getBoundsInRoot()
        val button = compose.onNodeWithText("Clone").getBoundsInRoot()
        assertTrue("the bar ends at ${bar.bottom}, the button starts at ${button.top}", bar.bottom <= button.top)
    }
}
