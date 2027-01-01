package io.github.pintofi.beanbook.app.capture

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertAny
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.core.domain.NotificationApps
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationAppsSectionTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as BeancountApplication
    private var before = NotificationApps()

    @Before fun remember() {
        before = app.notificationAppStore.load()
        app.notificationAppStore.save(NotificationApps())
    }

    @After fun restore() {
        app.notificationAppStore.save(before)
        NotificationReader.setEnabled(context, before.enabled)
    }

    @Test fun anAppIsChosenFromTheInstalledOnesAndRemoved() {
        val settings = launchableApps(context).first { it.packageName == "com.android.settings" }
        compose.setContent { androidx.compose.foundation.layout.Column { NotificationAppsSection() } }
        compose.onNodeWithText("Choose apps").performClick()
        // The installed apps are listed off the main thread; a slow emulator has no search box yet.
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Search apps")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Search apps").performTextInput(settings.label)
        compose.onAllNodes(isToggleable() and hasAnyAncestor(isDialog()))[0].performClick()
        compose.waitForIdle()
        // Nothing is saved until Done.
        assertTrue(app.notificationAppStore.load().packages.isEmpty())
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(listOf("com.android.settings"), app.notificationAppStore.load().packages)
        compose.onNodeWithText("Choose apps").performClick()
        compose.onAllNodes(isToggleable() and hasAnyAncestor(isDialog()))[0].performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertTrue(app.notificationAppStore.load().packages.isEmpty())
    }

    private fun open() {
        compose.setContent {
            androidx.compose.foundation.layout.Column(
                Modifier.verticalScroll(rememberScrollState()),
            ) { NotificationAppsSection() }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Choose apps") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Choose apps").performScrollTo().performClick()
        compose.waitUntil(5_000) { rows.fetchSemanticsNodes().isNotEmpty() }
    }

    private val rows get() = compose.onAllNodes(isToggleable() and hasAnyAncestor(isDialog()))

    @Test fun theListIsAsWideAsTheSearchFieldSoItScrollsFromAnywhere() {
        open()
        compose.waitForIdle()
        val field = compose.onNodeWithText("Search apps").getBoundsInRoot()
        val list = compose.onNode(hasScrollAction() and hasAnyAncestor(isDialog())).getBoundsInRoot()
        assertTrue("list ${list.width} vs field ${field.width}", list.width >= field.width - 1.dp)
    }

    @Test fun everyRowIsACheckboxAtLeast48dpTall() {
        open()
        compose.waitForIdle()
        val count = rows.fetchSemanticsNodes().size
        assertTrue(count > 0)
        repeat(minOf(count, 5)) { rows[it].assertHeightIsAtLeast(48.dp) }
    }

    @Test fun chosenAppsComeFirstAndAreCounted() {
        app.notificationAppStore.save(NotificationApps(packages = listOf("com.android.settings")))
        open()
        compose.waitForIdle()
        rows[0].assertIsOn()
        compose.onNodeWithText("1 of 20 chosen").assertExists()
    }

    @Test fun aFullListDisablesTheOtherRows() {
        val apps = List(21) { LaunchableApp("com.fake.bank$it", "Bank ${it + 10}") }
        var chosen by mutableStateOf(apps.take(19).map { it.packageName })
        compose.setContent { AppPicker(apps, chosen, onSave = { chosen = it }, onDismiss = {}) }
        val list = compose.onNode(hasScrollAction() and hasAnyAncestor(isDialog()))
        list.performScrollToNode(hasText("Bank 29"))
        compose.onNodeWithText("Bank 29").performClick()
        compose.onNodeWithText("20 of 20 chosen").assertExists()
        list.performScrollToNode(hasText("Bank 30"))
        compose.onNodeWithText("Bank 30").assertIsNotEnabled()
        compose.onAllNodesWithText("You can choose up to 20 apps.").assertAny(hasAnyAncestor(isDialog()))
    }

    @Test fun backWithChangedTicksAsksAndDiscardingKeepsTheOldList() {
        open()
        rows[0].performClick()
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithText("Discard what you changed?").assertExists()
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Discard").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Search apps").assertDoesNotExist()
        assertTrue(app.notificationAppStore.load().packages.isEmpty())
    }

    @Test fun anUninstalledAppDoesNotHoldAPlace() {
        app.notificationAppStore.save(NotificationApps(packages = List(20) { "com.fake.bank$it" }))
        open()
        compose.onNodeWithText("0 of 20 chosen").assertExists()
    }

    @Test fun blockedAccessExplainsItAndOffersAppInfo() {
        app.notificationAppStore.save(NotificationApps(enabled = true))
        compose.setContent { androidx.compose.foundation.layout.Column { NotificationAppsSection() } }
        compose.onNodeWithText("App info").assertExists()
        compose.onNodeWithText("Notification access").assertExists()
    }

    @Test fun turningItOnExplainsFirstAndNotNowKeepsItOff() {
        compose.setContent { androidx.compose.foundation.layout.Column { NotificationAppsSection() } }
        compose.onNode(isToggleable()).performClick()
        compose.onNodeWithText("Read bank app notifications?").assertExists()
        compose.onNodeWithText("Not now").performClick()
        compose.onNodeWithText("Read bank app notifications?").assertDoesNotExist()
        assertTrue(!app.notificationAppStore.load().enabled)
    }
}
