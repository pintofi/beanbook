package io.github.pintofi.beanbook.app

import android.content.Context
import java.time.LocalDate
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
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
    /** The shared text no layout fits, and what keeps a layout made from it; null when there is nothing to make. */
    val layoutSample: String? = null,
    val onMakeLayout: ((MessageLayout) -> Unit)? = null,
    /** True when the entry is a bank message a layout already read, opened from Home or its notice. */
    val captured: Boolean = false,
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
    layouts: List<MessageLayout> = emptyList(),
): SharedPrefill {
    // A layout that fits the shared text reads it; the text is the draft's description, already cleaned. Whatever
    // it does not read stays blank for the person to fill in.
    val read = draft.narration?.let { MessageLayouts.firstMatch(layouts, it) }
    val laid = read?.let { (layout, match) -> MessageLayouts.toDraft(layout, match, LocalDate.now()) } ?: draft
    val layoutNote = read?.let { getString(R.string.share_layout_applied, it.first.name) }
    // The words as shared, too: a layout keeps only the payee and its own name, and a rule may be on any word.
    val text = listOfNotNull(draft.payee, draft.narration, laid.payee, laid.narration).distinct().joinToString(" ")
    val rule = ShareRules.match(rules, text)
    if (rule == null || ledger == null) return SharedPrefill(laid, layoutNote, onMakeRule)
    if (rule.account !in LedgerVocabulary.from(ledger).accounts) {
        val missing = getString(R.string.share_rule_missing, rule.text, rule.account)
        return SharedPrefill(laid, listOfNotNull(layoutNote, missing).joinToString(" "), onMakeRule)
    }
    val filled = ShareRules.apply(laid, rule)
    val applied = if (filled == laid) null else getString(R.string.share_rule_applied, rule.account, rule.text)
    return SharedPrefill(filled, listOfNotNull(layoutNote, applied).joinToString(" ").ifEmpty { null }, onMakeRule)
}
