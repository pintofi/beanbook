package io.github.pintofi.beanbook.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.LocalPeeked
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.engine.FileProblem
import io.github.pintofi.beanbook.app.engine.FileProblemNotice
import io.github.pintofi.beanbook.core.data.FileSort
import io.github.pintofi.beanbook.core.data.FileTrash
import io.github.pintofi.beanbook.core.data.FolderEntry
import io.github.pintofi.beanbook.core.data.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What the folder browser can do to the files it lists, and what it knows about the trash. */
class FilesActions(
    val onCreateFile: (folder: String, name: String) -> Unit,
    val onCreateFolder: (folder: String, name: String) -> Unit,
    val onDeleteFile: (FolderRow) -> Unit,
    val onDeleteFolder: (FolderEntry) -> Unit,
    val onShare: (FolderRow) -> Unit,
    val fileFor: (relativePath: String) -> java.io.File,
    val onInclude: (FolderRow) -> Unit,
    val onRun: (FolderRow) -> Unit,
    val onTransferFolder: (FolderEntry, folder: String, name: String) -> Unit,
    val sort: FileSort,
    val onSort: (FileSort) -> Unit,
    val search: (query: String) -> SearchResult,
    val onOpenAt: (relativePath: String, line: Int) -> Unit,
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

/** Sort, search and Trash for the folder shown. */
@Composable
internal fun FilesToolbar(
    actions: FilesActions,
    onOpenTrash: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    var sorting by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Box {
            ToolbarIcon(Icons.Outlined.SwapVert, R.string.files_sort) { sorting = true }
            SortMenu(sorting, actions.sort, actions.onSort) { sorting = false }
        }
        ToolbarIcon(Icons.Outlined.Search, R.string.files_search, onOpenSearch)
        ToolbarIcon(Icons.Outlined.DeleteOutline, R.string.files_trash, onOpenTrash)
    }
    HorizontalDivider()
}

/** The add button of the folder shown: it opens into New file and New folder. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NewInFolderMenu(path: String, actions: FilesActions, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf<NameFor?>(null) }
    androidx.activity.compose.BackHandler(enabled = open && !LocalPeeked.current) { open = false }
    val add = stringResource(R.string.files_add)
    FloatingActionButtonMenu(
        expanded = open,
        modifier = modifier,
        button = {
            ToggleFloatingActionButton(
                checked = open,
                onCheckedChange = { open = it },
                modifier = Modifier.semantics { contentDescription = add },
            ) {
                Icon(
                    if (open) Icons.Filled.Close else Icons.Filled.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.run { if (open) onPrimary else onPrimaryContainer },
                )
            }
        },
    ) {
        listOf(
            Triple(NameFor.FILE, R.string.files_new_file, Icons.AutoMirrored.Outlined.NoteAdd),
            Triple(NameFor.FOLDER, R.string.files_new_folder, Icons.Outlined.CreateNewFolder),
        ).forEach { (kind, label, icon) ->
            FloatingActionButtonMenuItem(
                onClick = {
                    open = false
                    naming = kind
                },
                icon = { Icon(icon, contentDescription = null) },
                text = { Text(stringResource(label)) },
            )
        }
    }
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

@Composable
private fun ToolbarIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
    ) { Icon(icon, contentDescription = stringResource(label)) }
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
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                placeholder = { Text(stringResource(R.string.hint_file_name)) },
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onDone(name)
                },
                shapes = ButtonDefaults.shapes(),
            ) { Text(action) }
        },
        dismissButton = { TonalButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The three-dot menu on a row: Delete, asked about first. */
@Composable
internal fun RowMenu(row: FolderRow, actions: FilesActions) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var transferring by rememberSaveable { mutableStateOf(false) }
    var running by rememberSaveable { mutableStateOf(false) }
    val entry = row.entry
    val share = stringResource(R.string.files_share)
    val include = stringResource(R.string.files_include)
    val runScript = stringResource(R.string.files_run_script)
    val rename = stringResource(R.string.files_rename)
    val moveOrCopy = stringResource(R.string.files_move_or_copy)
    val moveOrRename = stringResource(R.string.files_move_or_rename)
    val delete = stringResource(R.string.delete)
    OverflowMenu(
        stringResource(R.string.files_actions_for, entry.name),
        buildList {
            if (entry.isFolder) {
                add(MenuAction(moveOrRename) { transferring = true })
            } else {
                add(MenuAction(share) { actions.onShare(row) })
                if (row.canInclude()) add(MenuAction(include) { actions.onInclude(row) })
                if (entry.name.endsWith(".py", ignoreCase = true)) add(MenuAction(runScript) { running = true })
                add(MenuAction(rename) { renaming = true })
                add(MenuAction(moveOrCopy) { transferring = true })
            }
            add(MenuAction(delete, removes = true) { confirming = true })
        },
    )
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
    if (running) {
        AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = { running = false },
            title = { Text(stringResource(R.string.files_run_title, entry.name)) },
            text = { Text(stringResource(R.string.files_run_body)) },
            confirmButton = {
                Button(onClick = {
                    running = false
                    actions.onRun(row)
                },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.files_run_action))
                }
            },
            dismissButton = { TonalButton(
                onClick = { running = false },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.cancel)) } },
        )
    }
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
    val isFolder = row.entry.isFolder
    val own = row.entry.relativePath
    // A folder cannot go into itself, so it and what is under it are not offered.
    val folders = remember { actions.listFolders().filter { !isFolder || (it != own && !it.startsWith("$own/")) } }
    var to by rememberSaveable { mutableStateOf(row.entry.relativePath.substringBeforeLast('/', "")) }
    var name by rememberSaveable { mutableStateOf(row.entry.name) }
    val top = stringResource(R.string.files_top)
    AlertDialog(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (isFolder) R.string.files_move_folder_title else R.string.files_move_or_copy_title,
                    row.entry.name,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.hint_file_name)) },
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
                if (!isFolder) {
                    TonalButton(
                        onClick = {
                            onDismiss()
                            actions.onTransfer(row, to, name, true)
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.files_copy)) }
                }
                Button(
                    onClick = {
                        onDismiss()
                        if (isFolder) {
                            actions.onTransferFolder(row.entry, to, name)
                        } else {
                            actions.onTransfer(row, to, name, false)
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.files_move)) }
            }
        },
        dismissButton = { TonalButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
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
        FileProblem.ALREADY_INCLUDED -> stringResource(R.string.files_problem_included)
        FileProblem.FOLDER_INTO_ITSELF -> stringResource(R.string.files_problem_into_itself)
        FileProblem.FOLDER_HAS_LEDGER_FILE -> stringResource(R.string.files_problem_folder_ledger)
        FileProblem.FOLDER_TOO_BIG -> stringResource(R.string.files_problem_folder_big)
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
            TonalButton(
                onClick = { emptying = true }, modifier = Modifier.padding(horizontal = 16.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.files_empty_trash))
            }
        }
        val list = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize().scrollbar(list), state = list) {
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
                        Button(
                            onClick = { actions.onRestore(item) },
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(stringResource(R.string.restore)) }
                        Button(
                            onClick = { actions.onDeleteForever(item) },
                            colors = destructiveButtonColors(),
                            shapes = ButtonDefaults.shapes(),
                        ) {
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

/** A Beancount file the ledger does not read, that is not a conflict copy: one the main file could include. */
private fun FolderRow.canInclude() = !entry.isFolder && !isMain && !readByLedger &&
    entry.name.endsWith(".beancount") && !entry.name.contains(".conflict-")

/** A search box over every text file of the ledger, with the matching lines; a tap opens the file at that line. */
@Composable
internal fun SearchResults(actions: FilesActions, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<SearchResult?>(null) }
    LaunchedEffect(query) {
        if (query.isBlank()) {
            result = null
            return@LaunchedEffect
        }
        delay(300)
        result = withContext(Dispatchers.IO) { actions.search(query) }
    }
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.files_search_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        val found = result
        when {
            found == null -> Unit
            found.hits.isEmpty() -> Text(
                stringResource(R.string.files_search_none),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                val list = rememberLazyListState()
                LazyColumn(Modifier.fillMaxSize().scrollbar(list), state = list) {
                    items(found.hits, key = { "${it.relativePath}:${it.line}" }) { hit ->
                        Column(
                            Modifier.fillMaxWidth()
                                .clickable(role = Role.Button) { actions.onOpenAt(hit.relativePath, hit.line) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                "${hit.relativePath}:${hit.line}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(hit.snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                        }
                        HorizontalDivider()
                    }
                    if (found.truncated) {
                        item {
                            Text(
                                stringResource(R.string.files_search_more),
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Name, date or size as a choice of one; reverse and folders first as boxes. */
@Composable
private fun SortMenu(open: Boolean, sort: FileSort, onSort: (FileSort) -> Unit, onDismiss: () -> Unit) {
    val keys = listOf(
        FileSort.Key.NAME to R.string.files_sort_name,
        FileSort.Key.DATE to R.string.files_sort_date,
        FileSort.Key.SIZE to R.string.files_sort_size,
    )
    DropdownMenuPopup(expanded = open, onDismissRequest = onDismiss) {
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 2)) {
            keys.forEachIndexed { at, (key, label) ->
                SortItem(stringResource(label), sort.key == key, radio = true, menuItemShape(at, keys.size)) {
                    onSort(sort.copy(key = key))
                }
            }
        }
        Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 2)) {
            val reverse = stringResource(R.string.files_sort_reverse)
            SortItem(reverse, sort.reverse, radio = false, menuItemShape(0, 2)) {
                onSort(sort.copy(reverse = !sort.reverse))
            }
            val folders = stringResource(R.string.files_sort_folders_first)
            SortItem(folders, sort.foldersFirst, radio = false, menuItemShape(1, 2)) {
                onSort(sort.copy(foldersFirst = !sort.foldersFirst))
            }
        }
    }
}

@Composable
private fun SortItem(text: String, on: Boolean, radio: Boolean, shape: Shape, onClick: () -> Unit) {
    DropdownMenuItem(
        onClick = onClick,
        text = { Text(text) },
        shape = shape,
        // The box or dot has no click of its own, so the row says what it is and whether it is on.
        modifier = Modifier.semantics(mergeDescendants = true) {
            if (radio) {
                role = Role.RadioButton
                selected = on
            } else {
                role = Role.Checkbox
                toggleableState = androidx.compose.ui.state.ToggleableState(on)
            }
        },
        leadingIcon = {
            if (radio) RadioButton(selected = on, onClick = null) else Checkbox(checked = on, onCheckedChange = null)
        },
    )
}
