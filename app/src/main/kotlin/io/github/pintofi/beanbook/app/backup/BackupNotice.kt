package io.github.pintofi.beanbook.app.backup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import io.github.pintofi.beanbook.app.OpenPage
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.reminders.ReminderNotice

/** The notice that scheduled backups have been failing for days. It names no ledger. */
internal object BackupNotice {
    private const val CHANNEL = "backup-failed"
    private const val ID = 7205

    fun post(context: Context) {
        // Off, or refused: the Backup page still shows the failure.
        if (!ReminderNotice.notificationsOn(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.backup_failing_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_beanbook)
                .setContentTitle(context.getString(R.string.backup_failing_title))
                .setContentText(context.getString(R.string.backup_failing_text))
                .setAutoCancel(true)
                .setContentIntent(OpenPage.pending(context, "MORE:BACKUP"))
                .build(),
        )
    }
}
