package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.AccountSuggestions
import io.github.pintofi.beanbook.core.domain.Direction
import io.github.pintofi.beanbook.core.domain.LayoutBuilder
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import io.github.pintofi.beanbook.core.domain.Role

private val PAINTS = listOf(Role.AMOUNT, Role.PAYEE, Role.DATE, Role.SKIP, Role.TEXT)

@Composable
private fun Role.label() = stringResource(
    when (this) {
        Role.AMOUNT -> R.string.layout_role_amount
        Role.PAYEE -> R.string.layout_role_payee
        Role.DATE -> R.string.layout_role_date
        Role.SKIP -> R.string.layout_role_skip
        Role.TEXT -> R.string.layout_role_text
    },
)

/**
 * Makes a layout from a message the person has in front of them: the message is cut into words, the first guess
 * marks the amount and date, and the person marks the rest. Saving is possible only when the layout reads this
 * message back, so a layout that does not work cannot be kept.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun LayoutBuilderDialog(
    sample: String,
    accounts: List<String>,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (MessageLayout) -> Unit,
) {
    val chips = remember(sample) { LayoutBuilder.chips(sample) }
    val roles = remember(sample) { mutableStateListOf(*LayoutBuilder.suggest(chips).toTypedArray()) }
    var paint by rememberSaveable { mutableStateOf(Role.PAYEE) }
    var name by rememberSaveable { mutableStateOf("") }
    var direction by rememberSaveable { mutableStateOf(Direction.OUT) }
    var code by rememberSaveable { mutableStateOf(currency) }
    var account by rememberSaveable { mutableStateOf("") }
    val layout = LayoutBuilder.layout(name, chips, roles.toList(), direction, code, account.trim())
    val read = layout?.let { MessageLayouts.read(it, sample) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.layout_make)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PAINTS.forEach { role ->
                        FilterChip(selected = paint == role, onClick = { paint = role }, label = { Text(role.label()) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    chips.forEachIndexed { i, chip ->
                        FilterChip(
                            selected = roles[i] != Role.TEXT,
                            onClick = { roles[i] = if (roles[i] == paint) Role.TEXT else paint },
                            label = {
                                Text(if (roles[i] == Role.TEXT) chip.text else "${chip.text} · ${roles[i].label()}")
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.layout_name_label)) },
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = direction == Direction.OUT,
                        onClick = { direction = Direction.OUT },
                        label = { Text(stringResource(R.string.layout_out)) },
                    )
                    FilterChip(
                        selected = direction == Direction.IN,
                        onClick = { direction = Direction.IN },
                        label = { Text(stringResource(R.string.layout_in)) },
                    )
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text(stringResource(R.string.layout_currency_label)) },
                    singleLine = true,
                )
                SuggestingField(
                    value = account,
                    onValueChange = { account = it.filterNot(Char::isWhitespace) },
                    label = stringResource(R.string.layout_account_label),
                    suggestions = accounts,
                    matcher = AccountSuggestions::matching,
                )
                if (read != null) {
                    MessageBox(
                        stringResource(
                            R.string.layout_reads,
                            read.amount.toPlainString(),
                            layout.currency,
                            read.date?.toString() ?: "-",
                            read.payee ?: "-",
                        ),
                        kind = NoticeKind.INFO,
                    )
                } else {
                    MessageBox(stringResource(R.string.layout_cannot_read), kind = NoticeKind.ERROR)
                }
            }
        },
        confirmButton = {
            Button(enabled = read != null, onClick = { onSave(layout!!) }) {
                Text(stringResource(R.string.share_rule_save))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.share_rule_cancel)) }
        },
    )
}
