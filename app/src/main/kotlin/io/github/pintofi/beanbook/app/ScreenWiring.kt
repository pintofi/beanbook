package io.github.pintofi.beanbook.app

import androidx.compose.runtime.Composable
import io.github.pintofi.beanbook.app.ui.DocumentsUi
import io.github.pintofi.beanbook.app.ui.EditorState
import io.github.pintofi.beanbook.app.ui.EditorUi
import io.github.pintofi.beanbook.app.ui.ProjectsUi
import io.github.pintofi.beanbook.app.ui.trashUi
import io.github.pintofi.beanbook.core.data.TrashedProject
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot

/** The Projects page's message and buttons. Kept out of [MainActivity] for size. */
internal fun MainActivity.projectsUi(
    app: BeancountApplication,
    message: String?,
    trashed: List<TrashedProject>,
) = ProjectsUi(
    message = message,
    onOpen = { id -> openProject(app, id) },
    onCreate = { title -> startNewLedger(app, title) },
    onExport = { exportPicker.launch(null) },
    onImportFolder = { app.importController.chooseFile() },
    onImportArchive = { archivePicker.launch(arrayOf("*/*")) },
    onDelete = { id -> app.projectsState.delete(id) { openProject(app, it) } },
    onRename = { id, title -> renameProject(app, id, title) },
    trash = app.projectsState.trashUi(trashed),
)

/** The raw editor's state and buttons for the open project. */
internal fun editorUi(
    app: BeancountApplication,
    activeId: String,
    state: EditorState,
    message: String?,
    ledger: LedgerSnapshot?,
    checks: io.github.pintofi.beanbook.app.engine.EditorChecks,
) = EditorUi(
    state = state,
    checks = checks,
    message = message,
    files = app.editorController.filesFor(activeId, ledger?.includedFiles.orEmpty()),
    onOpenFile = { file -> app.editorController.open(activeId, file) },
    onCloseFile = { app.editorController.close(activeId) },
    onTextChanged = { text -> app.editorController.updateText(activeId, text) },
    onSaveFile = {
        app.editorController.save(activeId) {
            app.ledgerState.load(app.workspace.mainFile(activeId).absolutePath)
        }
    },
    onDiscardDraft = { app.editorController.discardDraft(activeId) },
)

/** What the Documents page does with a document, for the open project. */
@Composable
internal fun MainActivity.documentsUi(app: BeancountApplication, activeId: String?, message: String?) = DocumentsUi(
    message = message,
    onSave = { account, label -> attachDocument(app, activeId!!, account, label) },
    onDiscardPages = { app.documentCapture.reset(discardCaptures = true) },
    onRefile = { path, to, from -> refileDocument(app, activeId!!, path, to, from) },
    onUnlink = { path, from -> unlinkDocument(app, activeId!!, path, from) },
    onDeleteFile = { path -> deleteDocumentFile(app, activeId!!, path) },
    trash = documentTrashUi(app, activeId),
    onShare = { path -> shareDocument(app, activeId!!, path) },
    fileFor = { path -> documentFile(app, activeId, path) },
)
