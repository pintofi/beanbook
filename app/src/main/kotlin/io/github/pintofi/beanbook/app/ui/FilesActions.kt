package io.github.pintofi.beanbook.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import kotlinx.coroutines.launch
import io.github.pintofi.beanbook.core.data.Leftovers
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.engine.FileProblem
import io.github.pintofi.beanbook.app.engine.FileProblemNotice
import io.github.pintofi.beanbook.core.data.FileTrash
import io.github.pintofi.beanbook.core.data.FolderEntry

/** What the folder browser can do to the files it lists, and what it knows about the trash. */
class FilesActions(
    val onCreateFile: (folder: String, name: String) -> Unit,
    val onCreateFolder: (folder: String, name: String) -> Unit,
    val onDeleteFile: (FolderRow) -> Unit,
    val onDeleteFolder: (FolderEntry) -> Unit,
    val onShare: (FolderRow) -> Unit,
    val findLeftovers: suspend () -> List<Leftovers.Item>,
    val removeLeftovers: suspend (List<Leftovers.Item>) -> Int,
    val onTransfer: (row: FolderRow, toFolder: String, name: String, copy: Boolean) -> Unit,
    val listFolders: () -> List<String>,
    val trash: List<FileTrash.Item>,
    val onShowTrash: () -> Unit,
    val onRestore: (FileTrash.Item) -> Unit,
    val onDeleteForever: (FileTrash.Item) -> Unit,
    val onEmptyTrash: () -> Unit,
    val problem: FileProblemNotice?,
    val onClearProblem: () -> Unit,
)

private enum class NameFor { FILE, FOLDER }

/** New file, New folder and Trash, acting on the folder shown. */
@Composable
internal fun FilesToolbar(path: String, actions: FilesActions, onOpenTrash: () -> Unit) {
    var naming by rememberSaveable { mutableStateOf<NameFor?>(null) }
    var cleaning by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        ToolbarIcon(Icons.Outlined.NoteAdd, R.string.files_new_file) { naming = NameFor.FILE }
        ToolbarIcon(Icons.Outlined.CreateNewFolder, R.string.files_new_folder) { naming = NameFor.FOLDER }
        ToolbarIcon(Icons.Outlined.CleaningServices, R.string.files_cleanup) { cleaning = true }
        ToolbarIcon(Icons.Outlined.DeleteOutline, R.string.files_trash, onOpenTrash)
    }
    HorizontalDivider()
    if (cleaning) CleanupDialog(actions) { cleaning = false }
    naming?.let { kind ->
        NameDialog(
            title = stringResource(if (kind == NameFor.FILE) R.string.files_new_file else R.string.files_new_folder),
            onDone = { name ->
                if (kind == NameFor.FILE) actions.onCreateFile(path, name) else actions.onCreateFolder(path, name)
            },
            onDismiss = { naming = null },
        )
    }
}

/** Lists what the app left behind and removes it only when the person says so. */
@Composable
private fun CleanupDialog(actions: FilesActions, onDismiss: () -> Unit) {
    var items by remember { mutableStateOf<List<Leftovers.Item>?>(null) }
    var removed by remember { mutableStateOf<Int?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(Unit) { items = actions.findLeftovers() }
    val found = items.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_cleanup_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    removed != null -> Text(stringResource(R.string.files_cleanup_done, removed ?: 0))
                    items == null -> Text(stringResource(R.string.files_cleanup_looking))
                    found.isEmpty() -> Text(stringResource(R.string.files_cleanup_none))
                    else -> {
                        Text(stringResource(R.string.files_cleanup_body))
                        LazyColumn(Modifier.heightIn(max = 280.dp)) {
                            items(found, key = { it.relativePath }) { item ->
                                Text(
                                    "${item.relativePath} (${stringResource(leftoverKind(item.kind))})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (removed == null && found.isNotEmpty()) {
                Button(onClick = { scope.launch { removed = actions.removeLeftovers(found) } }) {
                    Text(stringResource(R.string.files_cleanup_remove))
                }
            } else {
                Button(onClick = onDismiss) { Text(stringResource(R.string.files_cleanup_ok)) }
            }
        },
        dismissButton = {
            if (removed == null && found.isNotEmpty()) {
                OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.keep_it)) }
            }
        },
    )
}

private fun leftoverKind(kind: Leftovers.Kind) = when (kind) {
    Leftovers.Kind.INTERRUPTED_WRITE -> R.string.files_leftover_interrupted
    Leftovers.Kind.LOAD_CACHE -> R.string.files_leftover_cache
    Leftovers.Kind.BYTECODE -> R.string.files_leftover_bytecode
    Leftovers.Kind.SAME_CONFLICT_COPY -> R.string.files_leftover_same
}

@Composable
private fun ToolbarIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = stringResource(label)) }
}

@Composable
private fun NameDialog(
    title: String,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
    action: String = stringResource(R.string.files_create),
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onDone(name)
                },
            ) { Text(action) }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The three-dot menu on a row: Delete, asked about first. */
@Composable
internal fun RowMenu(row: FolderRow, actions: FilesActions) {
    var open by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var transferring by rememberSaveable { mutableStateOf(false) }
    val entry = row.entry
    Row {
        IconButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.files_actions_for, entry.name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!entry.isFolder) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.files_share)) },
                    onClick = {
                        open = false
                        actions.onShare(row)
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.files_rename)) },
                    onClick = {
                        open = false
                        renaming = true
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.files_move_or_copy)) },
                    onClick = {
                        open = false
                        transferring = true
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                onClick = {
                    open = false
                    confirming = true
                },
            )
        }
    }
    if (renaming) {
        NameDialog(
            title = stringResource(R.string.files_rename_title, entry.name),
            initial = entry.name,
            action = stringResource(R.string.files_rename),
            onDone = { name ->
                actions.onTransfer(row, entry.relativePath.substringBeforeLast('/', ""), name, false)
            },
            onDismiss = { renaming = false },
        )
    }
    if (transferring) TransferDialog(row, actions) { transferring = false }
    if (confirming) {
        ConfirmRemoval(
            title = stringResource(R.string.files_delete_title, entry.name),
            body = stringResource(
                when {
                    entry.isFolder -> R.string.files_delete_folder_body
                    row.mirror != null -> R.string.files_delete_body_mirrored
                    else -> R.string.files_delete_body
                },
            ),
            action = stringResource(R.string.delete),
            onConfirm = { if (entry.isFolder) actions.onDeleteFolder(entry) else actions.onDeleteFile(row) },
            onDismiss = { confirming = false },
        )
    }
}

/** Where to put a file, and what to call it there: Move takes it from here, Copy leaves it. */
@Composable
private fun TransferDialog(row: FolderRow, actions: FilesActions, onDismiss: () -> Unit) {
    val folders = remember { actions.listFolders() }
    var to by rememberSaveable { mutableStateOf(row.entry.relativePath.substringBeforeLast('/', "")) }
    var name by rememberSaveable { mutableStateOf(row.entry.name) }
    val top = stringResource(R.string.files_top)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_move_or_copy_title, row.entry.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true,
                )
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(folders, key = { it }) { folder ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(selected = folder == to, role = Role.RadioButton) { to = folder },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = folder == to, onClick = null)
                            Text(folder.ifEmpty { top }, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        actions.onTransfer(row, to, name, true)
                    },
                ) { Text(stringResource(R.string.files_copy)) }
                Button(
                    onClick = {
                        onDismiss()
                        actions.onTransfer(row, to, name, false)
                    },
                ) { Text(stringResource(R.string.files_move)) }
            }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Says why an action did not happen, in a dialog. */
@Composable
internal fun FileProblemDialog(notice: FileProblemNotice?, onDismiss: () -> Unit) {
    if (notice == null) return
    val text = when (notice.problem) {
        FileProblem.NAME_EMPTY -> stringResource(R.string.files_problem_name_empty)
        FileProblem.NAME_CHARS -> stringResource(R.string.files_problem_name_chars)
        FileProblem.NAME_DOTS -> stringResource(R.string.files_problem_name_dots)
        FileProblem.NAME_LONG -> stringResource(R.string.files_problem_name_long)
        FileProblem.NAME_RESERVED -> stringResource(R.string.files_problem_name_reserved)
        FileProblem.NAME_EXISTS -> stringResource(R.string.files_problem_name_exists)
        FileProblem.IS_MAIN -> stringResource(R.string.files_problem_main)
        FileProblem.LEDGER_FILE -> stringResource(R.string.files_problem_ledger_file)
        FileProblem.FILE_OPEN -> stringResource(R.string.files_problem_open)
        FileProblem.NOT_EMPTY -> stringResource(R.string.files_problem_not_empty)
        FileProblem.GONE -> stringResource(R.string.files_gone)
        FileProblem.SOMETHING_THERE -> stringResource(R.string.files_problem_something_there)
        FileProblem.FAILED -> stringResource(R.string.files_problem_failed, notice.detail)
    }
    ErrorDialog(text, onDismiss)
}

/** What was deleted in the last 30 days, each with Restore and Delete for good. */
@Composable
internal fun TrashList(actions: FilesActions, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var emptying by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.files_trash_note),
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (actions.trash.isEmpty()) {
            Text(
                stringResource(R.string.files_trash_empty),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            OutlinedButton(onClick = { emptying = true }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.files_empty_trash))
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(actions.trash, key = { it.stamp }) { item ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(item.relativePath, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(
                            R.string.files_trash_row,
                            fileSize(item.bytes),
                            DateUtils.formatDateTime(context, item.trashedAt, WHEN),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = { actions.onRestore(item) }) { Text(stringResource(R.string.restore)) }
                        OutlinedButton(onClick = { actions.onDeleteForever(item) }) {
                            Text(stringResource(R.string.files_delete_forever))
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }
    if (emptying) {
        ConfirmRemoval(
            title = stringResource(R.string.files_empty_trash),
            body = stringResource(R.string.files_empty_trash_body),
            action = stringResource(R.string.files_empty_trash),
            onConfirm = actions.onEmptyTrash,
            onDismiss = { emptying = false },
        )
    }
}

private const val WHEN = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
