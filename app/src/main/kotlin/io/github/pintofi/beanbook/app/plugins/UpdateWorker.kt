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
 * new ones. It never installs anything itself: opening the notice goes to Plugins, where the update is a tap, and
 * when the person turned on installing by themselves it hands the rest to [UpdateInstallWorker].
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
        // Installing is a job of its own, with its own constraints; it asks again and decides for itself.
        if (found.isNotEmpty() && (settings.autoPlugins || settings.autoPackages)) {
            UpdateInstallWorker.enqueue(applicationContext)
        }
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
            if (!settings.autoPlugins && !settings.autoPackages) work.cancelUniqueWork(UpdateInstallWorker.WORK_NAME)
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

/** The notices: no plugin or package names, on the lock screen or off it, and a tap opens Plugins. */
internal object UpdateNotice {
    private const val CHANNEL = "updates"
    private const val FOUND = 7204
    private const val DONE = 7205

    private fun build(context: Context, title: Int, text: Int, page: String = OpenPage.PLUGINS): Notification {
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
            .setContentTitle(context.getString(title))
            .build()
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_beanbook)
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(text))
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .setAutoCancel(true)
            .setContentIntent(OpenPage.pending(context, page))
            .build()
    }

    fun build(context: Context): Notification =
        build(context, R.string.update_notice_available, R.string.update_notice_available_text, OpenPage.UPDATES)

    /** Off, or refused: nothing is posted, and the Plugins screen still lists what is newer. */
    private fun show(context: Context, id: Int, notice: Notification) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // What the first notice announced has been dealt with, so it does not stay beside the answer.
        if (id == DONE) manager.cancel(FOUND)
        if (!ReminderNotice.notificationsOn(context)) return
        manager.notify(id, notice)
    }

    fun post(context: Context) = show(context, FOUND, build(context))

    /** Updates went in on their own. */
    fun postInstalled(context: Context) =
        show(context, DONE, build(context, R.string.update_notice_installed, R.string.update_notice_installed_text))

    /** An update did not load, so the earlier version is back. Said once: that version is not tried again. */
    fun postNotKept(context: Context) =
        show(context, DONE, build(context, R.string.update_notice_not_kept, R.string.update_notice_not_kept_text))
}
