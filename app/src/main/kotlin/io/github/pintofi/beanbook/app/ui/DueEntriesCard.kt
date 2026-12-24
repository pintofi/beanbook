package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.reminders.ReminderEntry
import io.github.pintofi.beanbook.core.data.DueReminder
import kotlinx.coroutines.launch

/**
 * Entries that are due, at the top of Home: one row per template, with its oldest missed day. Shown only when
 * something is due. Reads the app's own state, like the other Home notices, so Home gains no parameter.
 */
@Composable
internal fun DueEntriesHost() {
    val app = LocalContext.current.applicationContext as? BeancountApplication ?: return
    val due by app.remindersState.due.collectAsStateWithLifecycle()
    val templates by app.templatesState.templates.collectAsStateWithLifecycle()
    val projects by app.projectsState.projects.collectAsStateWithLifecycle()
    // A day may have passed since Home was last shown, and a template may have just been given a reminder.
    LifecycleResumeEffect(templates) {
        app.remindersState.refresh()
        onPauseOrDispose { }
    }
    // A notice for entries that are all handled now has nothing left to open. Only when the list empties, not
    // before it has loaded, or opening Home would take away a notice that has just been posted.
    var hadDue by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(due.isEmpty()) {
        if (due.isEmpty() && hadDue) io.github.pintofi.beanbook.app.reminders.ReminderNotice.clear(app)
        hadDue = due.isNotEmpty()
    }
    val titles = if (projects.size > 1) projects.associate { it.id to it.title } else emptyMap()
    DueEntriesCard(
        due = due,
        projectTitles = titles,
        onEnter = { app.remindersState.requested.value = ReminderEntry(it.projectId, it.template, it.dates.first()) },
        onMarkDone = { reminder, all -> app.workScope.launch { app.remindersState.markDone(reminder, all) } },
    )
}

@Composable
internal fun DueEntriesCard(
    due: List<DueReminder>,
    projectTitles: Map<String, String>,
    onEnter: (DueReminder) -> Unit,
    onMarkDone: (DueReminder, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (due.isEmpty()) return
    var asking by remember { mutableStateOf<DueReminder?>(null) }
    Notice(NoticeTone.ATTENTION, modifier = modifier) {
        Text(
            stringResource(R.string.due_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        due.forEach { reminder ->
            val name = reminder.template.name
            val date = reminderDate(reminder.dates.first())
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.due_row_date, date), style = MaterialTheme.typography.bodyMedium)
                if (reminder.dates.size > 1) {
                    Text(
                        pluralStringResource(R.plurals.due_more, reminder.dates.size - 1, reminder.dates.size - 1),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                projectTitles[reminder.projectId]?.let {
                    Text(stringResource(R.string.due_in_project, it), style = MaterialTheme.typography.bodySmall)
                }
                val enter = stringResource(R.string.due_enter_description, name, date)
                val done = stringResource(R.string.due_mark_description, name, date)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onEnter(reminder) },
                        modifier = Modifier.semantics { contentDescription = enter },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.due_enter)) }
                    TonalButton(
                        onClick = { if (reminder.dates.size > 1) asking = reminder else onMarkDone(reminder, false) },
                        modifier = Modifier.semantics { contentDescription = done },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.due_mark_done)) }
                }
            }
        }
    }
    asking?.let { reminder ->
        AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = { asking = null },
            title = { Text(stringResource(R.string.due_mark_title, reminder.template.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.due_mark_body))
                    TonalButton(onClick = {
                        onMarkDone(reminder, true)
                        asking = null
                    },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(pluralStringResource(R.plurals.due_mark_all, reminder.dates.size, reminder.dates.size))
                    }
                    TonalButton(
                        onClick = { asking = null },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.cancel)) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onMarkDone(reminder, false)
                    asking = null
                },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.due_mark_this))
                }
            },
        )
    }
}
