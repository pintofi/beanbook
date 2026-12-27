package io.github.pintofi.beanbook.app

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PageSidewaysTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var pages by mutableStateOf(emptyList<String>())

    @Test fun aSidewaysPageFollowsTheFingerAlongAndNotDown() {
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                MaterialTheme {
                    PageStack(pages, onBack = {}, preview = { true }, base = {}, sideways = true) {
                        Box(Modifier.fillMaxSize().testTag("page"))
                    }
                }
            }
        }
        compose.runOnUiThread { pages = listOf("step") }
        compose.waitForIdle()
        val rest = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot

        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.apply {
                dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
                dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.6f, BackEventCompat.EDGE_LEFT))
            }
        }
        compose.waitForIdle()
        val drawn = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot

        assertTrue("the page did not move along", drawn.left > rest.left)
        assertEquals(rest.top, drawn.top, 1f)
    }
}
