package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.core.data.MessageLayoutStore
import io.github.pintofi.beanbook.core.domain.MessageLayout
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tapping the "bank messages are ready" notice with several waiting opens the full list on Home. */
@RunWith(AndroidJUnit4::class)
class CapturedEntriesHostTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BeancountApplication
    private val id = "host-test-${System.nanoTime()}"

    @After fun cleanUp() {
        app.workspace.projectDir(id).deleteRecursively()
        runBlocking { app.captureInboxState.refresh() }
    }

    private fun wait(vararg messages: String) = runBlocking {
        app.workspace.createProject(id, title = "Host test")
        val layout = MessageLayout("Shop", "Paid {amount} to {payee}", currency = "EUR")
        MessageLayoutStore(app.workspace).save(id, listOf(layout))
        messages.forEach { app.captureInboxState.accept(it) }
        app.captureInboxState.refresh()
    }

    @Test fun severalWaitingOpenTheListWhenTheNoticeAsksForIt() {
        wait("Paid 12.50 to Corner Cafe", "Paid 7.25 to Book Shop")
        compose.setContent { CapturedEntriesHost() }
        compose.onNodeWithText("Show all").assertIsDisplayed()
        compose.onNodeWithText("Close").assertDoesNotExist()
        app.captureInboxState.listRequested.value = true
        compose.waitUntil(5_000) { compose.onAllNodesWithTextCount("Close") > 0 }
        compose.onNodeWithText("Close").assertIsDisplayed()
        assertFalse("the request is used up", app.captureInboxState.listRequested.value)
    }

    @Test fun oneWaitingIgnoresTheRequestAndClearsIt() {
        wait("Paid 12.50 to Corner Cafe")
        compose.setContent { CapturedEntriesHost() }
        app.captureInboxState.listRequested.value = true
        compose.waitUntil(5_000) { !app.captureInboxState.listRequested.value }
        compose.onNodeWithText("Close").assertDoesNotExist()
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodesWithText(text).fetchSemanticsNodes().size
}
