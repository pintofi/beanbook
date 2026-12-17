package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.MessageLayout

/** The layouts that read bank messages: a switch for each, and a way to delete one. Empty when there are none. */
@Composable
internal fun MessageLayoutsSection(layouts: List<MessageLayout>, onChange: (List<MessageLayout>) -> Unit) {
    if (layouts.isEmpty()) return
    FolioHeading(stringResource(R.string.layouts_heading))
    FolioNote(stringResource(R.string.layouts_note))
    FolioGroup {
        layouts.forEachIndexed { index, layout ->
            item {
                Column {
                    FolioSwitchRow(
                        title = layout.name,
                        detail = layout.bankAccount.ifEmpty { null },
                        checked = layout.enabled,
                        onCheckedChange = { on ->
                            onChange(layouts.toMutableList().also { it[index] = layout.copy(enabled = on) })
                        },
                    )
                    FolioBody {
                        OutlinedButton(onClick = { onChange(layouts.filterIndexed { i, _ -> i != index }) }) {
                            Text(stringResource(R.string.share_rule_delete))
                        }
                    }
                }
            }
        }
    }
}
