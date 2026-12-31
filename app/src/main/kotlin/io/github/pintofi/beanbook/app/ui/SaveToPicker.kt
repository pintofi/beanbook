package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.NewLedgerFile

/**
 * Where an entry can be written, for the entry forms.
 *
 * Every path is relative to the folder of the main file, which is how an `include` line names a file, and
 * nothing is assumed about what the files are called.
 *
 * @property files the files the ledger reads now, the main file among them.
 * @property selected the person's choice, or null for what the app would do anyway. A path that is not in
 * [files] is a new file, which is written once an `include` for it has been approved.
 * @property defaultFor the file used when nothing is chosen, for the kind of entry (`TRANSACTION`, or a
 * `DirectiveKind` name).
 * @property mainFile the main file's name, for the words about the `include` line.
 */
data class SaveTargets(
    val files: List<String>,
    val selected: String?,
    val defaultFor: (String) -> String?,
    val mainFile: String,
    val onSelect: (String?) -> Unit,
)

/** The kind name the transaction form asks [SaveTargets.defaultFor] about. */
const val TRANSACTION_KIND = "TRANSACTION"

/** The kind name for `open` and `close`, which the Add page does not offer but the settings page does. */
const val ACCOUNT_KIND = "ACCOUNT"

/** "Save to", with the files the ledger reads, the app's own choice, and a new file. */
@Composable
fun SaveToPicker(targets: SaveTargets, kind: String, modifier: Modifier = Modifier, label: String = "Save to") {
    var open by remember { mutableStateOf(false) }
    val default = targets.defaultFor(kind)
    val current = targets.selected
    val shown = if (current != null) {
        if (current in targets.files) current else "$current (new file)"
    } else {
        "Default" + (default?.let { " · $it" }.orEmpty())
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        TonalButton(
            onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shapes = ButtonDefaults.shapes(),
        ) {
            Text(shown, style = LedgerType.source, maxLines = 2)
        }
        SaveToMenu(targets, kind, open, onDismiss = { open = false })
    }
}

/** The files to choose from, under whichever control opened it, and the dialog that names a new one. */
@Composable
fun SaveToMenu(targets: SaveTargets, kind: String, open: Boolean, onDismiss: () -> Unit) {
    var naming by rememberSaveable { mutableStateOf(false) }
    val default = targets.defaultFor(kind)
    DropdownMenuPopup(
        expanded = open,
        onDismissRequest = onDismiss,
        // A scroll clips at its ends, so the groups' shadows need room inside it.
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
    ) {
        val count = targets.files.size + 1
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 2)) {
            SelectableDropdownMenuItem(
                selected = targets.selected == null,
                onClick = { onDismiss(); targets.onSelect(null) },
                text = { Text("Default" + (default?.let { " · $it" }.orEmpty())) },
                shapes = MenuDefaults.itemShape(0, count),
                colors = menuChoiceColours(),
            )
            targets.files.forEachIndexed { index, file ->
                SelectableDropdownMenuItem(
                    selected = targets.selected == file,
                    onClick = { onDismiss(); targets.onSelect(file) },
                    text = { Text(file) },
                    shapes = MenuDefaults.itemShape(index + 1, count),
                colors = menuChoiceColours(),
                )
            }
        }
        Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 2)) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.new_file)) },
                onClick = { onDismiss(); naming = true },
                shape = MenuDefaults.standaloneItemShape,
            )
        }
    }
    if (naming) {
        NewFileDialog(targets, onDismiss = { naming = false }) { path ->
            naming = false
            targets.onSelect(path)
        }
    }
}

@Composable
private fun NewFileDialog(targets: SaveTargets, onDismiss: () -> Unit, onChosen: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val result = NewLedgerFile.check(name, targets.files)
    val problem = (result as? NewLedgerFile.Result.Problem)?.message?.takeIf { name.isNotBlank() }
    AlertDialog(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_to_a_new_file)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.file_name)) },
                    supportingText = {
                        Text(problem ?: "Relative to the folder of ${targets.mainFile}")
                    },
                    isError = problem != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.hint_new_file)) },
                )
                val path = (result as? NewLedgerFile.Result.Ok)?.path ?: "that file"
                Text(
                    "The entry is written there. Beanbook will add this line to ${targets.mainFile}, " +
                        "and asks you before it does:",
                )
                Text("include \"$path\"", style = LedgerType.source)
            }
        },
        confirmButton = {
            Button(
                onClick = { (result as? NewLedgerFile.Result.Ok)?.let { onChosen(it.path) } },
                enabled = result is NewLedgerFile.Result.Ok,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.use_this_file)) }
        },
        dismissButton = { TonalButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun SaveTargetLine(targets: SaveTargets, kind: String) {
    val file = targets.selected ?: targets.defaultFor(kind) ?: return
    Text(
        stringResource(R.string.saves_to_file, file),
        modifier = Modifier.padding(bottom = Measure.snug),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis,
    )
}

/** Save, split where there is a choice of file: the second half picks where the entry is written. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SaveSplitButton(
    save: () -> Unit,
    enabled: Boolean,
    targets: SaveTargets?,
    kind: String,
    busy: Boolean,
    label: @Composable () -> Unit,
) {
    if (targets == null) {
        Button(
            onClick = save,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shapes = ButtonDefaults.shapes(),
        ) { label() }
        return
    }
    var choosing by remember { mutableStateOf(false) }
    val choose = stringResource(R.string.choose_save_file)
    SplitButtonLayout(
        modifier = Modifier.fillMaxWidth(),
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = save,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { label() }
        },
        trailingButton = {
            Box {
                SplitButtonDefaults.TrailingButton(
                    checked = choosing,
                    onCheckedChange = { choosing = it },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 52.dp).semantics { contentDescription = choose },
                ) { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) }
                SaveToMenu(targets, kind, choosing, onDismiss = { choosing = false })
            }
        },
    )
}
