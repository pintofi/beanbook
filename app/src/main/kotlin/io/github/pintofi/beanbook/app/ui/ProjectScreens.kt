package io.github.pintofi.beanbook.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Output
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import io.github.pintofi.beanbook.core.data.ProjectRename
import io.github.pintofi.beanbook.core.data.ProjectSummary
import io.github.pintofi.beanbook.core.data.TrashedProject

/** The trash as the project list needs it: what is in it, and what can be done to it. */
class ProjectTrash(
    val items: List<TrashedProject> = emptyList(),
    val onRestore: (String) -> Unit = {},
    val onDeleteForever: (String) -> Unit = {},
    val onEmpty: () -> Unit = {},
)

/** The trash wired to [ProjectsState]; [onRestored] is told the id of a project that came back. */
fun io.github.pintofi.beanbook.app.engine.ProjectsState.trashUi(
    items: List<TrashedProject>,
    onRestored: (String) -> Unit = {},
) = ProjectTrash(
    items = items,
    onRestore = { folder -> restore(folder, onRestored) },
    onDeleteForever = { folder -> deleteForever(folder) },
    onEmpty = { emptyTrash() },
)

/**
 * The project list. Shows enough to recognise a ledger without opening it, and never waits
 * on the engine to draw.
 *
 * Folios, in the order a person needs them: the projects there are, a new
 * one, one brought in from elsewhere, and what can be done with the open one. "New project" has
 * a heading of its own: the field used to sit under "The open project" and read as part of it
 * (device audit 2026-10-10).
 */
@Composable
fun ProjectPickerScreen(
    projects: List<ProjectSummary>,
    activeId: String?,
    onOpen: (String) -> Unit,
    onCreateNew: (String) -> Unit,
    onOpenFolder: () -> Unit,
    onOpenArchive: () -> Unit,
    onExport: () -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRename: (String, String) -> Unit = { _, _ -> },
    busyMessage: String? = null,
    trash: ProjectTrash = ProjectTrash(),
) {
    var pendingDelete by remember { mutableStateOf<ProjectSummary?>(null) }
    var pendingRename by remember { mutableStateOf<ProjectSummary?>(null) }
    var newTitle by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        FolioPage(modifier = Modifier.readableMeasureCentred()) {
            busyMessage?.let { StatusLine(it, modifier = Modifier.padding(horizontal = Measure.indent)) }

            FolioHeading("Your ledgers")
            FolioGroup {
                projects.forEach { project ->
                    item {
                        val open = project.id == activeId
                        FolioRow(
                            title = project.title,
                            detail = if (open) "Open now · ${project.describe()}" else project.describe(),
                            icon = if (open) Icons.Filled.FolderOpen else Icons.Outlined.Folder,
                            tone = if (open) FolioTone.ACCENT else FolioTone.PLAIN,
                            onClick = { onOpen(project.id) },
                            describe = "Open ${project.title}, ${project.describe()}" +
                                if (open) ". This is the open ledger" else "",
                        ) {
                            // An icon, not a second text button of the same weight as the row's
                            // own action (audit): deleting is the rare choice, and it asks first.
                            IconButton(
                                onClick = { pendingRename = project },
                                modifier = Modifier.semantics {
                                    contentDescription = "Rename ${project.title}"
                                },
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { pendingDelete = project },
                                modifier = Modifier.semantics {
                                    contentDescription = "Delete ${project.title}"
                                },
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            FolioHeading("New ledger")
            FolioGroup {
                item {
                    FolioBody {
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            label = { Text(stringResource(R.string.name)) },
                            placeholder = { Text(stringResource(R.string.household)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { onCreateNew(newTitle); newTitle = "" },
                            enabled = newTitle.isNotBlank(),
                            modifier = Modifier.semantics { contentDescription = "Set up a new ledger" },
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(stringResource(R.string.set_it_up)) }
                    }
                }
            }
            FolioNote("A new ledger starts with a few short questions: currency, accounts and preferences.")

            FolioHeading("Bring one in")
            FolioGroup {
                item {
                    FolioRow(
                        title = stringResource(R.string.select_your_beancount_file),
                        detail = stringResource(R.string.import_row_detail),
                        icon = Icons.Outlined.DriveFolderUpload,
                        onClick = onOpenFolder,
                        opens = true,
                    )
                }
                item {
                    FolioRow(
                        title = stringResource(R.string.restore_a_backup_bcaz),
                        detail = "A Beanbook backup you made earlier",
                        icon = Icons.Outlined.FolderZip,
                        onClick = onOpenArchive,
                        opens = true,
                    )
                }
            }

            TrashSection(trash)

            if (activeId != null) {
                FolioHeading("The open ledger")
                FolioGroup {
                    item {
                        FolioRow(
                            title = stringResource(R.string.export_a_copy),
                            detail = "The ledger, everything it includes, and its documents, written " +
                                "into a folder you choose. A copy taken now; Mirror is the one that " +
                                "stays in step.",
                            icon = Icons.Outlined.Output,
                            onClick = onExport,
                            describe = "Export a copy of the open ledger to a folder",
                        )
                    }
                }
            }
        }
    }


    pendingRename?.let { project ->
        RenameDialog(
            project = project,
            onRename = { title ->
                onRename(project.id, title)
                pendingRename = null
            },
            onDismiss = { pendingRename = null },
        )
    }

    // Invariant 7: a destructive action names its exact scope, and this one is reversible —
    // the files move to the trash rather than being deleted.
    pendingDelete?.let { project ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            },
            title = { Text("Delete \"${project.title}\"?") },
            text = {
                Text(pluralStringResource(R.plurals.ledger_trash_body, project.fileCount, project.fileCount))
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        onDelete(project.id)
                        pendingDelete = null
                    },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text(stringResource(R.string.move_to_trash)) }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { pendingDelete = null },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.keep_it)) }
            },
        )
    }
}

/** Asks for a project's new name. The folder, the id and everything keyed by them stay as they are. */
@Composable
private fun RenameDialog(project: ProjectSummary, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var title by remember(project.id) { mutableStateOf(project.title) }
    val problem = ProjectRename.problemWith(title)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
        title = { Text("Rename \"${project.title}\"") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true,
                    isError = problem != null && title.isNotEmpty(),
                    supportingText = { problem?.takeIf { title.isNotEmpty() }?.let { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Writes the name as the title option in the ledger's main file. You can undo it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onRename(title) }, enabled = problem == null,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.rename)) }
        },
        dismissButton = { OutlinedButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * The mark, the name, and one sentence.
 *
 * The icon is rebuilt from its two layers rather than loaded, because `painterResource`
 * cannot take the `AdaptiveIconDrawable` that `@mipmap/ic_launcher` resolves to, and the
 * foreground is a 108dp drawable whose visible area is the central 72 — the same reason and
 * the same arithmetic as the About screen.
 */
@Composable
internal fun WelcomeHeader(mark: @Composable () -> Unit = { BeanbookMark(size = 72.dp) }) {
    // Left-aligned, like every other page in the app. Centred type is what a marketing
    // splash does; this is the first page of a ledger, and a ledger has a margin.
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Measure.gap),
    ) {
        // In the theme's colours, so the first thing the app shows is in the palette of
        // everything after it.
        mark()
        Text(stringResource(R.string.beanbook), style = MaterialTheme.typography.displaySmall)
        Text(
            stringResource(R.string.welcome_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * What the app does, before asking for anything: one line on what it runs, then what it is
 * good for. Each row is something the app provably does, so none of it is a claim a person
 * could later find untrue.
 *
 * No illustrations and no screenshots of itself. The audience keeps books in a text editor;
 * a carousel of stock imagery would be the wrong register.
 */
@Composable
internal fun WhatThisIs() {
    Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        Text(stringResource(R.string.welcome_subhead), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.welcome_lead),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // Facts hung off one rule, separated by hairlines: the same page the app uses for
    // everything it states, so the first screen already teaches the second.
    RuledColumn {
        Highlight(stringResource(R.string.welcome_glance), stringResource(R.string.welcome_glance_detail))
        LedgerHairline()
        Highlight(stringResource(R.string.welcome_work), stringResource(R.string.welcome_work_detail))
        LedgerHairline()
        Highlight(stringResource(R.string.welcome_text), stringResource(R.string.welcome_text_detail))
        LedgerHairline()
        Highlight(stringResource(R.string.welcome_documents), stringResource(R.string.welcome_documents_detail))
        LedgerHairline()
        Highlight(stringResource(R.string.welcome_fava), stringResource(R.string.welcome_fava_detail))
        LedgerHairline()
        Highlight(stringResource(R.string.welcome_servers), stringResource(R.string.welcome_servers_detail))
    }
}

/** One capability: a claim, and the detail under it. */
@Composable
internal fun Highlight(title: String, detail: String) {
    Column(
        verticalArrangement = Arrangement.spacedBy(Measure.tight),
        // One description for the pair. Read separately a screen reader announces a heading
        // and then an orphaned sentence.
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Measure.gap)
            .semantics(mergeDescendants = true) { contentDescription = "$title. $detail" },
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun describeBytes(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "${bytes / 1000} KB"
    else -> "$bytes B"
}

private fun trashedOn(millis: Long): String =
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

/**
 * Deleted projects: put one back, delete one for good, or empty the lot. Shown on the project
 * list and, when there are no projects at all, on the Add a ledger page, so that deleting the
 * only project is never a one-way door. Draws nothing when the trash is empty.
 */
@Composable
internal fun TrashSection(trash: ProjectTrash) {
    var pendingForever by remember { mutableStateOf<TrashedProject?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }

    if (trash.items.isNotEmpty()) {
        val total = trash.items.sumOf { it.totalBytes }
        FolioHeading("Trash")
        FolioGroup {
            trash.items.forEach { item ->
                item {
                    FolioRow(
                        title = item.title,
                        // A no-break space before the unit: when the line has to wrap, "799 B" moves down whole.
                        detail = "Deleted ${trashedOn(item.trashedAt)} · ${item.describe()}"
                            .replace(Regex(" (B|KB|MB)$"), "\u00a0$1"),
                        icon = Icons.Outlined.Folder,
                        onClick = { trash.onRestore(item.folder) },
                        describe = "Restore ${item.title}, ${item.describe()}",
                    ) {
                        IconButton(
                            onClick = { pendingForever = item },
                            modifier = Modifier.semantics {
                                contentDescription = "Delete ${item.title} for good"
                            },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            item {
                FolioRow(
                    title = stringResource(R.string.empty_the_trash),
                    detail = "${trash.items.size} ledger${if (trash.items.size == 1) "" else "s"}, " +
                        "${describeBytes(total)}, deleted for good",
                    icon = Icons.Outlined.Delete,
                    tone = FolioTone.PLAIN,
                    onClick = { confirmEmpty = true },
                    describe = "Empty the trash, ${trash.items.size} ledgers, ${describeBytes(total)}",
                )
            }
        }
        FolioNote(
            "Tap a deleted ledger to put it back. Anything you exported from it is " +
                "not in here and is not affected.",
        )
    }

    pendingForever?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingForever = null },
            title = { Text("Delete \"${item.title}\" for good?") },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.ledger_delete_body,
                        item.fileCount,
                        item.fileCount,
                        describeBytes(item.totalBytes),
                    ),
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = { trash.onDeleteForever(item.folder); pendingForever = null },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text(stringResource(R.string.delete_for_good)) }
            },
            dismissButton = { OutlinedButton(
                onClick = { pendingForever = null },
                shapes = ButtonDefaults.shapes(),
            ) { Text(
                stringResource(R.string.keep_it),
            ) } },
        )
    }

    if (confirmEmpty) {
        val names = trash.items.joinToString(", ") { "\"${it.title}\"" }
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text(stringResource(R.string.empty_the_trash_2)) },
            text = {
                val files = trash.items.sumOf { it.fileCount }
                Text(
                    pluralStringResource(
                        R.plurals.trash_empty_body,
                        files,
                        names,
                        files,
                        describeBytes(trash.items.sumOf { it.totalBytes }),
                    ),
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = { trash.onEmpty(); confirmEmpty = false },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text(stringResource(R.string.empty_the_trash)) }
            },
            dismissButton = { OutlinedButton(
                onClick = { confirmEmpty = false },
                shapes = ButtonDefaults.shapes(),
            ) { Text(
                stringResource(R.string.keep_them),
            ) } },
        )
    }
}
