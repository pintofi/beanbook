package io.github.pintofi.beanbook.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.R

/** A rule, layout or sender: its switch, and a menu before the switch to edit or delete it. */
@Composable
internal fun ManagedSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    detail: String? = null,
    enabled: Boolean = true,
) {
    val more = stringResource(R.string.row_more, title)
    val edit = stringResource(R.string.share_rule_edit)
    val delete = stringResource(R.string.share_rule_delete)
    FolioSwitchRow(
        title = title,
        detail = detail,
        checked = checked,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
        beforeSwitch = {
            OverflowMenu(
                describe = more,
                actions = listOf(
                    MenuAction(edit, onClick = onEdit),
                    MenuAction(delete, removes = true, onClick = onDelete),
                ),
            )
        },
    )
}
