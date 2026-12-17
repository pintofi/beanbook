package io.github.pintofi.beanbook.app.capture

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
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
        compose.onNodeWithText("Search apps").performTextInput(settings.label)
        compose.onAllNodes(isToggleable() and hasAnyAncestor(isDialog()))[0].performClick()
        compose.waitForIdle()
        assertEquals(listOf("com.android.settings"), app.notificationAppStore.load().packages)
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithContentDescription("Remove ${settings.label}").performClick()
        assertTrue(app.notificationAppStore.load().packages.isEmpty())
    }
}
