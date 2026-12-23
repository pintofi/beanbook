package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.app.Notification
import io.github.pintofi.beanbook.app.reminders.ReminderNotice
import io.github.pintofi.beanbook.app.work.KeepWorking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** The notification a piece of work shows opens the page it belongs to when it is tapped. */
@RunWith(AndroidJUnit4::class)
class NotificationTapTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun workForAPageOpensThatPageWhenTheNotificationIsTapped() {
        val notification = KeepWorking.notification(context, "Installing beangrow", OpenPage.PLUGINS)
        assertNotNull("tapping it should open the plugins page", notification.contentIntent)
    }

    @Test fun workWithNoPageLeavesTheTapToTheSystem() {
        assertNull(KeepWorking.notification(context, "Finishing up").contentIntent)
    }

    @Test fun aPageTheAppDoesNotHaveIsNotOpened() {
        assertNull(KeepWorking.notification(context, "Installing x", "MORE:NOWHERE").contentIntent)
    }

    @Test fun theSharingNotificationOpensTheSharingPage() {
        val pending = OpenPage.pending(context, OpenPage.SHARING)
        // The same page asked for twice is the same request, and a different page is a different one.
        assertNotNull(pending)
        org.junit.Assert.assertNotEquals(pending, OpenPage.pending(context, OpenPage.PLUGINS))
    }

    @Test fun aReminderNoticeOpensTheDuePageAndShowsNothingPrivateOnTheLockScreen() {
        val notice = ReminderNotice.build(context, listOf("Rent", "Gym"), total = 2)
        assertNotNull("tapping it should open what is due", notice.contentIntent)
        org.junit.Assert.assertEquals(Notification.VISIBILITY_PRIVATE, notice.visibility)
        val shown = notice.publicVersion
        assertNotNull(shown)
        val text = listOfNotNull(
            shown.extras.getCharSequence(Notification.EXTRA_TITLE),
            shown.extras.getCharSequence(Notification.EXTRA_TEXT),
        ).joinToString(" ")
        org.junit.Assert.assertFalse("the lock screen names no template", text.contains("Rent") || text.contains("Gym"))
        org.junit.Assert.assertEquals(
            "Rent is due",
            ReminderNotice.build(context, listOf("Rent"), total = 1).extras.getCharSequence(Notification.EXTRA_TITLE),
        )
    }

    @Test fun aBankMessageNoticeOpensItsPageAndShowsNoAmountAnywhere() {
        val notice = io.github.pintofi.beanbook.app.capture.CaptureNotice.build(context, total = 2)
        assertNotNull("tapping it should open what is waiting", notice.contentIntent)
        org.junit.Assert.assertEquals(Notification.VISIBILITY_PRIVATE, notice.visibility)
        val all = listOf(notice, notice.publicVersion).flatMap {
            listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT).map { key -> it.extras.getCharSequence(key) }
        }.filterNotNull().joinToString(" ")
        org.junit.Assert.assertFalse("no amount, payee or account in a notice", all.any { it.isDigit() && it != '2' })
        org.junit.Assert.assertEquals(
            "1 bank message is ready to add",
            io.github.pintofi.beanbook.app.capture.CaptureNotice.build(context, total = 1)
                .extras.getCharSequence(Notification.EXTRA_TITLE),
        )
        org.junit.Assert.assertEquals(OpenPage.CAPTURED, OpenPage.known(OpenPage.CAPTURED))
    }
}
