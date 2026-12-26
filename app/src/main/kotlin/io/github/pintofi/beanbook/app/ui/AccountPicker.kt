package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.AccountBalance
import io.github.pintofi.beanbook.core.domain.AccountNames
import io.github.pintofi.beanbook.core.domain.AccountNode
import io.github.pintofi.beanbook.core.domain.AccountTree

/** What an account field can be filled from. [onNew] is null where no account can be opened from here. */
internal class AccountChoosing(
    val accounts: List<AccountBalance>,
    val names: AccountNames,
    val onNew: ((AccountRequest) -> Unit)?,
)

/** Null outside the entry form, where account fields are only typed. */
internal val LocalAccountChoosing = staticCompositionLocalOf<AccountChoosing?> { null }

/** An account wanted by a field of the entry form: opened under [root] by [date], and handed back to [use]. */
internal class AccountRequest(val root: String, val date: String, val use: (String) -> Unit)

/** Set while Accounts is open over the entry form. */
internal val LocalAccountRequest = staticCompositionLocalOf<AccountRequest?> { null }

/** The button at the end of an account field, or null where there is nothing to choose from. */
@Composable
internal fun accountPickerButton(field: String, date: String, onPick: (String) -> Unit): (@Composable () -> Unit)? {
    val choosing = LocalAccountChoosing.current ?: return null
    return {
        var open by remember { mutableStateOf(false) }
        val focus = LocalFocusManager.current
        val describe = stringResource(R.string.choose_account_for, field)
        IconButton(
            onClick = {
                // The keyboard would cover the sheet.
                focus.clearFocus()
                open = true
            },
            modifier = Modifier.semantics { contentDescription = describe },
            shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.AccountBalance, contentDescription = null) }
        if (open) {
            AccountSheet(choosing, date, onPick = { open = false; onPick(it) }, onClose = { open = false })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSheet(
    choosing: AccountChoosing,
    date: String,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val accounts = remember(choosing.accounts) { choosing.accounts.filterNot { it.isClosed } }
    val expanded = remember { mutableStateListOf<String>() }
    // Where "New account" starts: the category last looked into.
    var browsed by remember { mutableStateOf(choosing.names.roots.first()) }
    val toggle: (String) -> Unit = { name ->
        if (!expanded.remove(name)) {
            expanded.add(name)
            browsed = name.substringBefore(':')
        }
    }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = io.github.pintofi.beanbook.app.ui.theme.BeanbookShape.sheet,
    ) {
        Column(Modifier.padding(horizontal = Measure.gutter)) {
            Text(
                stringResource(R.string.choose_account),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                // The collapsible headings and grouped rows that Accounts itself uses.
                choosing.names.roots.forEach { root ->
                    val children = remember(accounts, root) { AccountTree.of(accounts, root) }
                    val own = accounts.firstOrNull { it.name == root }
                    val rows = listOfNotNull(own?.let { AccountNode(root, it, emptyList()) }) + children
                    val open = root in expanded
                    FolioToggleHeading(
                        text = root,
                        count = "${accounts.count { it.name == root || it.name.startsWith("$root:") }}",
                        expanded = open,
                        onToggle = { toggle(root) },
                    )
                    Unfold(open) {
                        FolioGroup {
                            rows.forEach { node ->
                                item { Column { Branch(node, 0, expanded, toggle, onPick) } }
                            }
                        }
                    }
                }
            }
            choosing.onNew?.let { onNew ->
                TonalButton(
                    onClick = {
                        onClose()
                        onNew(AccountRequest(browsed, date, onPick))
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = Measure.snug),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.new_account)) }
            }
        }
    }
}

/** One account and, when unfolded, those under it. A name that is only a parent unfolds when tapped. */
@Composable
private fun Branch(
    node: AccountNode,
    depth: Int,
    expanded: List<String>,
    onToggle: (String) -> Unit,
    onPick: (String) -> Unit,
) {
    val open = node.name in expanded
    val choose = stringResource(R.string.choose_named, node.name)
    val show = stringResource(if (open) R.string.hide_accounts_in else R.string.show_accounts_in, node.name)
    FolioRow(
        title = node.name.substringAfterLast(':'),
        modifier = Modifier.padding(start = Measure.gutter * depth),
        onClick = { if (node.own != null) onPick(node.name) else onToggle(node.name) },
        describe = if (node.own != null) choose else show,
        trailing = if (node.children.isEmpty()) {
            null
        } else {
            {
                IconButton(
                    onClick = { onToggle(node.name) },
                    // Where the row does the same, a screen reader is told once.
                    modifier = if (node.own == null) {
                        Modifier.clearAndSetSemantics {}
                    } else {
                        Modifier.semantics { contentDescription = show }
                    },
                    shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
                ) { DisclosureChevron(open) }
            }
        },
    )
    Unfold(open) {
        Column { node.children.forEach { Branch(it, depth + 1, expanded, onToggle, onPick) } }
    }
}
