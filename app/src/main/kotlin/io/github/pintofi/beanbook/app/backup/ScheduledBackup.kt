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
import io.github.pintofi.beanbook.core.data.AppDataGroup
import io.github.pintofi.beanbook.core.data.AppDataPayload
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.BackupManifest
import io.github.pintofi.beanbook.core.data.BackupRecord
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.domain.bestEffort
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import java.time.ZoneId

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
            record(settings, success = false, detail = PASSPHRASE_LOST)
            return Result.failure()
        }

        val tree = Uri.parse(folderUri)
        val permitted = applicationContext.contentResolver.persistedUriPermissions
            .any { it.uri == tree && it.isReadPermission && it.isWritePermission }
        if (!permitted) {
            record(settings, success = false, detail = FOLDER_LOST)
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
        record(settings, run.success, run.detail)
        // An unchanged ledger is skipped, so a retry writes no second copy. Retried with backoff:
        // a missing folder may come back when the provider does.
        return if (run.retry) Result.retry() else Result.success()
    }

    /** Every run ends here, including those that could not start, so lasting failures are always told. */
    private fun record(settings: BackupSettings, success: Boolean, detail: String) {
        settings.recordRun(Instant.now(), success = success, detail = detail)
        if (settings.shouldTellOfFailure(Instant.now())) BackupNotice.post(applicationContext)
    }

    /**
     * Writes [projectId]'s backup into [folder] and returns its file name, or null when nothing has changed
     * since the last one there. The file is read back and compared. It is recorded from the moment it exists,
     * so a run that is killed leaves nothing the next one cannot find and remove.
     */
    private fun write(
        app: BeancountApplication,
        folder: DocumentFile?,
        folderUri: String,
        projectId: String,
        passphrase: CharArray?,
    ): String? {
        checkNotNull(folder) { "the backup folder is no longer reachable" }
        val local = File(app.cacheDir, "scheduled-write.bcaz")
        try {
            val record = app.backupRecord
            val lines = record.load(projectId)
            val encryption = BackupSettings(app.filesDir.resolve("state")).encryptionMark()
            val appData = scheduledAppData(app, projectId)
            // Asked before anything is built: an unchanged ledger then costs reading its files, and no more.
            val now = markNow(app.workspace, projectId, appData, encryption)
            // The mark kept is the one of what went in, should a file have been saved since.
            val content = unlessAlreadyWritten(lines, folderUri, now, Folder(app)::exists) {
                build(app, projectId, appData, passphrase, local)
            } ?: return null

            val name = app.backupController.suggestedName(projectId)
            val document = folder.createFile(MIME_TYPE, name) ?: error("could not create $name in the backup folder")
            val uri = document.uri.toString()
            // The folder renames a second file of the same minute; record and report the name it got.
            val made = document.name ?: name
            val entry = BackupRecord.Entry(false, Instant.now(), made, folderUri, uri, content)
            try {
                record.save(projectId, lines + entry)
                app.contentResolver.openOutputStream(document.uri, "wt")?.use { out ->
                    local.inputStream().use { it.copyTo(out) }
                } ?: error("Android would not let Beanbook write $name")
                val written = app.contentResolver.openInputStream(document.uri)?.use { BackupArchive.sha256(it) }
                check(written == BackupArchive.sha256(local)) { "the written file does not match what was sent" }
            } catch (failure: Throwable) {
                // A truncated `.bcaz` in the folder looks like a backup and is not one. If it cannot be deleted
                // now, it stays recorded as unfinished, so a later run removes it.
                if (runCatching { document.delete() }.getOrDefault(false)) bestEffort { record.save(projectId, lines) }
                throw failure
            }
            // What an earlier, killed run left goes only now that there is a good newer backup.
            val unfinished = lines.filterNot { it.done }.filter { line ->
                runCatching { Folder(app).delete(line.document) || !Folder(app).exists(line.document) }
                    .getOrDefault(false)
            }
            val createdAt = checkNotNull(BackupArchive(app.workspace).peek(local)).createdAt
            record.save(projectId, lines - unfinished.toSet() + entry.copy(done = true, createdAt = createdAt))
            return made
        } finally {
            local.delete()
        }
    }

    private fun scheduledAppData(app: BeancountApplication, projectId: String): List<AppDataPayload> {
        val source = AppDataSource(app.workspace, app.filesDir.resolve("state"))
        val chosen = source.available(projectId).filter { it.selectable && it.group in SCHEDULED_APP_DATA }
        return source.payloads(projectId, chosen.map { it.key }.toSet())
    }

    /**
     * Builds [projectId]'s backup in [into], with the settings that belong to the ledger: templates, entry files,
     * share rules, layouts, colour and the list of catalogue plugins. Scripts and server addresses stay out.
     * Returns a mark of what went in.
     */
    private fun build(
        app: BeancountApplication,
        projectId: String,
        appData: List<AppDataPayload>,
        passphrase: CharArray?,
        into: File,
    ): String {
        val manifest = into.outputStream().use { out ->
            BackupArchive(app.workspace).write(
                projectId = projectId,
                out = out,
                appVersion = app.appVersion,
                projectTitle = app.registry.summarise(projectId).title,
                passphrase = passphrase,
                derivation = passphrase?.let { Argon2idKeyDerivation() },
                appData = appData,
            )
        }
        return scheduledMark(
            manifest.files,
            manifest.appData.map { it.path to it.sha256 },
            BackupSettings(app.filesDir.resolve("state")).encryptionMark(),
            manifest.rootFile,
        )
    }

    private inner class Folder(private val app: BeancountApplication) : BackupRecord.Files {
        override fun manifest(document: String): BackupManifest? = runCatching {
            val local = File(app.cacheDir, "scheduled-check.bcaz")
            try {
                app.contentResolver.openInputStream(Uri.parse(document))
                    ?.use { input -> local.outputStream().use { input.copyTo(it) } }
                    ?.let { BackupArchive(app.workspace).peek(local) }
            } finally {
                local.delete()
            }
        }.getOrNull()

        fun exists(document: String): Boolean = runCatching {
            DocumentFile.fromSingleUri(app, Uri.parse(document))?.exists() == true
        }.getOrDefault(false)

        override fun delete(document: String): Boolean = runCatching {
            DocumentFile.fromSingleUri(app, Uri.parse(document))?.delete() == true
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "ScheduledBackup"
        private const val MIME_TYPE = "application/octet-stream"
        private val SCHEDULED_APP_DATA = setOf(
            AppDataGroup.TEMPLATES,
            AppDataGroup.ENTRY_FILES,
            AppDataGroup.SHARE_RULES,
            AppDataGroup.MESSAGE_LAYOUTS,
            AppDataGroup.COLOUR,
            AppDataGroup.CATALOGUE,
        )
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
    write: (String) -> String?,
    prune: (String) -> BackupRecord.Pruned,
): BackupRun {
    var deleted = 0
    var refused = 0
    val written = mutableListOf<String>()
    val failed = mutableListOf<String>()
    ledgers.forEach { ledger ->
        runCatching { write(ledger) }
            .onSuccess { name ->
                name?.let { written += it }
                runCatching { prune(ledger) }.onSuccess {
                    deleted += it.deleted
                    refused += it.refused
                }
            }
            .onFailure { failed += "$ledger: ${it.message ?: it.javaClass.simpleName}" }
    }
    val what = when {
        failed.isNotEmpty() -> failed.joinToString("; ")
        written.isEmpty() -> "no changes since the last backup"
        else -> written.singleOrNull() ?: "${written.size} ledgers"
    }
    val removed = if (deleted > 0) ". Old backups deleted: $deleted" else ""
    val kept = if (refused > 0) ". Old backups that could not be deleted: $refused" else ""
    return BackupRun(
        success = failed.isEmpty(),
        detail = what + removed + kept,
        retry = failed.isNotEmpty(),
    )
}

/**
 * The mark of a backup holding [files] and [appData] (path and checksum), worked out before or after it is built.
 * [rootFile] is the manifest's: null for the usual main file.
 */
internal fun scheduledMark(
    files: List<BackupManifest.Entry>,
    appData: List<Pair<String, String>>,
    encryption: String,
    rootFile: String? = null,
): String = contentMark(
    files.map { "${it.path} ${it.sha256}" } + appData.map { "${it.first} ${it.second}" } +
        listOfNotNull(rootFile?.let { "main file $it" }),
    encryption,
)

@JvmName("scheduledMarkOfPayloads")
internal fun scheduledMark(
    files: List<BackupManifest.Entry>,
    appData: List<AppDataPayload>,
    encryption: String,
    rootFile: String? = null,
): String = scheduledMark(files, appData.map { it.path to BackupArchive.sha256(it.bytes) }, encryption, rootFile)

/** The mark a backup of [projectId] would have if it were built now. */
internal fun markNow(
    workspace: ProjectWorkspace,
    projectId: String,
    appData: List<AppDataPayload>,
    encryption: String,
): String = scheduledMark(
    BackupArchive(workspace).entries(projectId),
    appData,
    encryption,
    workspace.rootPath(projectId).takeIf { !ProjectWorkspace.isDefaultRoot(it) },
)

/** Runs [build] only when [folder] does not already hold a backup of [mark]; null when it does. */
internal fun <T> unlessAlreadyWritten(
    lines: List<BackupRecord.Entry>,
    folder: String,
    mark: String,
    exists: (String) -> Boolean,
    build: () -> T,
): T? = if (alreadyWritten(lines, folder, mark, exists)) null else build()

/** Whether the newest finished backup in [folder] already holds [mark] and is still there. */
internal fun alreadyWritten(
    lines: List<BackupRecord.Entry>,
    folder: String,
    mark: String,
    exists: (String) -> Boolean,
): Boolean {
    val last = lines.lastOrNull { it.done && it.folder == folder } ?: return false
    return last.content == mark && exists(last.document)
}

/** Equal for two runs only when the same files would be written under the same encryption. */
internal fun contentMark(files: List<String>, encryption: String): String =
    BackupArchive.sha256((files.sorted() + encryption).joinToString("\n").toByteArray())

/**
 * Where scheduled backups go, how many are kept, and what happened last time.
 *
 * Stored as plain text in app-private state, outside any project: it describes this device's
 * arrangement, not the ledger.
 */
private const val FAILING_DAYS = 3
private const val TOLD = "told"

class BackupSettings(private val stateDir: File) {

    private val folderFile get() = File(stateDir, "backup-folder")
    private val lastRunFile get() = File(stateDir, "backup-last-run")
    private val keepFile get() = File(stateDir, "backup-keep")
    private val encryptedFile get() = File(stateDir, "backup-encrypted")
    private val failingFile get() = File(stateDir, "backup-failing-since")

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

    /** Changes whenever the passphrase is set, and says nothing about the passphrase itself. */
    fun encryptionMark(): String = if (encryptedFile.isFile) encryptedFile.readText() else ""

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
            // New each time, so the next run writes a file that opens with this passphrase.
            encryptedFile.writeText(java.util.UUID.randomUUID().toString())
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
        if (success) {
            failingFile.delete()
        } else if (!failingFile.isFile) {
            failingFile.writeText(at.epochSecond.toString())
        }
    }

    /** True once per run of failures, when backups have been failing for [FAILING_DAYS] days. */
    fun shouldTellOfFailure(now: Instant): Boolean {
        val since = failingFile.takeIf { it.isFile }?.readText()?.toLongOrNull() ?: return false
        if (Duration.between(Instant.ofEpochSecond(since), now).toDays() < FAILING_DAYS) return false
        failingFile.writeText(TOLD)
        return true
    }

    fun lastRun(): String? {
        val lines = lastRunFile.takeIf { it.isFile }?.readLines() ?: return null
        val at = lines.getOrNull(0)?.toLongOrNull() ?: return null
        val success = lines.getOrNull(1)?.toBooleanStrictOrNull() ?: return null
        val detail = lines.getOrNull(2).orEmpty()
        val moment = readableMoment(Instant.ofEpochSecond(at))
        return if (success) {
            "Last backup: $moment ($detail)."
        } else {
            "Last backup attempt failed at $moment: $detail."
        }
    }
}

/** An instant as the person's own locale writes a date and a time. */
internal fun readableMoment(at: Instant): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(at)
