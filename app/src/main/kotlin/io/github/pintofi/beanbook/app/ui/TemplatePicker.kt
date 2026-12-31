package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.EntryTemplate
import io.github.pintofi.beanbook.core.domain.Reminders
import kotlinx.coroutines.launch

/** The list gets a search box once it is longer than this. */
internal const val TEMPLATES_SEARCHABLE_FROM = 8

/**
 * The templates saved with Save as template, as the entry form offers them.
 *
 * One button opens an alphabetical list, whether there is one template or many, with a search box
 * once it is long. A row of buttons pushed the form down the screen (or off the side of it) at large
 * text and made a screen reader pass every one before the first field, and gave no way to rename or
 * delete a template. In the list each template can be chosen, renamed or deleted. Choosing one fills
 * the form and stops there; the entry is still previewed and checked like any other.
 */
@Composable
internal fun TemplatePicker(
    templates: List<EntryTemplate>,
    onApply: (EntryTemplate) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSave: (EntryTemplate) -> Unit = {},
) {
    if (templates.isEmpty()) return
    val ordered = remember(templates) { templates.sortedBy { it.name.lowercase() } }
    var open by rememberSaveable { mutableStateOf(false) }
    TonalButton(
        onClick = { open = true },
        modifier = modifier.semantics {
            contentDescription = "Templates, ${ordered.size} saved. Choose, rename or delete one"
        },
        shapes = ButtonDefaults.shapes(),
    ) { Text("Templates (${ordered.size})") }
    if (open) {
        TemplateSheet(
            templates = ordered,
            onChoose = {
                open = false
                onApply(it)
            },
            onSave = onSave,
            onDelete = onDelete,
            onClose = { open = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateSheet(
    templates: List<EntryTemplate>,
    onChoose: (EntryTemplate) -> Unit,
    onSave: (EntryTemplate) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit,
) {
    val sheet = rememberFullSheetState()
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    val editing = remember { TemplateEditing() }
    val shown = remember(templates, query) {
        val words = query.trim().split(' ').filter { it.isNotBlank() }
        templates.filter { template -> words.all { template.searchText().contains(it, ignoreCase = true) } }
    }
    ModalBottomSheet(modifier = Modifier.clearFocusOnBlankTap(), onDismissRequest = onClose, sheetState = sheet) {
        Column(modifier = Modifier.padding(horizontal = Measure.gutter)) {
            Text(
                "Templates",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            if (templates.size > TEMPLATES_SEARCHABLE_FROM) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_templates)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Measure.snug)
                        .semantics { contentDescription = "Search the saved templates" },
                )
            }
            if (shown.isEmpty()) {
                Text("No template matches \"${query.trim()}\".", modifier = Modifier.padding(vertical = Measure.indent))
            }
            val start = "Start the entry from this template"
            val list = rememberLazyListState()
            LazyColumn(
                state = list,
                modifier = Modifier.heightIn(max = 480.dp).scrollbar(list),
                verticalArrangement = Arrangement.spacedBy(Measure.seam),
            ) {
                itemsIndexed(shown, key = { _, template -> template.name }) { index, template ->
                    FolioSlip(index, shown.size) {
                        FolioRow(
                            title = template.name,
                            detail = templateDetail(template, "\n"),
                            modifier = Modifier.semantics { onClick(label = start, action = null) },
                            onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onChoose(template) } },
                            trailing = { TemplateActionButtons(template, editing) },
                        )
                    }
                }
            }
        }
    }
    TemplateEditingDialogs(editing, templates, onSave, onDelete)
}

/** What tells two templates apart besides their name: who is paid and the first account. */
private fun EntryTemplate.hint(): String? =
    listOfNotNull(payee?.takeIf { it.isNotBlank() }, postings.firstOrNull()?.account)
        .joinToString(" · ").ifBlank { null }

private fun EntryTemplate.searchText(): String = listOfNotNull(name, payee, narration, hint()).joinToString(" ")

/** Asks for a new name for one template, and refuses a blank name or one another template has. */
@Composable
private fun RenameTemplateDialog(
    template: EntryTemplate,
    taken: List<String>,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(template.name) { mutableStateOf(template.name) }
    val trimmed = name.trim()
    val clash = taken.any { it.equals(trimmed, ignoreCase = true) && !it.equals(template.name, ignoreCase = true) }
    AlertDialog(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onDismiss,
        title = { Text("Rename the template ${template.name}") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.template_name)) },
                singleLine = true,
                isError = clash,
                supportingText = if (clash) {
                    { Text(stringResource(R.string.another_template_already_has_this_name)) }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.hint_template_name)) },
            )
        },
        confirmButton = {
            Button(
                onClick = { onRename(trimmed) }, enabled = trimmed.isNotEmpty() && !clash,
                shapes = ButtonDefaults.shapes(),
            ) { Text(
                stringResource(R.string.rename),
            ) }
        },
        dismissButton = { TonalButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Which template each dialog is open for, shared by the form's list and the Entry files page. */
internal class TemplateEditing {
    var reminding by mutableStateOf<EntryTemplate?>(null)
    var renaming by mutableStateOf<EntryTemplate?>(null)
    var deleting by mutableStateOf<EntryTemplate?>(null)
}

/** What a template row says besides its name: who is paid, the first account, and its reminder. */
@Composable
internal fun templateDetail(template: EntryTemplate, separator: String): String? {
    val reminder = template.repeat?.let {
        stringResource(R.string.reminder_row, everyWords(it.unit, it.every), reminderDate(Reminders.next(it)))
    }
    return listOfNotNull(template.hint(), reminder).joinToString(separator).ifBlank { null }
}

/** The reminder, rename and delete buttons of one template; each opens its dialog in [editing]. */
@Composable
internal fun TemplateActionButtons(template: EntryTemplate, editing: TemplateEditing) {
    Row {
        val every = template.repeat?.let { everyWords(it.unit, it.every) }
        val bell = if (every != null) {
            stringResource(R.string.reminder_change_for, template.name, every)
        } else {
            stringResource(R.string.reminder_set_for, template.name)
        }
        IconButton(
            onClick = { editing.reminding = template },
            modifier = Modifier.semantics { contentDescription = bell },
            shapes = IconButtonDefaults.shapes(),
        ) {
            val icon = if (every == null) Icons.Outlined.NotificationAdd else Icons.Filled.NotificationsActive
            Icon(icon, contentDescription = null)
        }
        val rename = "Rename the template ${template.name}"
        IconButton(
            onClick = { editing.renaming = template },
            modifier = Modifier.semantics { contentDescription = rename },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.Edit, contentDescription = null) }
        val describe = "Delete the template ${template.name}"
        androidx.compose.material3.FilledIconButton(colors = destructiveIconButtonColors(),
            onClick = { editing.deleting = template },
            modifier = Modifier.semantics { contentDescription = describe },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.Delete, contentDescription = null) }
    }
}

/** The dialogs the buttons above open. [onSave] and [onDelete] write the templates; this holds no copy of them. */
@Composable
internal fun TemplateEditingDialogs(
    editing: TemplateEditing,
    templates: List<EntryTemplate>,
    onSave: (EntryTemplate) -> Unit,
    onDelete: (String) -> Unit,
) {
    editing.renaming?.let { template ->
        RenameTemplateDialog(
            template = template,
            taken = templates.map { it.name },
            onRename = { name ->
                onSave(template.copy(name = name))
                // A name that differs only in case is the same template to the store, so the save
                // above has already replaced it; deleting "the old name" would delete the new one.
                if (!name.equals(template.name, ignoreCase = true)) onDelete(template.name)
                editing.renaming = null
            },
            onDismiss = { editing.renaming = null },
        )
    }
    editing.reminding?.let { template ->
        RepeatDialog(
            templateName = template.name,
            existing = template.repeat,
            onSave = { repeat ->
                onSave(template.copy(repeat = repeat))
                editing.reminding = null
            },
            onDismiss = { editing.reminding = null },
        )
    }
    editing.deleting?.let { template ->
        AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = { editing.deleting = null },
            title = { Text("Delete the template ${template.name}?") },
            text = {
                val note = stringResource(R.string.entries_you_have_already_saved_are_not_c)
                Text(if (template.repeat == null) note else "$note ${stringResource(R.string.reminder_delete_note)}")
            },
            confirmButton = {
                Button(colors = destructiveButtonColors(), onClick = {
                    onDelete(template.name)
                    editing.deleting = null
                },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = { TonalButton(
                onClick = { editing.deleting = null },
                shapes = ButtonDefaults.shapes(),
            ) { Text(
                stringResource(R.string.keep_it),
            ) } },
        )
    }
}
