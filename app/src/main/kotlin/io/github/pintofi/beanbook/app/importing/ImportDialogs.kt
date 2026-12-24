package io.github.pintofi.beanbook.app.importing

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.MessageBox
import io.github.pintofi.beanbook.app.ui.NoticeKind
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.WorkingBanner
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.data.PreviewLine
import io.github.pintofi.beanbook.core.domain.LinkProblem
import io.github.pintofi.beanbook.core.domain.UnresolvedLink

/**
 * The steps of an import over the app: the system pickers, and the dialogs between them. Over the app, like
 * the other dialogs that do not belong to one screen, so the first-run screen and More start it the same way.
 */
@Composable
fun ImportHost(controller: ImportController, onImported: (String) -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        controller.fileChosen(it)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        controller.folderChosen(it)
    }
    LaunchedEffect(state) {
        when (val current = state) {
            ImportState.PickFile -> {
                controller.pickerOpened()
                filePicker.launch(arrayOf("*/*"))
            }
            is ImportState.PickFolder -> {
                controller.pickerOpened()
                folderPicker.launch(current.initial)
            }
            else -> Unit
        }
    }
    ImportDialogs(
        state = state,
        onChooseFolder = controller::chooseFolder,
        onImportAlone = controller::importAlone,
        onImport = { controller.confirm(onImported) },
        onCancel = controller::cancel,
    )
}

/** The dialogs for [state]; nothing for the steps that are a picker. */
@Composable
fun ImportDialogs(
    state: ImportState,
    onChooseFolder: () -> Unit,
    onImportAlone: () -> Unit,
    onImport: () -> Unit,
    onCancel: () -> Unit,
) {
    when (state) {
        // The same moving banner as the copy that follows, where a bare line of text looked stuck.
        is ImportState.Reading -> AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = {},
            text = { WorkingBanner("Reading ${state.name}…") },
            confirmButton = {},
        )
        is ImportState.NeedsFolder -> NeedsFolderDialog(state, onChooseFolder, onImportAlone, onCancel)
        is ImportState.Preview -> PreviewSheet(state, onImport, onCancel)
        is ImportState.Failed -> AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = onCancel,
            title = { Text(stringResource(R.string.not_imported)) },
            text = { MessageBox(state.message, kind = NoticeKind.ERROR) },
            confirmButton = { Button(
                onClick = onCancel,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.close)) } },
        )
        else -> Unit
    }
}

@Composable
private fun NeedsFolderDialog(
    state: ImportState.NeedsFolder,
    onChooseFolder: () -> Unit,
    onImportAlone: () -> Unit,
    onCancel: () -> Unit,
) {
    val title = stringResource(R.string.import_needs_folder_title, state.name)
    val importAlone = stringResource(R.string.import_alone_description, state.name)
    val chooseFolder = stringResource(R.string.choose_folder_description)
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.semantics { paneTitle = title },
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        state.written.take(WRITTEN_SHOWN).forEach {
                            Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                        val more = state.written.size - WRITTEN_SHOWN
                        if (more > 0) {
                            Text(
                                pluralStringResource(R.plurals.import_written_more, more, more),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Text(stringResource(R.string.import_needs_folder_body, state.name))
                if (state.up > 0) {
                    Text(pluralStringResource(R.plurals.import_needs_folder_up, state.up, state.up))
                }
                state.problem?.let { MessageBox(it, kind = NoticeKind.ERROR) }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(end = 4.dp)) {
                TonalButton(
                    onClick = onImportAlone,
                    modifier = Modifier.semantics { contentDescription = importAlone },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.on_its_own)) }
                Button(
                    onClick = onChooseFolder,
                    modifier = Modifier.semantics { contentDescription = chooseFolder },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.choose_folder)) }
            }
        },
        dismissButton = { TonalButton(
            onClick = onCancel,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Exactly the files that would come in, in a sheet: the list scrolls and the two answers stay in reach. Closing
 * the sheet any other way is Cancel, as it was for the dialog, so nothing is imported unless Import is pressed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewSheet(state: ImportState.Preview, onImport: () -> Unit, onCancel: () -> Unit) {
    val title = stringResource(R.string.import_preview_title, state.name)
    ModalBottomSheet(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = BeanbookShape.sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = Measure.gutter)
                .padding(bottom = Measure.gutter)
                .semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // One scroll for everything above the buttons, so at large text they are never pushed off the sheet.
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    pluralStringResource(
                        R.plurals.import_preview_summary, state.fileCount, state.fileCount, size(state.totalBytes),
                    ),
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) { state.lines.forEach { PreviewRow(it) } }
                }
                if (state.unresolved.isNotEmpty()) {
                    val shown = state.unresolved.take(UNRESOLVED_SHOWN).map(::describe)
                    val more = state.unresolved.size - UNRESOLVED_SHOWN
                    MessageBox(
                        "Not reachable, so not imported: " + shown.joinToString("; ") +
                            if (more > 0) "; and $more more" else "",
                        kind = NoticeKind.ERROR,
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TonalButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = onImport, modifier = Modifier.semantics { contentDescription = "Import these files" },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.import_label))
                }
            }
        }
    }
}

/** One line of the list: a folder in the heading weight, a file indented under it, the main file marked. */
@Composable
private fun PreviewRow(line: PreviewLine) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (12 + line.depth * 16).dp, end = 12.dp, top = 3.dp, bottom = 3.dp),
    ) {
        Icon(
            if (line.isFolder) Icons.Outlined.Folder else Icons.Outlined.Description,
            contentDescription = null,
            tint = if (line.isFolder || line.isMain) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            line.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (line.isFolder || line.isMain) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (line.isMain) {
            Surface(shape = MaterialTheme.shapes.small, color = scheme.primaryContainer) {
                Text(
                    stringResource(R.string.import_main_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

private const val WRITTEN_SHOWN = 8
private const val UNRESOLVED_SHOWN = 5

/** Where a link is written and what became of it, in the words of the file: nothing else is named. */
internal fun describe(link: UnresolvedLink): String {
    val where = if (link.line > 0) "${link.file}, line ${link.line}" else link.file
    val why = when (link.problem) {
        LinkProblem.NOT_FOUND -> "could not be found"
        LinkProblem.NO_MATCH -> "matched no file"
        LinkProblem.ABSOLUTE -> "is an absolute path, which is not followed"
        LinkProblem.OUTSIDE -> "is outside the folder you allowed"
        LinkProblem.NOT_TEXT -> "is not text"
        LinkProblem.CASE_COLLISION -> "has the same name as another linked file in a different case"
    }
    return "$where: ${link.text} $why"
}

private fun size(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "${bytes / 1000} KB"
    else -> "$bytes B"
}
