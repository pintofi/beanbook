package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.backup.ScheduledBackupWorker
import io.github.pintofi.beanbook.app.ui.BackupUi
import io.github.pintofi.beanbook.app.ui.ScheduleEncryption
import io.github.pintofi.beanbook.app.ui.ScheduleKeep
import io.github.pintofi.beanbook.core.data.RestoreStaged

/** The Backup page state and what its buttons do, for the open project. Kept out of [MainActivity] for size. */
internal fun MainActivity.backupUi(
    app: BeancountApplication,
    activeId: String?,
    pendingRestore: RestoreStaged.Ready?,
    passphraseNeeded: Boolean,
    message: String?,
) = BackupUi(
    pendingRestore = pendingRestore,
    passphraseNeeded = passphraseNeeded,
    onUnlockRestore = { typed -> app.backupController.retryRestoreWithPassphrase(activeId, typed) },
    onBackUpNow = { typed, appDataKeys ->
        app.backupController.appDataForNextBackup = appDataKeys
        // Held only until the save-file picker comes back with a target.
        pendingBackupPassphrase = typed
        backupWriter.launch(app.backupController.suggestedName(activeId))
    },
    message = message,
    scheduleEnabled = scheduleEnabled,
    scheduleFolder = backupFolder,
    lastRun = app.backupSettings.lastRun(),
    rollbackPoints = app.backupController.rollbackPoints(activeId!!),
    onChooseRestoreFile = { backupReader.launch(arrayOf("application/octet-stream", "*/*")) },
    onCheckBackupFile = { backupChecker.launch(arrayOf("application/octet-stream", "*/*")) },
    onAcceptRestore = { keys, clash ->
        app.backupController.acceptRestore(activeId, keys, clash) {
            openProject(app, activeId)
            // The restored ledger is held; a new process drops whatever the one before it had imported.
            restartEngine(app, activeId)
        }
    },
    loadAppData = { app.backupController.appDataUi(activeId) },
    onDiscardRestore = { app.backupController.discardRestore(activeId) },
    onChooseScheduleFolder = { backupFolderPicker.launch(null) },
    onScheduleChanged = { enabled ->
        scheduleEnabled = enabled
        if (enabled) ScheduledBackupWorker.schedule(this) else ScheduledBackupWorker.cancel(this)
    },
    scheduleKeep = scheduleKeep(app),
    scheduleEncryption = ScheduleEncryption(
        app.backupSettings.encryptsScheduled(),
        app.backupSettings::setScheduledPassphrase,
    ),
)

/** The limit on scheduled backups, and which files a lower one would remove. */
private fun scheduleKeep(app: BeancountApplication) = ScheduleKeep(
    current = app.backupSettings.keep(),
    onChange = app.backupSettings::setKeep,
    wouldDelete = { keep ->
        val folder = app.backupSettings.folderUri()
        if (folder == null) {
            emptyList()
        } else {
            // One fewer than the limit: the next backup takes a place before anything is removed.
            app.workspace.listProjects().flatMap { ledger ->
                val done = app.backupRecord.load(ledger).filter { it.done && it.folder == folder }
                done.dropLast(keep - 1).map { it.name }
            }
        }
    },
)
