package io.github.pintofi.beanbook.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts

/** The layouts that read bank messages: New layout, a switch for all of them, then each one. */
@Composable
internal fun MessageLayoutsSection(
    layouts: List<MessageLayout>,
    accounts: List<String> = emptyList(),
    currency: String = "",
    enabled: Boolean = true,
    onEnabled: (Boolean) -> Unit = {},
    onChange: (List<MessageLayout>) -> Unit,
) {
    FolioHeading(stringResource(R.string.layouts_heading))
    FolioNote(stringResource(R.string.layouts_note))
    NewLayout(accounts, currency, full = layouts.size >= MessageLayouts.MAX_LAYOUTS) { onChange(layouts + it) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Int?>(null) }
    layouts.getOrNull(editing ?: -1)?.let { original ->
        LayoutBuilderDialog(
            sample = "",
            accounts = accounts,
            currency = original.currency,
            editing = original,
            onDismiss = { editing = null },
            onSave = { saved ->
                // Only if the list still holds what was opened, so a change made meanwhile is not overwritten.
                val at = editing
                if (at != null && layouts.getOrNull(at) == original) {
                    onChange(layouts.toMutableList().also { it[at] = saved })
                }
                editing = null
            },
        )
    }
    layouts.getOrNull(deleting ?: -1)?.let { doomed ->
        ConfirmRemoval(
            title = stringResource(R.string.layout_delete_title, doomed.name),
            body = stringResource(R.string.layout_delete_body),
            action = stringResource(R.string.share_rule_delete),
            onConfirm = { onChange(layouts - doomed) },
            onDismiss = { deleting = null },
        )
    }
    FolioGroup {
        item {
            FolioSwitchRow(
                title = stringResource(R.string.layouts_all),
                checked = enabled,
                onCheckedChange = onEnabled,
            )
        }
        layouts.forEachIndexed { index, layout ->
            item {
                ManagedSwitchRow(
                    title = layout.name,
                    detail = layout.bankAccount.ifEmpty { null },
                    checked = layout.enabled,
                    enabled = enabled,
                    onCheckedChange = { on ->
                        onChange(layouts.toMutableList().also { it[index] = layout.copy(enabled = on) })
                    },
                    onEdit = { editing = index },
                    onDelete = { deleting = index },
                )
            }
        }
    }
}
