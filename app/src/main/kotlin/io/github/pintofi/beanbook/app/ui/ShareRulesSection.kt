package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.AccountSuggestions
import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.ShareRuleSet
import io.github.pintofi.beanbook.core.domain.ShareRules

/** The rules that give shared text an account: a switch for all of them, then each rule, then a way to add one. */
@Composable
internal fun ShareRulesSection(
    set: ShareRuleSet,
    accounts: List<String> = emptyList(),
    onChange: (ShareRuleSet) -> Unit,
) {
    // -1 adds a rule; an index edits that rule; null is closed.
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Int?>(null) }
    set.rules.getOrNull(deleting ?: -1)?.let { doomed ->
        ConfirmRemoval(
            title = stringResource(R.string.share_rule_delete_title, doomed.text),
            body = stringResource(R.string.share_rule_delete_body),
            action = stringResource(R.string.share_rule_delete),
            onConfirm = { onChange(set.without(set.rules.indexOf(doomed))) },
            onDismiss = { deleting = null },
        )
    }
    FolioHeading(stringResource(R.string.share_rules_heading))
    FolioNote(stringResource(R.string.share_rules_note))
    FolioGroup {
        item {
            FolioSwitchRow(
                title = stringResource(R.string.share_rules_all),
                checked = set.enabled,
                onCheckedChange = { onChange(set.copy(enabled = it)) },
            )
        }
        set.rules.forEachIndexed { index, rule ->
            item {
                Column {
                    FolioSwitchRow(
                        title = stringResource(R.string.share_rule_title, rule.text),
                        detail = rule.account,
                        checked = rule.enabled,
                        enabled = set.enabled,
                        onCheckedChange = { on -> onChange(set.replacing(index, rule.copy(enabled = on))) },
                    )
                    FolioBody {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TonalButton(onClick = { editing = index }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.share_rule_edit))
                            }
                            TonalButton(colors = destructiveButtonColors(),
                                onClick = { deleting = index },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(R.string.share_rule_delete))
                            }
                        }
                    }
                }
            }
        }
        item {
            val full = set.rules.size >= ShareRules.MAX_RULES
            FolioRow(
                title = stringResource(R.string.share_rule_add),
                detail = if (full) stringResource(R.string.share_rule_limit, ShareRules.MAX_RULES) else null,
                enabled = !full,
                onClick = { editing = -1 },
            )
        }
    }
    editing?.let { index ->
        RuleDialog(
            start = set.rules.getOrNull(index),
            accounts = accounts,
            onDismiss = { editing = null },
            onSave = { rule ->
                val rules = set.rules.toMutableList()
                if (index in rules.indices) rules[index] = rule else rules += rule
                onChange(set.copy(rules = rules))
                editing = null
            },
        )
    }
}

private fun ShareRuleSet.without(index: Int) = copy(rules = rules.filterIndexed { i, _ -> i != index })

private fun ShareRuleSet.replacing(index: Int, rule: ShareRule) =
    copy(rules = rules.toMutableList().also { it[index] = rule })

/** Writes or edits one rule: the words to look for and the account to use. */
@Composable
internal fun RuleDialog(
    start: ShareRule?,
    onDismiss: () -> Unit,
    onSave: (ShareRule) -> Unit,
    isNew: Boolean = start == null,
    /** The ledger's accounts, offered as the account is typed. */
    accounts: List<String> = emptyList(),
) {
    var text by rememberSaveable { mutableStateOf(start?.text.orEmpty()) }
    var account by rememberSaveable { mutableStateOf(start?.account.orEmpty()) }
    val cleanText = ShareRules.cleanText(text)
    val cleanAccount = ShareRules.cleanAccount(account)
    FormSheet(
        title = stringResource(if (isNew) R.string.share_rule_add else R.string.share_rule_edit),
        dirty = text != start?.text.orEmpty() || account != start?.account.orEmpty(),
        onDismiss = onDismiss,
        cancel = stringResource(R.string.share_rule_cancel),
        confirm = {
            Button(
                enabled = cleanText != null && cleanAccount != null,
                onClick = { onSave(ShareRule(cleanText!!, cleanAccount!!, start?.enabled ?: true)) },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.share_rule_save)) }
        },
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.share_rule_text_label)) },
            isError = text.isNotEmpty() && cleanText == null,
            supportingText = {
                if (text.isNotEmpty() && cleanText == null) {
                    Text(stringResource(R.string.share_rule_text_problem, ShareRules.MAX_TEXT))
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.hint_share_text)) },
        )
        SuggestingField(
            value = account,
            onValueChange = { account = it.filterNot(Char::isWhitespace) },
            label = stringResource(R.string.share_rule_account_label),
            suggestions = accounts,
            matcher = AccountSuggestions::matching,
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.hint_bank_account),
        )
        if (account.isNotEmpty() && cleanAccount == null) {
            Text(
                stringResource(R.string.share_rule_account_problem),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
