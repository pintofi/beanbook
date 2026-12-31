package io.github.pintofi.beanbook.app.capture

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.core.domain.NotificationAppRules
import io.github.pintofi.beanbook.core.domain.SmsSenderRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reads the notifications of the apps the person chose (docs/dev/threat-model.md 3.8b).
 *
 * Bound only by the system, off in the manifest until the person turns the feature on, and useful only once they also
 * grant Notification access. The posting app's package is checked against the list before any of the notification's
 * text is opened, so every other app's notifications are never read. What a layout reads goes to the capture inbox;
 * the text is kept nowhere and logged nowhere.
 */
class NotificationReader : NotificationListenerService() {

    override fun onListenerConnected() {
        connected = this
    }

    override fun onListenerDisconnected() {
        connected = null
    }

    override fun onDestroy() {
        connected = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val app = applicationContext as? BeancountApplication ?: return
        val from = sbn.packageName
        val notification = sbn.notification
        app.workScope.launch(Dispatchers.IO) {
            if (!NotificationAppRules.allows(app.notificationAppStore.load(), from, app.packageName)) return@launch
            for (text in texts(notification)) {
                if (CaptureIntake.accept(app, text)) return@launch
            }
        }
    }

    companion object {
        /** The listener while the system has it bound, for reading what is showing when the person asks. */
        @Volatile
        var connected: NotificationReader? = null
            private set

        /**
         * What to try a layout on: the body of the notification, then its title and body together. An ongoing
         * notification and a group summary carry no single message, so they give nothing.
         */
        fun texts(notification: Notification): List<String> {
            if (notification.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY) != 0) {
                return emptyList()
            }
            val (title, body) = titleAndBody(notification)
            val texts = listOf(body, "$title\n$body").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            // A code in any part drops the whole notification. The code word may be the title, so title and body
            // are also read as one line. The body's own lines stay apart, or a warning above an amount looks like a code.
            val code = (texts + "$title $body").any(SmsSenderRules::carriesCode)
            return if (code) emptyList() else texts
        }

        /** The notification's heading and its message, as it shows them. Either may be empty. */
        fun titleAndBody(notification: Notification): Pair<String, String> {
            val extras = notification.extras
            val body = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            return extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty() to body?.toString().orEmpty()
        }

        /** Turns the service on or off to match the switch, so a switched-off app is never bound. */
        fun setEnabled(context: Context, on: Boolean) {
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context, NotificationReader::class.java),
                if (on) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                },
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
