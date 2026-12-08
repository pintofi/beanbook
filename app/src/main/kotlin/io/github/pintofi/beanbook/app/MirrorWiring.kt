package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.mirror.MirrorStatus
import io.github.pintofi.beanbook.app.ui.MirrorUi
import io.github.pintofi.beanbook.core.data.MirrorAction

/** The Mirror page state and what its buttons do, for the open project. Kept out of [MainActivity] for size. */
internal fun MainActivity.mirrorUi(
    app: BeancountApplication,
    activeId: String?,
    conflicts: List<MirrorAction.Conflict>,
    status: MirrorStatus,
    message: String?,
) = MirrorUi(
    enabled = mirrorEnabled,
    folder = mirrorFolder,
    conflicts = conflicts,
    status = status,
    message = message,
    onChooseFolder = { mirrorFolderPicker.launch(null) },
    onEnabledChanged = { on ->
        mirrorEnabled = on
        app.mirror.setEnabled(on)
        if (on) app.mirror.sync(activeId!!)
    },
    onSyncNow = { app.mirror.sync(activeId!!) },
    onKeepMine = { path -> app.mirror.keepMine(activeId!!, path) },
    onKeepTheirs = { path -> app.mirror.keepTheirs(activeId!!, path) },
)
