package io.github.pintofi.beanbook.app.capture

import android.app.Notification
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationReaderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun notice(title: String?, text: String?, big: String? = null, flags: Int = 0) =
        Notification.Builder(context, "test").setSmallIcon(android.R.drawable.ic_dialog_info).apply {
            title?.let { setContentTitle(it) }
            text?.let { setContentText(it) }
            big?.let { setStyle(Notification.BigTextStyle().bigText(it)) }
        }.build().also { it.flags = it.flags or flags }

    @Test fun theBodyIsTriedFirstThenTheTitleAndBodyTogether() {
        val texts = NotificationReader.texts(notice("HDFC Bank", "Rs.450.00 debited to zomato@upi"))
        assertEquals(listOf("Rs.450.00 debited to zomato@upi", "HDFC Bank\nRs.450.00 debited to zomato@upi"), texts)
    }

    @Test fun theLongTextWinsOverTheShortOne() {
        val texts = NotificationReader.texts(notice("Bank", "Rs.450.00 deb...", big = "Rs.450.00 debited to zomato@upi"))
        assertEquals("Rs.450.00 debited to zomato@upi", texts.first())
    }

    @Test fun anOngoingNoticeAGroupSummaryAndAnEmptyOneGiveNothing() {
        assertTrue(NotificationReader.texts(notice("Bank", "Rs.1", flags = Notification.FLAG_ONGOING_EVENT)).isEmpty())
        assertTrue(NotificationReader.texts(notice("Bank", "Rs.1", flags = Notification.FLAG_GROUP_SUMMARY)).isEmpty())
        assertTrue(NotificationReader.texts(notice(null, null)).isEmpty())
    }

    @Test fun aCodeInTheTitleDropsTheBodyToo() {
        assertTrue(NotificationReader.texts(notice("Your verification code", "482913")).isEmpty())
    }

    @Test fun aWarningOnItsOwnLineAboveAnAmountIsNotACode() {
        val texts = NotificationReader.texts(notice("Bank", "Never share your PIN.\n5000 debited from a/c **1234"))
        assertFalse(texts.isEmpty())
    }

    @Test fun theServiceIsOffUntilSwitchedOnAndOnlyTheSystemMayBindIt() {
        val name = ComponentName(context, NotificationReader::class.java)
        val info = context.packageManager.getServiceInfo(name, PackageManager.MATCH_DISABLED_COMPONENTS)
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", info.permission)
        NotificationReader.setEnabled(context, true)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            context.packageManager.getComponentEnabledSetting(name),
        )
        NotificationReader.setEnabled(context, false)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            context.packageManager.getComponentEnabledSetting(name),
        )
    }

    @Test fun aNotificationIsListedOnce() {
        assertEquals("Rs.450 paid", offered(listOf("Rs.450 paid", "Bank\nRs.450 paid")))
        assertEquals("Rs.450 spent\nat Shop", offered(listOf("at Shop", "Rs.450 spent\nat Shop")))
        assertEquals("Hello", offered(listOf("Hello", "Bank\nHello")))
        assertNull(offered(emptyList()))
    }
}
