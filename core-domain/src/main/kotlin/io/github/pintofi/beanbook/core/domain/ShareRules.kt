package io.github.pintofi.beanbook.core.domain

import java.util.Locale

/**
 * One rule the person wrote: shared text that contains [text] is suggested [account]. Plain text, not a pattern,
 * so no text can make the match hang. A switched-off rule is kept and skipped.
 */
data class ShareRule(val text: String, val account: String, val enabled: Boolean = true)

/** A project's rules, with the switch that turns every one of them off at once. */
data class ShareRuleSet(val rules: List<ShareRule> = emptyList(), val enabled: Boolean = true)

/** Matching shared text against a project's rules, and the limits on what a rule may be. */
object ShareRules {
    const val MAX_RULES = 200
    const val MAX_TEXT = 100
    private const val MAX_ACCOUNT = 200

    private val WHITESPACE = Regex("\\s+")

    /** Text as it is compared: runs of space collapsed, as the shared description is, and lower case. */
    private fun fold(text: String) = text.trim().replace(WHITESPACE, " ").lowercase(Locale.ROOT)

    /** The match text as it is kept (one line, spaces collapsed), or null when it cannot be a rule's text. */
    fun cleanText(typed: String): String? {
        val text = typed.trim().replace(WHITESPACE, " ")
        val bad = text.any { it.isISOControl() || it.isFormat() }
        return text.takeIf { it.isNotEmpty() && it.length <= MAX_TEXT && !bad }
    }

    /**
     * The account as it is kept, or null when it is plainly not one. Whether the ledger has it open is asked
     * where the rule is used, since every ledger names its own; this only keeps a stored line sane.
     */
    fun cleanAccount(typed: String): String? {
        val account = typed.trim()
        val bad = account.any { it.isWhitespace() || it.isISOControl() || it.isFormat() }
        return account.takeIf { it.length in 3..MAX_ACCOUNT && ':' in it && !bad }
    }

    /**
     * [draft] with [rule]'s account in the posting that carries the shared amount, or in a new posting when the
     * share had none. A posting that already has an account is left alone: a rule only fills a gap.
     */
    fun apply(draft: TransactionDraft, rule: ShareRule): TransactionDraft {
        val first = draft.postings.firstOrNull()
        return when {
            first == null -> draft.copy(postings = listOf(PostingDraft(rule.account)))
            first.account.isBlank() ->
                draft.copy(postings = listOf(first.copy(account = rule.account)) + draft.postings.drop(1))
            else -> draft
        }
    }

    /**
     * The rule that applies to [text], or null. Of the rules that are on and whose text the shared text contains
     * (ignoring case and runs of space), the one with the longest text wins, so "Zomato Gold" beats "Zomato"
     * without a reorder control; a tie goes to the rule earlier in the list.
     */
    fun match(set: ShareRuleSet, text: String): ShareRule? {
        if (!set.enabled) return null
        val shared = fold(text)
        return set.rules
            .filter { it.enabled && fold(it.text).let { own -> own.isNotEmpty() && own in shared } }
            .maxByOrNull { fold(it.text).length }
    }
}

private fun Char.isFormat() = Character.getType(this) == Character.FORMAT.toInt()
