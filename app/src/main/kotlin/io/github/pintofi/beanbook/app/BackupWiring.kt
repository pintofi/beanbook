package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.backup.ScheduledBackupWorker
import io.github.pintofi.beanbook.app.ui.BackupUi
import io.github.pintofi.beanbook.app.ui.ScheduleEncryption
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
    onUnlockRestore = { typed -> app.backupController.retryRestoreWithPassphrase(activeId!!, typed) },
    onBackUpNow = { typed, appDataKeys ->
        app.backupController.appDataForNextBackup = appDataKeys
        // Held only until the save-file picker comes back with a target.
        pendingBackupPassphrase = typed
        backupWriter.launch(app.backupController.suggestedName(activeId!!))
    },
    message = message,
    scheduleEnabled = scheduleEnabled,
    scheduleFolder = backupFolder,
    lastRun = app.backupSettings.lastRun(),
    rollbackPoints = app.backupController.rollbackPoints(activeId!!),
    onChooseRestoreFile = { backupReader.launch(arrayOf("application/octet-stream", "*/*")) },
    onAcceptRestore = { keys, clash ->
        app.backupController.acceptRestore(activeId!!, keys, clash) { openProject(app, activeId) }
    },
    loadAppData = { app.backupController.appDataUi(activeId) },
    onDiscardRestore = { app.backupController.discardRestore(activeId!!) },
    onChooseScheduleFolder = { backupFolderPicker.launch(null) },
    onScheduleChanged = { enabled ->
        scheduleEnabled = enabled
        if (enabled) ScheduledBackupWorker.schedule(this) else ScheduledBackupWorker.cancel(this)
    },
    scheduleEncryption = ScheduleEncryption(
        app.backupSettings.encryptsScheduled(),
        app.backupSettings::setScheduledPassphrase,
    ),
)
