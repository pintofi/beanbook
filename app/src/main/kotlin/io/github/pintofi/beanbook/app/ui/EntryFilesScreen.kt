package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import io.github.pintofi.beanbook.core.domain.ShareRuleSet

/**
 * Where entries are saved by default, per project.
 *
 * @property targets the files the ledger reads and the file the app would use for a kind without a setting;
 * its `selected` and `onSelect` are not used here.
 * @property defaults the saved choice for each kind (`TRANSACTION`, a `DirectiveKind` name, or `ACCOUNT`).
 * @property onSet saves the choice for a kind, or with null clears it.
 */
data class EntryFilesSettings(
    val targets: SaveTargets,
    val defaults: Map<String, String>,
    val onSet: (kind: String, path: String?) -> Unit,
    /** The rules that suggest an account for shared text, and how to replace them. */
    val shareRules: ShareRuleSet = ShareRuleSet(),
    val onShareRules: (ShareRuleSet) -> Unit = {},
    /** The layouts that read bank messages, and how to replace them. */
    val messageLayouts: List<io.github.pintofi.beanbook.core.domain.MessageLayout> = emptyList(),
    val onMessageLayouts: (List<io.github.pintofi.beanbook.core.domain.MessageLayout>) -> Unit = {},
    /** The ledger's accounts, offered when a rule's account is typed. */
    val accounts: List<String> = emptyList(),
    /** The currency a new layout starts with. */
    val currency: String = "",
    val layoutsEnabled: Boolean = true,
    val onLayoutsEnabled: (Boolean) -> Unit = {},
)

/** Every kind of entry that can be saved from the Add page, in the order the page offers them. */
private val KIND_LABELS = listOf(TRANSACTION_KIND to "Transaction") +
    DirectiveKind.entries.map { it.name to it.label } + (ACCOUNT_KIND to "Accounts (open and close)")

/** The settings page: one choice of file per kind of entry. */
@Composable
fun EntryFilesScreen(settings: EntryFilesSettings, modifier: Modifier = Modifier) {
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        FolioPage(modifier = Modifier.readableMeasureCentred()) {
            FolioNote(
                stringResource(R.string.entry_files_note, settings.targets.mainFile),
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
            ShareRulesSection(settings.shareRules, settings.accounts, settings.onShareRules)
            MessageLayoutsSection(
                settings.messageLayouts, settings.accounts, settings.currency,
                settings.layoutsEnabled, settings.onLayoutsEnabled, settings.onMessageLayouts,
            )
            io.github.pintofi.beanbook.app.capture.TextSendersSection()
            TemplatesSection()
        }
    }
}
