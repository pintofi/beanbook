package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.plugins.UpdateInterval
import io.github.pintofi.beanbook.app.plugins.UpdateWorker
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The automatic-checks block: the notifications-off line shows only when a check is on and notices cannot show. */
@RunWith(AndroidJUnit4::class)
class AutomaticChecksTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings get() = (context.applicationContext as BeancountApplication).updateSettings

    @After fun restore() {
        settings.saveInterval(UpdateInterval.OFF)
        UpdateWorker.apply(context, settings)
    }

    private fun render(interval: UpdateInterval, notificationsOn: Boolean) {
        settings.saveInterval(interval)
        compose.setContent { MaterialTheme { AutomaticChecks(pluginSwitch = false, notificationsOn = notificationsOn) } }
    }

    private fun text(id: Int) = context.getString(id)

    @Test
    fun withAChecksOnAndNoticesOffTheScreenSaysSoAndOffersTheSettings() {
        render(UpdateInterval.WEEKLY, notificationsOn = false)

        compose.onNodeWithText(text(R.string.updates_notifications_off)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.updates_notifications_settings)).assertIsDisplayed()
    }

    @Test
    fun withNoticesOnItSaysNothingAboutThem() {
        render(UpdateInterval.WEEKLY, notificationsOn = true)

        compose.onNodeWithText(text(R.string.update_check_interval)).assertIsDisplayed()
        compose.onAllNodesWithText(text(R.string.updates_notifications_off)).assertCountEquals(0)
    }

    @Test
    fun withTheChecksOffThereIsNothingToWarnAbout() {
        render(UpdateInterval.OFF, notificationsOn = false)

        compose.onAllNodesWithText(text(R.string.updates_notifications_off)).assertCountEquals(0)
    }

    /** Whether the word is cut short: laid out with an ellipsis in place of its end. */
    private fun cut(label: String): Boolean {
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        val node = compose.onNodeWithText(label).fetchSemanticsNode()
        val _ = node.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)
            ?.action?.invoke(layouts)
        return layouts.any { (0 until it.lineCount).any { line -> it.isLineEllipsized(line) } }
    }

    private fun nothingIsCutWhen(chosen: UpdateInterval) {
        render(chosen, notificationsOn = true)
        val cutOnes = listOf("Off", "Daily", "Weekly", "Monthly").filter { cut(it) }
        org.junit.Assert.assertEquals("cut short when $chosen is chosen", emptyList<String>(), cutOnes)
    }

    @Test fun noWordIsCutWhenOffIsChosen() = nothingIsCutWhen(UpdateInterval.OFF)

    @Test fun noWordIsCutWhenDailyIsChosen() = nothingIsCutWhen(UpdateInterval.DAILY)

    @Test fun noWordIsCutWhenWeeklyIsChosen() = nothingIsCutWhen(UpdateInterval.WEEKLY)

    @Test fun noWordIsCutWhenMonthlyIsChosen() = nothingIsCutWhen(UpdateInterval.MONTHLY)
}
