package io.github.pintofi.beanbook.app.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import io.github.pintofi.beanbook.app.OpenPage
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.diagnostics.Diagnostics
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.core.domain.bestEffort

/**
 * Keeps the app running while it finishes something the user started.
 *
 * Installing a plugin downloads and unpacks for tens of seconds, and saving an entry with a
 * receipt files a PDF and writes the ledger twice. Both were interrupted by switching apps or
 * turning the screen off: Android is free to stop a process nobody is looking at, and a
 * sleeping CPU does not finish a download.
 *
 * Two things hold the work in place for exactly as long as it runs, and no longer:
 * - a **foreground service**, with a notification saying what is being done, so the process
 *   keeps foreground priority after the user leaves; and
 * - a **partial wake lock**, so the CPU keeps running with the screen off. It has a timeout,
 *   so a stuck job cannot keep the phone awake for ever.
 *
 * Android does not allow a foreground service to start while the app is in the background.
 * Every caller starts work from a tap, so this is the rare case; when it happens the wake
 * lock still holds, and [onUnprotected] tells the user to keep the app open instead.
 */
object KeepWorking {

    private val lock = Any()
    private val running = LinkedHashMap<Long, Work>()

    /** What is being done, and the page of the app a tap on its notification opens. */
    private class Work(val what: String, val page: String?)
    private var next = 0L
    private var wakeLock: PowerManager.WakeLock? = null

    /**
     * Whether [WorkService] has called `startForeground` yet.
     *
     * Android gives a service started with `startForegroundService` a few seconds to call it,
     * and kills the *app* if it is stopped first. A save with a scanned page ends in well under
     * that, so `end` stopped the service before it had started: "Context.startForegroundService()
     * did not then call Service.startForeground()", a crash on every quick save.
     */
    private var serviceStarted = false

    /** Called by the service once it is in the foreground; stops it at once if nothing is left. */
    internal fun onServiceStarted(service: Service) {
        val idle = synchronized(lock) {
            serviceStarted = true
            running.isEmpty()
        }
        if (idle) service.stopSelf()
    }

    /** Whether an install or a save is being kept alive right now. */
    fun busy(): Boolean = synchronized(lock) { running.isNotEmpty() }

    internal fun onServiceDestroyed() {
        synchronized(lock) { serviceStarted = false }
    }

    /** Runs [block] with the app kept alive, describing it as [what] in the notification. */
    suspend fun <T> around(
        context: Context,
        what: String,
        onUnprotected: () -> Unit = {},
        /** The page a tap on the notification opens: an [io.github.pintofi.beanbook.app.OpenPage]. */
        page: String? = null,
        block: suspend () -> T,
    ): T {
        val app = context.applicationContext
        val id = begin(app, what, page, onUnprotected)
        try {
            return block()
        } finally {
            end(app, id)
        }
    }

    private fun begin(context: Context, what: String, page: String?, onUnprotected: () -> Unit): Long {
        val id: Long
        val first: Boolean
        synchronized(lock) {
            id = next++
            first = running.isEmpty()
            running[id] = Work(what, page)
            if (wakeLock == null) {
                wakeLock = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Beanbook:work")
                    .apply {
                        setReferenceCounted(false)
                        acquire(WAKE_LOCK_TIMEOUT_MS)
                    }
            }
        }
        val started = runCatching {
            val intent = Intent(context, WorkService::class.java).putExtra(EXTRA_WHAT, what).putExtra(EXTRA_PAGE, page)
            if (first) context.startForegroundService(intent) else context.startService(intent)
        }
        if (started.isFailure) {
            Diagnostics.w(TAG, "could not keep the app in the foreground for: $what", started.exceptionOrNull())
            onUnprotected()
        }
        return id
    }

    private fun end(context: Context, id: Long) {
        val remaining: Work?
        synchronized(lock) {
            running.remove(id)
            remaining = running.values.lastOrNull()
            if (remaining == null) {
                bestEffort { wakeLock?.takeIf { it.isHeld }?.release() }
                wakeLock = null
            }
        }
        orLog("keep work running") {
            if (remaining == null) {
                // Stopped now only if it is up; otherwise it stops itself the moment it has
                // started, which is the only order Android accepts.
                val up = synchronized(lock) { serviceStarted }
                if (up) context.stopService(Intent(context, WorkService::class.java))
            } else {
                context.startService(
                    Intent(context, WorkService::class.java)
                        .putExtra(EXTRA_WHAT, remaining.what)
                        .putExtra(EXTRA_PAGE, remaining.page),
                )
            }
        }
    }

    internal fun notification(context: Context, what: String, page: String? = null): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    context.getString(R.string.keep_working_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.keep_working_channel_description)
                    setShowBadge(false)
                },
            )
        }
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_beanbook)
            .setContentTitle(what)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        // A tap opens the page the work belongs to; with none given it opens the app where it was.
        OpenPage.known(page)?.let { builder.setContentIntent(OpenPage.pending(context, it)) }
        return builder.build()
    }

    /**
     * Longer than any install measured (BeangrowOnDeviceTest's 37 MB closure), short enough
     * that a job that never ends lets the phone sleep again.
     */
    private const val WAKE_LOCK_TIMEOUT_MS = 10 * 60 * 1000L

    /** What to say when Android would not let the work be protected. */
    const val KEEP_OPEN = "Keep Beanbook open and the screen on until this finishes."

    internal const val EXTRA_WHAT = "what"
    internal const val EXTRA_PAGE = "page"
    private const val CHANNEL = "work"
    private const val TAG = "KeepWorking"
}

/** The foreground service [KeepWorking] runs under. It does no work itself. */
class WorkService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        KeepWorking.onServiceDestroyed()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val what = intent?.getStringExtra(KeepWorking.EXTRA_WHAT) ?: "Finishing up"
        val notification = KeepWorking.notification(this, what, intent?.getStringExtra(KeepWorking.EXTRA_PAGE))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        KeepWorking.onServiceStarted(this)
        // Not restarted if Android stops it: the work it guards lives in the app's process,
        // and a restarted service with nothing to guard would only show a stale notification.
        return START_NOT_STICKY
    }

    private companion object {
        const val NOTIFICATION_ID = 7201
    }
}
