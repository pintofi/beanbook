package io.github.pintofi.beanbook.app

import android.content.Context
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.ShareRuleSet
import io.github.pintofi.beanbook.core.domain.ShareRules
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot

/** What the entry form opens with for a share: the entry, and a line saying which rule filled its account. */
internal class SharedPrefill(
    val draft: TransactionDraft,
    val ruleNote: String? = null,
    val onMakeRule: ((ShareRule) -> Unit)? = null,
    /** "Rent, due 1 January 2027" when the entry was opened from a reminder, not a share. */
    val reminder: String? = null,
    /** What to say when the form cannot take the entry now; null for the share's own sentence. */
    val notUsed: String? = null,
)

/**
 * [draft] with the account of the project's rule for it, when one matches and its account is open in the ledger.
 * A rule whose account the ledger lacks fills nothing and is named in the note, so it does not fail silently.
 */
internal fun Context.withShareRule(
    draft: TransactionDraft,
    rules: ShareRuleSet,
    ledger: LedgerSnapshot?,
    onMakeRule: ((ShareRule) -> Unit)?,
): SharedPrefill {
    val text = listOfNotNull(draft.payee, draft.narration).joinToString(" ")
    val rule = ShareRules.match(rules, text)
    if (rule == null || ledger == null) return SharedPrefill(draft, null, onMakeRule)
    if (rule.account !in LedgerVocabulary.from(ledger).accounts) {
        return SharedPrefill(draft, getString(R.string.share_rule_missing, rule.text, rule.account), onMakeRule)
    }
    val filled = ShareRules.apply(draft, rule)
    val note = if (filled == draft) null else getString(R.string.share_rule_applied, rule.account, rule.text)
    return SharedPrefill(filled, note, onMakeRule)
}
