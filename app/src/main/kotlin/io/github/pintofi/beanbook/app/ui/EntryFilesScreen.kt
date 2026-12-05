package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred

/**
 * Where entries are saved by default, per project.
 *
 * @property targets the files the ledger reads and the file the app would use for a kind without a setting;
 * its `selected` and `onSelect` are not used here.
 * @property defaults the saved choice for each kind (`TRANSACTION`, or a `DirectiveKind` name).
 * @property onSet saves the choice for a kind, or with null clears it.
 */
data class EntryFilesSettings(
    val targets: SaveTargets,
    val defaults: Map<String, String>,
    val onSet: (kind: String, path: String?) -> Unit,
)

/** Every kind of entry that can be saved from the Add page, in the order the page offers them. */
private val KIND_LABELS = listOf(TRANSACTION_KIND to "Transaction") +
    DirectiveKind.entries.map { it.name to it.label }

/** The settings page: one choice of file per kind of entry. */
@Composable
fun EntryFilesScreen(settings: EntryFilesSettings, modifier: Modifier = Modifier) {
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        FolioPage(modifier = Modifier.readableMeasureCentred()) {
            FolioNote(
                "Choose the file each kind of entry is saved to. Any file your ledger reads works, whatever it " +
                    "is called, and the Add page can still pick another file for one entry. A file your ledger " +
                    "does not read yet is included from ${settings.targets.mainFile} the first time you save to " +
                    "it, after you have seen the line.",
            )
            FolioHeading("Save each kind to")
            FolioGroup {
                KIND_LABELS.forEach { (kind, label) ->
                    item {
                        FolioBody {
                            SaveToPicker(
                                targets = settings.targets.copy(
                                    selected = settings.defaults[kind],
                                    onSelect = { settings.onSet(kind, it) },
                                ),
                                kind = kind,
                                label = label,
                            )
                        }
                    }
                }
            }
        }
    }
}
