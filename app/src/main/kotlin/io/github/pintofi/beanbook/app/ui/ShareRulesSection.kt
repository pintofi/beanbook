package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
                            OutlinedButton(onClick = { editing = index }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.share_rule_edit))
                            }
                            OutlinedButton(
                                onClick = { onChange(set.without(index)) },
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.share_rule_add else R.string.share_rule_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                )
                SuggestingField(
                    value = account,
                    onValueChange = { account = it.filterNot(Char::isWhitespace) },
                    label = stringResource(R.string.share_rule_account_label),
                    suggestions = accounts,
                    matcher = AccountSuggestions::matching,
                )
                if (account.isNotEmpty() && cleanAccount == null) {
                    Text(
                        stringResource(R.string.share_rule_account_problem),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = cleanText != null && cleanAccount != null,
                onClick = { onSave(ShareRule(cleanText!!, cleanAccount!!, start?.enabled ?: true)) },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.share_rule_save)) }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.share_rule_cancel)) }
        },
    )
}
