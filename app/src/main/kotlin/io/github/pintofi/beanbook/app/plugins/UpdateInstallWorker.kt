package io.github.pintofi.beanbook.app.plugins

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.OpenPage
import io.github.pintofi.beanbook.app.diagnostics.Diagnostics
import io.github.pintofi.beanbook.app.packages.AutoPackages
import io.github.pintofi.beanbook.app.packages.UpdateChecker
import io.github.pintofi.beanbook.app.sharing.SharingStatus
import io.github.pintofi.beanbook.app.work.KeepWorking
import io.github.pintofi.beanbook.core.data.AutoUpdate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Installs the updates the person allowed to install by themselves, when the phone is quiet.
 *
 * It asks the sources again first, because the check that queued it may have run in another process. Each
 * plugin and the package set are decided by [AutoUpdate] and [AutoPackages]; anything they refuse stays an
 * announcement. The run-time gates ([UpdateGates]) are read again before every install, since the person may
 * have opened the app meanwhile. An update that installs but does not load is rolled back, its version
 * written down so it is not tried again, and one notice says so.
 */
class UpdateInstallWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    private class Tally(var kept: Int = 0, var notKept: Boolean = false, var stopped: String? = null)

    override suspend fun doWork(): Result {
        val app = applicationContext as? BeancountApplication ?: return Result.failure()
        val settings = app.updateSettings
        if (settings.interval == UpdateInterval.OFF || !UpdateChecker.AVAILABLE) return Result.success()
        if (!settings.autoPlugins && !settings.autoPackages) return Result.success()
        notQuiet(app)?.let { return later("not now: $it") }
        val tally = Tally()
        if (settings.autoPlugins) installPlugins(app, settings, tally)
        if (settings.autoPackages && tally.stopped == null) installPackages(app, settings, tally)
        tally.stopped?.let { return later("stopped: $it") }
        if (tally.notKept) {
            UpdateNotice.postNotKept(applicationContext)
        } else if (tally.kept > 0) {
            UpdateNotice.postInstalled(applicationContext)
        }
        Diagnostics.i(TAG, "automatic install: ${tally.kept} kept, rolled back: ${tally.notKept}")
        return Result.success()
    }

    private suspend fun installPlugins(app: BeancountApplication, settings: UpdateSettings, tally: Tally) {
        val plugins = app.catalogueState
        plugins.checkNow(background = true)
        for (id in plugins.autoInstallable(settings.failed())) {
            tally.stopped = notQuiet(app)
            if (tally.stopped != null) return
            val key = plugins.updateKey(id) ?: continue
            when (val outcome = kept("Installing plugin updates") { plugins.updateNow(id) }) {
                is UpdateOutcome.Kept -> tally.kept++
                is UpdateOutcome.NotKept -> {
                    settings.recordFailed(key)
                    tally.notKept = true
                }
                is UpdateOutcome.Failed -> Diagnostics.w(TAG, "$id did not install: ${outcome.reason}")
                is UpdateOutcome.Skipped -> Diagnostics.i(TAG, "$id skipped: ${outcome.reason}")
            }
        }
    }

    private suspend fun installPackages(app: BeancountApplication, settings: UpdateSettings, tally: Tally) {
        val packages = app.packagesState
        packages.checkNow(background = true)
        val found = packages.updates.value
        if (AutoPackages.decide(found, settings.failed()) != AutoUpdate.Verdict.Install) return
        tally.stopped = notQuiet(app)
        if (tally.stopped != null) return
        when (val outcome = kept("Installing package updates") { packages.updateNow() }) {
            is UpdateOutcome.Kept -> tally.kept++
            is UpdateOutcome.NotKept -> {
                found.forEach { settings.recordFailed(AutoPackages.key(it)) }
                tally.notKept = true
            }
            is UpdateOutcome.Failed -> Diagnostics.w(TAG, "packages did not install: ${outcome.reason}")
            is UpdateOutcome.Skipped -> Diagnostics.i(TAG, "packages skipped: ${outcome.reason}")
        }
    }

    /**
     * Runs [block] under the same foreground service as a tapped install, so Android does not end the process
     * half way. Android lets a job start it only for some apps (those excluded from battery optimisation, for
     * one); where it refuses, the install carries on unprotected, and a kill is covered by the trial note and
     * the package switch's own recovery.
     */
    private suspend fun <T> kept(what: String, block: suspend () -> T): T =
        KeepWorking.around(
            applicationContext, what, page = OpenPage.PLUGINS,
            onUnprotected = { Diagnostics.w(TAG, "Android did not allow keeping the app alive for: $what") },
            block = block,
        )

    /** Tried again with backoff a few times, then left to the next check, so a busy phone is not polled for ever. */
    private fun later(why: String): Result {
        Diagnostics.i(TAG, why)
        return if (runAttemptCount + 1 < UpdateGates.MAX_ATTEMPTS) Result.retry() else Result.success()
    }

    private suspend fun notQuiet(app: BeancountApplication): String? {
        val inFront = withContext(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        val unfinished = app.registry.activeProjectId()?.let { app.journal.pending(it).isNotEmpty() } ?: false
        return UpdateGates.reasonNotToInstall(
            appInFront = inFront,
            keepingWork = KeepWorking.busy(),
            unfinishedSave = unfinished,
            scriptRunning = app.scriptRunner.running.value != null,
            sharingOn = app.sharingState.status.value !is SharingStatus.Off,
        )
    }

    companion object {
        const val WORK_NAME = "plugin-updates-install"
        private const val TAG = "UpdateInstallWorker"

        /** One job at a time: a second request while one is waiting changes nothing. */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<UpdateInstallWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .setRequiresStorageNotLow(true)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
