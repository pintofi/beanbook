package io.github.pintofi.beanbook.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
@Composable
internal fun MainActivity.editorUi(
    app: BeancountApplication,
    activeId: String,
    state: EditorState,
    message: String?,
    ledger: LedgerSnapshot?,
    checks: io.github.pintofi.beanbook.app.engine.EditorChecks,
): EditorUi {
    val folder by app.editorController.folder.collectAsStateWithLifecycle()
    val trash by app.editorController.trashed.collectAsStateWithLifecycle()
    val problem by app.editorController.problem.collectAsStateWithLifecycle()
    val sort by app.editorController.sort.collectAsStateWithLifecycle()
    return editorUiOf(app, activeId, state, message, ledger, checks, folder, trash, problem, sort)
}

private fun MainActivity.editorUiOf(
    app: BeancountApplication,
    activeId: String,
    state: EditorState,
    message: String?,
    ledger: LedgerSnapshot?,
    checks: io.github.pintofi.beanbook.app.engine.EditorChecks,
    folder: io.github.pintofi.beanbook.app.ui.FolderView?,
    trash: List<io.github.pintofi.beanbook.core.data.FileTrash.Item>,
    problem: io.github.pintofi.beanbook.app.engine.FileProblemNotice?,
    sort: io.github.pintofi.beanbook.core.data.FileSort,
) = EditorUi(
    state = state,
    checks = checks,
    message = message,
    folder = folder,
    onShowFolder = { path ->
        app.editorController.showFolder(
            activeId,
            path,
            ledger?.includedFiles.orEmpty().toSet(),
            app.mirror.conflicts.value.map { it.path }.toSet(),
        ) {
            if (app.mirror.folderUri == null) null
            else io.github.pintofi.beanbook.core.data.MirrorState(app.workspace).read(activeId)
        }
    },
    filesActions = filesActionsOf(
        app, activeId, trash, problem, sort, ledger?.includedFiles.orEmpty().toSet(),
        onRunFile = { row ->
            app.scriptRunner.runFile(app.workspace.projectDir(activeId).resolve(row.entry.relativePath))
            route(OpenPage.SCRIPTS)
        },
    ) { row -> shareLedgerFile(app, activeId, row.entry) },
    onOpenFile = { entry -> app.editorController.open(activeId, entry, ledger?.includedFiles.orEmpty().toSet()) },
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

/** What Files can do to the files it lists: make, delete and bring back, all through the editor controller. */
private fun filesActionsOf(
    app: BeancountApplication,
    activeId: String,
    trash: List<io.github.pintofi.beanbook.core.data.FileTrash.Item>,
    problem: io.github.pintofi.beanbook.app.engine.FileProblemNotice?,
    sort: io.github.pintofi.beanbook.core.data.FileSort,
    ledgerFiles: Set<String>,
    onRunFile: (io.github.pintofi.beanbook.app.ui.FolderRow) -> Unit,
    onShareFile: (io.github.pintofi.beanbook.app.ui.FolderRow) -> Unit,
) = io.github.pintofi.beanbook.app.ui.FilesActions(
    onCreateFile = { folder, name -> app.editorController.createFile(activeId, folder, name) },
    onCreateFolder = { folder, name -> app.editorController.createFolder(activeId, folder, name) },
    onDeleteFile = { row -> app.editorController.deleteFile(activeId, row) },
    onDeleteFolder = { entry -> app.editorController.deleteFolder(activeId, entry) },
    onShare = onShareFile,
    fileFor = { path -> app.workspace.projectDir(activeId).resolve(path) },
    sort = sort,
    onSort = { app.editorController.setSort(it) },
    onInclude = { row -> app.editorController.includeInMain(activeId, row) },
    onRun = onRunFile,
    onTransferFolder = { entry, folder, name -> app.editorController.transferFolder(activeId, entry, folder, name) },
    search = { query ->
        io.github.pintofi.beanbook.core.data.FolderSearch.search(
            app.workspace.projectDir(activeId),
            query,
            (ledgerFiles + app.workspace.mainFile(activeId).absolutePath)
                .mapNotNull { runCatching { java.io.File(it).canonicalPath }.getOrNull() }.toSet(),
        )
    },
    onOpenAt = { path, line -> app.editorController.openAt(activeId, path, line, ledgerFiles) },
    onTransfer = { row, folder, name, copy -> app.editorController.transfer(activeId, row, folder, name, copy) },
    listFolders = { io.github.pintofi.beanbook.core.data.FolderListing.folders(app.workspace.projectDir(activeId)) },
    trash = trash,
    onShowTrash = { app.editorController.showTrash(activeId) },
    onRestore = { item -> app.editorController.restore(activeId, item) },
    onDeleteForever = { item -> app.editorController.deleteForever(activeId, item) },
    onEmptyTrash = { app.editorController.emptyTrash(activeId) },
    problem = problem,
    onClearProblem = { app.editorController.clearProblem() },
)
