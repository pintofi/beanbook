package io.github.pintofi.beanbook.app.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.OpenPage
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.reminders.ReminderNotice

/**
 * The notice for a bank message that was read: never an amount, a payee, an account or a ledger, and nothing on the
 * lock screen. It only says that entries are ready; the Home card lists them, so a refused notification loses nothing.
 */
internal object CaptureNotice {
    private const val CHANNEL = "captured"
    private const val ID = 7204

    fun build(context: Context, total: Int): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    context.getString(R.string.captured_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = context.getString(R.string.captured_channel_description) },
            )
        }
        val title = context.resources.getQuantityString(R.plurals.captured_notice, total, total)
        val hidden = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_beanbook)
            .setContentTitle(context.getString(R.string.captured_notice_public))
            .build()
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_beanbook)
            .setContentTitle(title)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .setAutoCancel(true)
            .setContentIntent(OpenPage.pending(context, OpenPage.CAPTURED))
            .build()
    }

    fun post(context: Context, total: Int) {
        // Off, or refused: nothing is posted, and Home still lists what is ready.
        if (!ReminderNotice.notificationsOn(context)) return
        context.getSystemService(NotificationManager::class.java).notify(ID, build(context, total))
    }

    fun clear(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)
}

/** Where a bank message from outside (a text, a notification) is read: the one entry point for both. */
internal object CaptureIntake {
    /** Reads [text] and, when a layout fits it, keeps the entry and posts the notice. Returns whether it did. */
    suspend fun accept(app: BeancountApplication, text: String): Boolean {
        app.captureInboxState.accept(text) ?: return false
        CaptureNotice.post(app, app.captureInboxState.items.value.size)
        return true
    }
}
