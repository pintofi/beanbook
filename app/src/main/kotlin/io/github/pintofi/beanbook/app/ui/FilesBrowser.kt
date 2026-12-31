package io.github.pintofi.beanbook.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.data.FolderEntry

/** Whether a file is in the mirror folder: sent already, waiting to be, or never sent by design. */
enum class MirrorBadge { MIRRORED, NOT_YET, NEVER }

/** One row of the browser: the entry and what is known about it. */
data class FolderRow(
    val entry: FolderEntry,
    val isMain: Boolean = false,
    val readByLedger: Boolean = false,
    /** Null when mirroring is off, or for a folder. */
    val mirror: MirrorBadge? = null,
)

/** One folder of the ledger's folder, by its path from the top (empty for the top). */
data class FolderView(val path: String, val rows: List<FolderRow>, val gone: Boolean = false)

/** Why a file is shown as details and not opened. */
enum class DetailsReason { NOT_TEXT, TOO_BIG, GONE }

/** The folder list: where you are, the rows, and a way up. */
@Composable
internal fun FolderBrowser(
    folder: FolderView?,
    onShowFolder: (String) -> Unit,
    onOpen: (FolderEntry) -> Unit,
    modifier: Modifier = Modifier,
    actions: FilesActions? = null,
    onOpenTrash: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    header: @Composable () -> Unit = {},
) {
    Column(modifier.fillMaxSize()) {
        header()
        if (actions != null) {
            FilesToolbar(actions, onOpenTrash, onOpenSearch)
            FileProblemDialog(actions.problem, actions.onClearProblem)
        }
        Breadcrumb(folder?.path.orEmpty(), onShowFolder)
        HorizontalDivider()
        if (folder != null && folder.rows.isEmpty()) {
            Text(
                stringResource(R.string.files_empty_folder),
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Box(Modifier.fillMaxSize()) {
            val list = rememberLazyListState()
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().scrollbar(list),
                contentPadding = PaddingValues(bottom = Measure.actionClearance),
            ) {
                items(folder?.rows.orEmpty(), key = { it.entry.relativePath }) { row ->
                    BrowserRow(row, onShowFolder, onOpen, actions)
                    HorizontalDivider()
                }
            }
            if (actions != null) {
                var arrived by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { arrived = true }
                LedgerAction(visible = arrived, modifier = Modifier.align(Alignment.BottomEnd)) {
                    Box(Modifier.keepClearOfUndoBar()) { NewInFolderMenu(folder?.path.orEmpty(), actions) }
                }
            }
        }
    }
}

/** "Ledger folder › files › prices", each step but the last a way back to it. */
@Composable
private fun Breadcrumb(path: String, onShowFolder: (String) -> Unit) {
    val steps = if (path.isEmpty()) emptyList() else path.split('/')
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val top = stringResource(R.string.files_top)
        Step(top, current = steps.isEmpty(), to = "", onShowFolder)
        steps.forEachIndexed { index, name ->
            Text(stringResource(R.string.files_path_separator), style = MaterialTheme.typography.bodyMedium)
            Step(name, current = index == steps.lastIndex, to = steps.take(index + 1).joinToString("/"), onShowFolder)
        }
    }
}

@Composable
private fun Step(name: String, current: Boolean, to: String, onShowFolder: (String) -> Unit) {
    val go = stringResource(R.string.files_go_to, name)
    val words: @Composable () -> Unit = {
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
    if (current) {
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) { words() }
    } else {
        // Surface pads a clickable chip to the 48dp target and gives it no role of its own.
        Surface(
            onClick = { onShowFolder(to) },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.semantics {
                role = Role.Button
                contentDescription = go
            },
        ) { words() }
    }
}

@Composable
private fun BrowserRow(
    row: FolderRow,
    onShowFolder: (String) -> Unit,
    onOpen: (FolderEntry) -> Unit,
    actions: FilesActions?,
) {
    val entry = row.entry
    val label = stringResource(
        if (entry.isFolder) R.string.files_open_folder else R.string.files_open_file,
        entry.name,
    )
    val spoken = stringResource(R.string.files_row_description, label, details(row))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button) { if (entry.isFolder) onShowFolder(entry.relativePath) else onOpen(entry) }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            if (entry.isFolder) Icons.Filled.Folder else Icons.Filled.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            Text(entry.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                details(row),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (actions != null && !row.isMain) RowMenu(row, actions)
    }
}

/** "12 KB · Changed 14 Dec, 11:41 · Main file · Mirrored": what a row says under its name. */
@Composable
private fun details(row: FolderRow): String {
    val context = LocalContext.current
    val entry = row.entry
    val badges = listOfNotNull(
        stringResource(R.string.files_badge_main).takeIf { row.isMain },
        stringResource(R.string.files_badge_read).takeIf { row.readByLedger && !row.isMain },
        when (row.mirror) {
            MirrorBadge.MIRRORED -> stringResource(R.string.files_badge_mirrored)
            MirrorBadge.NOT_YET -> stringResource(R.string.files_badge_not_yet)
            MirrorBadge.NEVER -> stringResource(R.string.files_badge_never)
            null -> null
        },
    )
    val changed = stringResource(R.string.files_changed, changedAt(context, entry.modifiedEpochMs))
    val size = if (entry.isFolder) null else fileSize(entry.sizeBytes)
    return (listOfNotNull(size, changed) + badges).joinToString(" · ")
}

private fun changedAt(context: android.content.Context, epochMs: Long): String =
    DateUtils.formatDateTime(
        context,
        epochMs,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
    )

/** A file that is not opened for editing: what it is, and why. */
@Composable
internal fun FileDetails(state: EditorState.Details, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(state.entry.name, style = MaterialTheme.typography.titleMedium)
        Text(state.entry.relativePath, style = MaterialTheme.typography.bodySmall)
        if (state.reason != DetailsReason.GONE) {
            Text(
                stringResource(
                    R.string.files_size_and_changed,
                    fileSize(state.entry.sizeBytes),
                    changedAt(context, state.entry.modifiedEpochMs),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        MessageBox(
            stringResource(
                when (state.reason) {
                    DetailsReason.NOT_TEXT -> R.string.files_not_text
                    DetailsReason.TOO_BIG -> R.string.files_too_big
                    DetailsReason.GONE -> R.string.files_gone
                },
            ),
            kind = NoticeKind.INFO,
        )
        TonalButton(
            onClick = onClose,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.files_back_to_list)) }
    }
}

/** File types the document viewer shows: a PDF, or a picture Android can decode. */
internal fun isViewable(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in setOf("pdf", "jpg", "jpeg", "png", "webp")

/** The details of a file that is not edited as text, with the document viewer over it for a PDF or a picture. */
@Composable
internal fun FileDetailsOrViewer(
    state: EditorState.Details,
    onClose: () -> Unit,
    actions: FilesActions?,
    modifier: Modifier = Modifier,
) {
    FileDetails(state, onClose, modifier)
    if (actions != null && state.reason != DetailsReason.GONE && isViewable(state.entry.name)) {
        DocumentViewer(
            file = actions.fileFor(state.entry.relativePath),
            onShare = { actions.onShare(FolderRow(state.entry)) },
            onDismiss = onClose,
        )
    }
}
