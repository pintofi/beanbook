package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.capture.CaptureNotice
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.CapturedEntry
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * Bank messages that a layout read, at the top of Home. One waiting shows with Add and Dismiss; several show a count
 * and Show all, which opens them in a full-screen list, so Home does not grow with them. Shown only when something
 * waits. Reads the app's own state, like the other Home notices, so Home gains no parameter.
 */
@Composable
internal fun CapturedEntriesHost() {
    val app = LocalContext.current.applicationContext as? BeancountApplication ?: return
    val items by app.captureInboxState.items.collectAsStateWithLifecycle()
    val projects by app.projectsState.projects.collectAsStateWithLifecycle()
    // Entries age out after a week, and a ledger may have been deleted since Home was last shown.
    LifecycleResumeEffect(Unit) {
        app.workScope.launch { app.captureInboxState.refresh() }
        onPauseOrDispose { }
    }
    val titles = if (projects.size > 1) projects.associate { it.id to it.title } else emptyMap()
    // Not reset when the list is empty: after the process is restored the list loads a moment later.
    var open by rememberSaveable { mutableStateOf(false) }
    // A notice tapped with several entries asks for the list; the flag is cleared either way.
    val listAsked by app.captureInboxState.listRequested.collectAsStateWithLifecycle()
    val peeked = io.github.pintofi.beanbook.app.LocalPeeked.current
    LaunchedEffect(listAsked, peeked) {
        if (listAsked && !peeked) {
            if (items.size > 1) open = true
            app.captureInboxState.listRequested.value = false
        }
    }
    val add: (CapturedEntry) -> Unit = { app.captureInboxState.requested.value = it }
    val dismiss: (CapturedEntry) -> Unit = { item ->
        app.workScope.launch {
            app.captureInboxState.remove(item.id)
            if (app.captureInboxState.items.value.isEmpty()) CaptureNotice.clear(app)
        }
    }
    CapturedEntriesCard(
        items = items,
        projectTitles = titles,
        onAdd = add,
        onDismiss = dismiss,
        onShowAll = { open = true },
    )
    if (open && items.isNotEmpty()) {
        CapturedEntriesPage(
            items = items,
            projectTitles = titles,
            onAdd = { open = false; add(it) },
            onDismiss = dismiss,
            onClose = { open = false },
        )
    }
}

private fun CapturedEntry.title() = payee ?: layoutName

private fun CapturedEntry.day() =
    date ?: Instant.ofEpochMilli(receivedAt).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
private fun CapturedEntry.detail() = stringResource(
    R.string.captured_row_detail, amount.toPlainString(), currency, reminderDate(day()),
)

/** One waiting entry: its name, amount and date, the ledger when there are several, and Add and Dismiss. */
@Composable
private fun CapturedEntryRow(
    item: CapturedEntry,
    projectTitle: String?,
    onAdd: (CapturedEntry) -> Unit,
    onDismiss: (CapturedEntry) -> Unit,
) {
    val name = item.title()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        Text(item.detail(), style = MaterialTheme.typography.bodyMedium)
        projectTitle?.let {
            Text(stringResource(R.string.captured_in_project, it), style = MaterialTheme.typography.bodySmall)
        }
        val add = stringResource(R.string.captured_add_description, name)
        val dismiss = stringResource(R.string.captured_dismiss_description, name)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onAdd(item) }, modifier = Modifier.semantics { contentDescription = add },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.captured_add))
            }
            TonalButton(
                onClick = { onDismiss(item) },
                modifier = Modifier.semantics { contentDescription = dismiss },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.captured_dismiss)) }
        }
    }
}

@Composable
internal fun CapturedEntriesCard(
    items: List<CapturedEntry>,
    projectTitles: Map<String, String>,
    onAdd: (CapturedEntry) -> Unit,
    onDismiss: (CapturedEntry) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Notice(NoticeTone.ATTENTION, modifier = modifier) {
        Text(
            stringResource(R.string.captured_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (items.size == 1) {
            val item = items.first()
            CapturedEntryRow(item, projectTitles[item.projectId], onAdd, onDismiss)
        } else {
            val newest = items.maxBy { it.receivedAt }
            Text(
                pluralStringResource(R.plurals.captured_count, items.size, items.size),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text("${newest.title()}: ${newest.detail()}", style = MaterialTheme.typography.bodyMedium)
            val showAll = stringResource(R.string.captured_show_all_description, items.size)
            Button(
                onClick = onShowAll, modifier = Modifier.semantics { contentDescription = showAll },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.captured_show_all))
            }
        }
    }
}

/**
 * Every waiting entry, newest first, on a page of its own. Add closes the page first, because the entry form takes
 * over the screen; Dismiss leaves it open, and the page closes itself when the last one is gone.
 */
@Composable
internal fun CapturedEntriesPage(
    items: List<CapturedEntry>,
    projectTitles: Map<String, String>,
    onAdd: (CapturedEntry) -> Unit,
    onDismiss: (CapturedEntry) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().clearFocusOnBlankTap(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.captured_heading),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.captured_page_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FolioGroup {
                        items.sortedByDescending { it.receivedAt }.forEach { item ->
                            item {
                                Column(modifier = Modifier.padding(Measure.indent)) {
                                    CapturedEntryRow(item, projectTitles[item.projectId], onAdd, onDismiss)
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                ) { TonalButton(
                    onClick = onClose,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.captured_close)) } }
            }
        }
    }
}
