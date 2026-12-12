package io.github.pintofi.beanbook.app.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.OpenPage
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.data.TemplateStore
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Looks, a few times a day, for templates whose reminder has come due, and posts one notice.
 *
 * Android decides when this runs, as for scheduled backups: it is a request the system batches against doze and
 * battery, so the app says "on the day, when Android lets Beanbook check", and the Home card is always the fallback.
 * No exact alarms, no network, no ledger: it reads the small templates files and nothing else.
 */
class ReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BeancountApplication ?: return Result.failure()
        val check = ReminderCheck(app.workspace, TemplateStore(app.workspace), app.reminderSettings)
        val now = ZonedDateTime.now()
        when (val outcome = withContext(Dispatchers.IO) { check.run(now) }) {
            ReminderOutcome.NoReminders -> WorkManager.getInstance(applicationContext).cancelUniqueWork(WORK_NAME)
            ReminderOutcome.Idle -> Unit
            is ReminderOutcome.Wait -> waitFor(outcome.after)
            is ReminderOutcome.Post -> {
                ReminderNotice.post(applicationContext, outcome.names, outcome.total)
                check.noticed(now)
            }
        }
        return Result.success()
    }

    private fun waitFor(after: Duration) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(after.toMinutes().coerceAtLeast(1), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniqueWork(WINDOW_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    companion object {
        const val WORK_NAME = "reminders"
        private const val WINDOW_WORK = "reminder-window"
        private const val EVERY_HOURS = 6L

        /** Makes sure the periodic check is scheduled; asking again changes nothing. */
        fun ensure(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(EVERY_HOURS, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Checks once now, for a change of hours that should take effect without waiting. */
        fun runSoon(context: Context) {
            ensure(context)
            WorkManager.getInstance(context).enqueueUniqueWork(
                WINDOW_WORK,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ReminderWorker>().build(),
            )
        }
    }
}

/** The notice: never an amount, an account or a project, and no names on the lock screen. */
internal object ReminderNotice {
    private const val CHANNEL = "reminders"
    private const val ID = 7203

    fun notificationsOn(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return allowed && manager.areNotificationsEnabled()
    }

    fun build(context: Context, names: List<String>, total: Int): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    context.getString(R.string.reminder_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = context.getString(R.string.reminder_channel_description) },
            )
        }
        val title = if (total == 1) {
            context.getString(R.string.reminder_notice_one, names.first())
        } else {
            context.resources.getQuantityString(R.plurals.reminder_notice_many, total, total)
        }
        val more = total - names.size
        val others = if (more > 0) " " + context.getString(R.string.reminder_notice_more, more) else ""
        val text = names.joinToString(", ") + others
        val hidden = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_beanbook)
            .setContentTitle(context.getString(R.string.reminder_notice_public))
            .build()
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_beanbook)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .setAutoCancel(true)
            .setContentIntent(OpenPage.pending(context, OpenPage.DUE))
            .build()
    }

    fun post(context: Context, names: List<String>, total: Int) {
        // Off, or refused: nothing is posted, and the Home card still lists what is due.
        if (!notificationsOn(context)) return
        context.getSystemService(NotificationManager::class.java).notify(ID, build(context, names, total))
    }

    fun clear(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)
}
