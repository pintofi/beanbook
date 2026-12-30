package io.github.pintofi.beanbook.app.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.BackupRetention
import io.github.pintofi.beanbook.core.domain.bestEffort
import java.time.Duration
import java.time.Instant

/**
 * Scheduled backups, through `WorkManager`.
 *
 * **Android decides when this runs, and the UI says so.** A periodic work request is a
 * request: the system batches it against doze, battery and network state, and the interval
 * is a floor rather than a promise. Telling the user "daily at 3am" would be a lie; telling
 * them "about once a day, when the device is charging and idle" is the truth.
 *
 * A run that cannot write reports failure. It never records a backup that did not happen —
 * a backup someone believes in but does not have is worse than none at all.
 */
class ScheduledBackupWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BeancountApplication ?: return Result.failure()
        val settings = app.backupSettings
        val folderUri = settings.folderUri() ?: return Result.failure()
        val ledgers = app.workspace.listProjects()
        if (ledgers.isEmpty()) return Result.success()
        // Read before anything is created in the folder. If encryption is on and the passphrase
        // cannot be read, nothing is written: a plain archive where an encrypted one was promised
        // would put the ledger in the folder in the one form the user asked not to.
        val passphrase = if (settings.encryptsScheduled()) settings.passphrase() else null
        if (settings.encryptsScheduled() && passphrase == null) {
            settings.recordRun(Instant.now(), success = false, detail = PASSPHRASE_LOST)
            return Result.failure()
        }

        val folder = DocumentFile.fromTreeUri(applicationContext, Uri.parse(folderUri))
        val run = backUpEach(
            ledgers,
            write = { projectId -> write(app, folder, projectId, passphrase) },
            prune = { projectId ->
                val pruned = app.backupController.applyRetention(folder!!, projectId, settings.retention())
                if (pruned.isNotEmpty()) Log.i(TAG, "retention removed ${pruned.size} old backup(s)")
            },
        )
        passphrase?.fill('\u0000')
        settings.recordRun(Instant.now(), success = run.success, detail = run.detail)
        // Retried only when nothing was written, so a retry never writes a second copy of a ledger.
        // Retried with backoff: a missing folder may come back when the provider does.
        return if (run.retry) Result.retry() else Result.success()
    }

    /** Writes [projectId]'s backup into [folder] and returns its file name. Leaves no partial file behind. */
    private fun write(
        app: BeancountApplication,
        folder: DocumentFile?,
        projectId: String,
        passphrase: CharArray?,
    ): String {
        checkNotNull(folder) { "the backup folder is no longer reachable" }
        val name = app.backupController.suggestedName(projectId)
        val document = folder.createFile(MIME_TYPE, name) ?: error("could not create $name in the backup folder")
        try {
            val title = app.registry.summarise(projectId).title
            applicationContext.contentResolver.openOutputStream(document.uri, "wt")?.use { out ->
                BackupArchive(app.workspace).write(
                    projectId = projectId,
                    out = out,
                    appVersion = app.appVersion,
                    projectTitle = title,
                    passphrase = passphrase,
                    derivation = passphrase?.let { Argon2idKeyDerivation() },
                )
            } ?: error("Android would not let Beanbook write $name")
        } catch (failure: Throwable) {
            // A truncated `.bcaz` in the folder looks like a backup and is not one.
            bestEffort { document.delete() }
            throw failure
        }
        return name
    }

    companion object {
        private const val TAG = "ScheduledBackup"
        private const val MIME_TYPE = "application/octet-stream"
        const val WORK_NAME = "scheduled-backup"
        const val PASSPHRASE_LOST =
            "the passphrase for scheduled backups can no longer be read, so nothing was written. " +
                "Set it again on the Backup screen."

        fun schedule(context: Context, every: Duration = Duration.ofDays(1)) {
            val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(every)
                .setConstraints(
                    Constraints.Builder()
                        // Backing up a ledger with documents is not something to do on a
                        // failing battery, and it needs no network at all.
                        .setRequiresBatteryNotLow(true)
                        .setRequiresStorageNotLow(true)
                        .build(),
                )
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        /** Whether the schedule is on. It reads WorkManager's database, so never on the main thread. */
        fun isScheduled(context: Context): Boolean =
            WorkManager.getInstance(context).getWorkInfosForUniqueWork(WORK_NAME).get()
                .any { !it.state.isFinished }
    }
}

/** What one scheduled run did, as the Backup page reports it. */
internal data class BackupRun(val success: Boolean, val detail: String, val retry: Boolean)

/**
 * Backs up every ledger. One that fails does not stop the others, and [prune] runs only after that
 * ledger's new backup is written: a failure there never costs the new backup or fails the run.
 */
internal fun backUpEach(
    ledgers: List<String>,
    write: (String) -> String,
    prune: (String) -> Unit,
): BackupRun {
    val written = mutableListOf<String>()
    val failed = mutableListOf<String>()
    ledgers.forEach { ledger ->
        runCatching { write(ledger) }
            .onSuccess { name ->
                written += name
                runCatching { prune(ledger) }
            }
            .onFailure { failed += "$ledger: ${it.message ?: it.javaClass.simpleName}" }
    }
    return BackupRun(
        success = failed.isEmpty(),
        detail = when {
            failed.isNotEmpty() -> failed.joinToString("; ")
            else -> written.singleOrNull() ?: "${written.size} ledgers"
        },
        retry = written.isEmpty() && failed.isNotEmpty(),
    )
}

/**
 * Where scheduled backups go, how many are kept, and what happened last time.
 *
 * Stored as plain text in app-private state, outside any project: it describes this device's
 * arrangement, not the ledger.
 */
class BackupSettings(private val stateDir: java.io.File) {

    private val folderFile get() = java.io.File(stateDir, "backup-folder")
    private val lastRunFile get() = java.io.File(stateDir, "backup-last-run")
    private val retentionFile get() = java.io.File(stateDir, "backup-retention")
    private val encryptedFile get() = java.io.File(stateDir, "backup-encrypted")

    /**
     * The passphrase for scheduled backups, wrapped by an Android Keystore key like the remote
     * password. It lets a backup made with the screen off be encrypted, and it protects the copy
     * in the chosen folder, which may be synced elsewhere; it does not protect against someone
     * who can use this unlocked phone.
     */
    private val secret get() = io.github.pintofi.beanbook.app.remote.KeystoreSecret(
        java.io.File(stateDir, "backup-passphrase"),
        alias = "io.github.pintofi.beanbook.backup.passphrase",
    )

    /** Observable, so the Backup screen follows a change made on it. */
    private var encrypted by androidx.compose.runtime.mutableStateOf(encryptedFile.isFile)

    fun encryptsScheduled(): Boolean = encrypted

    /** The saved passphrase, or null when there is none or it can no longer be decrypted. */
    fun passphrase(): CharArray? = secret.read()

    /** Turns encryption of scheduled backups on, or off with null. [passphrase] is copied, not kept. */
    fun setScheduledPassphrase(passphrase: CharArray?) {
        stateDir.mkdirs()
        if (passphrase == null) {
            encryptedFile.delete()
            secret.clear()
            encrypted = false
        } else {
            // The secret first: a marker with nothing behind it would make every run refuse.
            secret.store(passphrase)
            encryptedFile.writeText("on")
            encrypted = true
        }
    }

    fun folderUri(): String? = folderFile.takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }

    fun setFolder(uri: String?) {
        stateDir.mkdirs()
        if (uri == null) folderFile.delete() else folderFile.writeText(uri)
    }

    fun retention(): BackupRetention {
        val text = retentionFile.takeIf { it.isFile }?.readText()?.trim() ?: return BackupRetention()
        val parts = text.split(' ')
        val count = parts.getOrNull(0)?.toIntOrNull() ?: return BackupRetention()
        val days = parts.getOrNull(1)?.toLongOrNull() ?: 365
        return BackupRetention(keepCount = count, keepFor = Duration.ofDays(days))
    }

    fun setRetention(retention: BackupRetention) {
        stateDir.mkdirs()
        retentionFile.writeText("${retention.keepCount} ${retention.keepFor.toDays()}")
    }

    /** The last attempt, successful or not. Failures are kept: a silent failure is the bug. */
    fun recordRun(at: Instant, success: Boolean, detail: String) {
        stateDir.mkdirs()
        lastRunFile.writeText("${at.epochSecond}\n$success\n$detail\n")
    }

    fun lastRun(): String? {
        val lines = lastRunFile.takeIf { it.isFile }?.readLines() ?: return null
        val at = lines.getOrNull(0)?.toLongOrNull() ?: return null
        val success = lines.getOrNull(1)?.toBooleanStrictOrNull() ?: return null
        val detail = lines.getOrNull(2).orEmpty()
        val moment = Instant.ofEpochSecond(at)
        return if (success) {
            "Last backup: $moment ($detail)."
        } else {
            "Last backup attempt failed at $moment: $detail."
        }
    }
}
