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
import io.github.pintofi.beanbook.core.data.BackupManifest
import io.github.pintofi.beanbook.core.data.BackupRecord
import io.github.pintofi.beanbook.core.domain.bestEffort
import java.io.File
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

        val tree = Uri.parse(folderUri)
        val permitted = applicationContext.contentResolver.persistedUriPermissions
            .any { it.uri == tree && it.isReadPermission && it.isWritePermission }
        if (!permitted) {
            settings.recordRun(Instant.now(), success = false, detail = FOLDER_LOST)
            return Result.failure()
        }
        val folder = DocumentFile.fromTreeUri(applicationContext, tree)
        val record = app.backupRecord
        val keep = settings.keep()
        val run = backUpEach(
            ledgers,
            write = { projectId -> write(app, folder, folderUri, projectId, passphrase) },
            prune = { projectId ->
                if (keep == null) BackupRecord.Pruned() else record.prune(projectId, folderUri, keep, Folder(app))
            },
        )
        passphrase?.fill('\u0000')
        if (!run.success) Log.w(TAG, "scheduled backup failed: ${run.detail}")
        settings.recordRun(Instant.now(), success = run.success, detail = run.detail)
        // Retried only when nothing was written, so a retry never writes a second copy of a ledger.
        // Retried with backoff: a missing folder may come back when the provider does.
        return if (run.retry) Result.retry() else Result.success()
    }

    /**
     * Writes [projectId]'s backup into [folder], reads it back and returns its file name. It is recorded from
     * the moment it exists, so a run that is killed leaves nothing the next one cannot find and remove.
     */
    private fun write(
        app: BeancountApplication,
        folder: DocumentFile?,
        folderUri: String,
        projectId: String,
        passphrase: CharArray?,
    ): String {
        checkNotNull(folder) { "the backup folder is no longer reachable" }
        val record = app.backupRecord
        val unfinished = record.load(projectId).filterNot { it.done }
        val name = app.backupController.suggestedName(projectId)
        val document = folder.createFile(MIME_TYPE, name) ?: error("could not create $name in the backup folder")
        val uri = document.uri.toString()
        var entry = BackupRecord.Entry(false, Instant.now(), name, folderUri, uri)
        try {
            record.save(projectId, record.load(projectId) + entry)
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
            entry = entry.copy(done = true, createdAt = readBack(app, uri, passphrase).createdAt)
        } catch (failure: Throwable) {
            // A truncated `.bcaz` in the folder looks like a backup and is not one.
            bestEffort { document.delete() }
            bestEffort { record.save(projectId, record.load(projectId).filterNot { it.document == uri }) }
            throw failure
        }
        // What an earlier, killed run left goes only now that there is a good newer backup.
        unfinished.forEach { bestEffort { Folder(app).delete(it.document) } }
        record.save(
            projectId,
            record.load(projectId)
                .filterNot { line -> unfinished.any { it.document == line.document } }
                .map { if (it.document == uri) entry else it },
        )
        return name
    }

    /** The manifest of the file as the folder now holds it, after checking every byte it lists. */
    private fun readBack(app: BeancountApplication, document: String, passphrase: CharArray?): BackupManifest =
        withLocalCopy(app, document) { local ->
            val archives = BackupArchive(app.workspace)
            val problems = archives.verify(local, passphrase, passphrase?.let { Argon2idKeyDerivation() })
            check(problems.isEmpty()) { "the written file does not check out: ${problems.first().describe()}" }
            checkNotNull(archives.peek(local)) { "the written file cannot be read back" }
        }

    private fun <T> withLocalCopy(app: BeancountApplication, document: String, use: (File) -> T): T {
        val local = File(app.cacheDir, "scheduled-check.bcaz")
        try {
            app.contentResolver.openInputStream(Uri.parse(document))
                ?.use { input -> local.outputStream().use { input.copyTo(it) } }
                ?: error("the backup folder cannot be read")
            return use(local)
        } finally {
            local.delete()
        }
    }

    private inner class Folder(private val app: BeancountApplication) : BackupRecord.Files {
        override fun manifest(document: String): BackupManifest? = runCatching {
            withLocalCopy(app, document) { BackupArchive(app.workspace).peek(it) }
        }.getOrNull()

        override fun delete(document: String): Boolean = runCatching {
            DocumentFile.fromSingleUri(app, Uri.parse(document))?.delete() == true
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "ScheduledBackup"
        private const val MIME_TYPE = "application/octet-stream"
        const val WORK_NAME = "scheduled-backup"
        const val FOLDER_LOST = "Beanbook can no longer open the backup folder. Choose it again."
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
    prune: (String) -> BackupRecord.Pruned,
): BackupRun {
    var deleted = 0
    var refused = 0
    val written = mutableListOf<String>()
    val failed = mutableListOf<String>()
    ledgers.forEach { ledger ->
        runCatching { write(ledger) }
            .onSuccess { name ->
                written += name
                runCatching { prune(ledger) }.onSuccess {
                    deleted += it.deleted
                    refused += it.refused
                }
            }
            .onFailure { failed += "$ledger: ${it.message ?: it.javaClass.simpleName}" }
    }
    val what = when {
        failed.isNotEmpty() -> failed.joinToString("; ")
        else -> written.singleOrNull() ?: "${written.size} ledgers"
    }
    val removed = if (deleted > 0) ". Old backups deleted: $deleted" else ""
    val kept = if (refused > 0) ". Old backups that could not be deleted: $refused" else ""
    return BackupRun(
        success = failed.isEmpty(),
        detail = what + removed + kept,
        retry = written.isEmpty() && failed.isNotEmpty(),
    )
}

/**
 * Where scheduled backups go, how many are kept, and what happened last time.
 *
 * Stored as plain text in app-private state, outside any project: it describes this device's
 * arrangement, not the ledger.
 */
class BackupSettings(private val stateDir: File) {

    private val folderFile get() = File(stateDir, "backup-folder")
    private val lastRunFile get() = File(stateDir, "backup-last-run")
    private val keepFile get() = File(stateDir, "backup-keep")
    private val encryptedFile get() = File(stateDir, "backup-encrypted")

    /**
     * The passphrase for scheduled backups, wrapped by an Android Keystore key like the remote
     * password. It lets a backup made with the screen off be encrypted, and it protects the copy
     * in the chosen folder, which may be synced elsewhere; it does not protect against someone
     * who can use this unlocked phone.
     */
    private val secret get() = io.github.pintofi.beanbook.app.remote.KeystoreSecret(
        File(stateDir, "backup-passphrase"),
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

    /** How many scheduled backups of each ledger to keep, or null to keep every one. */
    fun keep(): Int? = keepFile.takeIf { it.isFile }?.readText()?.trim()?.toIntOrNull()?.takeIf { it > 0 }

    fun setKeep(keep: Int?) {
        stateDir.mkdirs()
        if (keep == null) keepFile.delete() else keepFile.writeText(keep.toString())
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
