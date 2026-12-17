package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.capture.CaptureNotice
import io.github.pintofi.beanbook.core.domain.CapturedEntry
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * Bank messages that a layout read, at the top of Home: one row each, with Add and Dismiss. Shown only when
 * something waits. Reads the app's own state, like the other Home notices, so Home gains no parameter.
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
    CapturedEntriesCard(
        items = items,
        projectTitles = titles,
        onAdd = { app.captureInboxState.requested.value = it },
        onDismiss = { item ->
            app.workScope.launch {
                app.captureInboxState.remove(item.id)
                if (app.captureInboxState.items.value.isEmpty()) CaptureNotice.clear(app)
            }
        },
    )
}

@Composable
internal fun CapturedEntriesCard(
    items: List<CapturedEntry>,
    projectTitles: Map<String, String>,
    onAdd: (CapturedEntry) -> Unit,
    onDismiss: (CapturedEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Notice(NoticeTone.ATTENTION, modifier = modifier) {
        Text(
            stringResource(R.string.captured_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        items.forEach { item ->
            val name = item.payee ?: item.layoutName
            val day = item.date ?: Instant.ofEpochMilli(item.receivedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(
                        R.string.captured_row_detail, item.amount.toPlainString(), item.currency, reminderDate(day),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                projectTitles[item.projectId]?.let {
                    Text(stringResource(R.string.captured_in_project, it), style = MaterialTheme.typography.bodySmall)
                }
                val add = stringResource(R.string.captured_add_description, name)
                val dismiss = stringResource(R.string.captured_dismiss_description, name)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onAdd(item) }, modifier = Modifier.semantics { contentDescription = add }) {
                        Text(stringResource(R.string.captured_add))
                    }
                    OutlinedButton(
                        onClick = { onDismiss(item) },
                        modifier = Modifier.semantics { contentDescription = dismiss },
                    ) { Text(stringResource(R.string.captured_dismiss)) }
                }
            }
        }
    }
}
