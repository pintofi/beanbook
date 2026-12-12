package io.github.pintofi.beanbook.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.EntryTemplate

/**
 * Every template of the open project, with its reminder, rename and delete: the management the entry form's list
 * also has, here for when you are not making an entry. Reads and writes the same state as the form, so a change in
 * one place shows in the other.
 */
@Composable
internal fun TemplatesSection() {
    val app = LocalContext.current.applicationContext as? BeancountApplication ?: return
    val templates by app.templatesState.templates.collectAsStateWithLifecycle()
    TemplatesSectionContent(templates, onSave = app.templatesState::save, onDelete = app.templatesState::delete)
}

@Composable
internal fun TemplatesSectionContent(
    templates: List<EntryTemplate>,
    onSave: (EntryTemplate) -> Unit,
    onDelete: (String) -> Unit,
) {
    val editing = remember { TemplateEditing() }
    val ordered = remember(templates) { templates.sortedBy { it.name.lowercase() } }
    FolioHeading(stringResource(R.string.templates_heading))
    FolioNote(stringResource(R.string.templates_note))
    if (ordered.isEmpty()) {
        FolioNote(stringResource(R.string.templates_none))
    } else {
        FolioGroup {
            ordered.forEach { template ->
                item {
                    FolioRow(
                        title = template.name,
                        detail = templateDetail(template, " · "),
                        trailing = { TemplateActionButtons(template, editing) },
                    )
                }
            }
        }
    }
    TemplateEditingDialogs(editing, ordered, onSave, onDelete)
}
