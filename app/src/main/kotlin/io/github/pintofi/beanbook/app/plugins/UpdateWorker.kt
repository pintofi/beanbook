package io.github.pintofi.beanbook.app.plugins

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.OpenPage
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.diagnostics.Diagnostics
import io.github.pintofi.beanbook.app.packages.UpdateChecker
import io.github.pintofi.beanbook.app.reminders.ReminderNotice
import java.util.concurrent.TimeUnit

/**
 * Looks, at the interval the person chose, for newer plugins and packages, and posts one notice when there are
 * new ones. It never installs anything: opening the notice goes to Plugins, where the update is a tap.
 *
 * Android decides when this runs, as for backups and reminders, so the interval is a floor and the screen says
 * "when Android allows". The Play edition cannot download, so there it is never scheduled and returns at once.
 */
class UpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BeancountApplication ?: return Result.failure()
        val settings = app.updateSettings
        if (settings.interval == UpdateInterval.OFF || !UpdateChecker.AVAILABLE) return Result.success()
        val plugins = app.catalogueState.checkNow(background = true)
        val packages = app.packagesState.checkNow(background = true)
        if (plugins.isFailure && packages.isFailure) {
            Diagnostics.w(TAG, "background update check could not ask: ${plugins.exceptionOrNull()?.message}")
            return Result.retry()
        }
        val found = plugins.getOrDefault(emptySet()) + packages.getOrDefault(emptySet())
        if ((found - settings.notified()).isNotEmpty()) UpdateNotice.post(applicationContext)
        settings.recordNotified(found)
        Diagnostics.i(TAG, "background update check: ${found.size} newer")
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "plugin-updates"
        private const val TAG = "UpdateWorker"

        /** Makes the schedule match [settings]: off, or the Play edition, cancels it; asking again changes nothing. */
        fun apply(context: Context, settings: UpdateSettings) {
            val work = WorkManager.getInstance(context)
            if (settings.interval == UpdateInterval.OFF || !UpdateChecker.AVAILABLE) {
                work.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(settings.interval.days, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}

/** The notice: no plugin or package names, on the lock screen or off it, and a tap opens Plugins. */
internal object UpdateNotice {
    private const val CHANNEL = "updates"
    private const val ID = 7204

    fun build(context: Context): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    context.getString(R.string.update_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = context.getString(R.string.update_channel_description) },
            )
        }
        val hidden = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_beanbook)
            .setContentTitle(context.getString(R.string.update_notice_available))
            .build()
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_beanbook)
            .setContentTitle(context.getString(R.string.update_notice_available))
            .setContentText(context.getString(R.string.update_notice_available_text))
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .setAutoCancel(true)
            .setContentIntent(OpenPage.pending(context, OpenPage.PLUGINS))
            .build()
    }

    fun post(context: Context) {
        // Off, or refused: nothing is posted, and the Plugins screen still lists what is newer.
        if (!ReminderNotice.notificationsOn(context)) return
        context.getSystemService(NotificationManager::class.java).notify(ID, build(context))
    }
}
