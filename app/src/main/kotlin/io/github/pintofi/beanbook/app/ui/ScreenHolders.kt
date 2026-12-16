package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.engine.EditorChecks

/** What the Projects page needs, handed down as one thing: its message, and what each button does. */
data class ProjectsUi(
    val message: String?,
    val onOpen: (String) -> Unit,
    val onCreate: (String) -> Unit,
    val onExport: () -> Unit,
    val onImportFolder: () -> Unit,
    val onImportArchive: () -> Unit,
    val onDelete: (String) -> Unit,
    val onRename: (String, String) -> Unit,
    val trash: ProjectTrash,
)

/** What the raw editor needs: the open file's state, the folder being shown, and what each button does. */
data class EditorUi(
    val state: EditorState,
    val checks: EditorChecks = EditorChecks(),
    val message: String?,
    val folder: FolderView?,
    val onShowFolder: (String) -> Unit,
    val filesActions: FilesActions?,
    val onOpenFile: (io.github.pintofi.beanbook.core.data.FolderEntry) -> Unit,
    val onCloseFile: () -> Unit,
    val onTextChanged: (String) -> Unit,
    val onSaveFile: () -> Unit,
    val onDiscardDraft: () -> Unit,
)

/** What the Documents page does with a document, beside the list itself. */
data class DocumentsUi(
    val message: String?,
    val onSave: (account: String, label: String?) -> Unit,
    val onDiscardPages: () -> Unit,
    val onRefile: (String, String, String?) -> Unit,
    val onUnlink: (String, String?) -> Unit,
    val onDeleteFile: (String) -> Unit,
    val trash: DocumentTrash,
    val onShare: (String) -> Unit,
    val fileFor: (String) -> java.io.File,
)
