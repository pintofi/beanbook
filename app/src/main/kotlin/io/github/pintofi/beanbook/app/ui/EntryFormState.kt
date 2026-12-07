package io.github.pintofi.beanbook.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.DraftProblem
import io.github.pintofi.beanbook.core.domain.FlagChoice
import io.github.pintofi.beanbook.core.domain.PostingDraft
import io.github.pintofi.beanbook.core.domain.TransactionDraft

/**
 * One editable posting row. Empty amount means elided — Beancount works it out.
 *
 * [commodity] is per posting, blank meaning "the transaction's". A single commodity for the
 * whole transaction could not express an exchange or a foreign-card purchase, which are
 * ordinary things to want to record. Blank rather than a copy of the default, so changing
 * the transaction's commodity still moves every posting that never disagreed.
 */
internal class PostingRow(
    account: String = "",
    amount: String = "",
    commodity: String = "",
    details: String = "",
) {
    var account by mutableStateOf(account)
    var amount by mutableStateOf(amount)
    var commodity by mutableStateOf(commodity)

    /**
     * The rest of the posting line after the units: a lot, a price, or both, as the file
     * writes them.
     *
     * One field rather than four boxes for a cost and a price. The boxes could not say a total
     * cost, a total price, an acquisition date, a lot label or an empty `{}`, and the file has
     * all of them; a person who needs this part of the line knows how it is written.
     */
    var details by mutableStateOf(details)

    /** Open when the row already carries details, so a clone shows what it is about to write. */
    var showDetails by mutableStateOf(details.isNotBlank())

    /** Keys describing this leg only. Empty for almost every posting. */
    val metadata = mutableStateListOf<MetadataRow>()

    /**
     * What the file has on this posting that the form has no box for: a comment at the end of the
     * line, and full-line comments above it. Carried through an edit so saving never drops them.
     */
    var comment: String? = null
    var notesBefore: List<String> = emptyList()

    /** Whether the person has been in this box and gone on: only then is a problem with it said. */
    val accountFocus = androidx.compose.ui.focus.FocusRequester()
    val amountFocus = androidx.compose.ui.focus.FocusRequester()
    var accountLeft by mutableStateOf(false)
    var amountLeft by mutableStateOf(false)
}

/** One editable metadata pair, on a transaction or on a posting. */
internal class MetadataRow(
    key: String = "",
    value: String = "",
    /** Written bare in the file (`trip-days: 5`). */
    val bare: Boolean = false,
) {
    var key by mutableStateOf(key)
    var value by mutableStateOf(value)
}

/** One tag or link being typed. A class so each box keeps its own state as others are removed. */
internal class WordRow(value: String = "") {
    var value by mutableStateOf(value)
}

/**
 * What the entry form holds, apart from how it is drawn: the values, and the draft they make.
 *
 * A plain class over Compose state, so the text that a given set of boxes writes can be tested on the JVM and
 * the screen only has to show it. It decides nothing about what is written: [draft] is the same construction
 * the form always made, and `TransactionDraft` renders it.
 *
 * [commodity] is the default a posting uses when its own commodity box is empty. There is no field for it: a
 * transaction does not have one commodity, each posting does. It still moves when a template or a cloned
 * entry names a denomination.
 */
internal class EntryFormState(date: String, commodity: String) {
    var date by mutableStateOf(date)
    var payee by mutableStateOf("")
    var narration by mutableStateOf("")

    /** Cleared (*), Pending (!) or an Other flag typed by the user. */
    var flagChoice by mutableStateOf(FlagChoice())

    /** Transaction-level metadata, as editable rows so a half-typed key cannot be committed by accident. */
    val metaRows = mutableStateListOf<MetadataRow>()

    /** Comments the entry being edited carries: no box for them, held and written back where they were. */
    var headerComment by mutableStateOf<String?>(null)
    var leadingNotes by mutableStateOf<List<String>>(emptyList())
    var trailingNotes by mutableStateOf<List<String>>(emptyList())

    /** Tags and links, one box each, shown only once one is asked for. */
    val tagRows = mutableStateListOf<WordRow>()
    val linkRows = mutableStateListOf<WordRow>()
    var commodity by mutableStateOf(commodity)

    /**
     * Two empty postings. The form used to preselect the first expense account and the first asset account in
     * alphabetical order, which for most ledgers were two accounts nobody had chosen. An empty box cannot be
     * saved by mistake the way a wrong prefilled one can.
     */
    val rows = mutableStateListOf(PostingRow(), PostingRow())

    /** Whether the date box has been left. */
    var dateLeft by mutableStateOf(false)

    /** Set when Save was pressed while something was wrong: from then on every problem is said. */
    var saveAttempted by mutableStateOf(false)

    /**
     * Set when the boxes were filled in for the person (a template, an entry being edited, Use last): what they
     * hold was not typed field by field, so their problems are said at once, and so are the buttons that open
     * an account they name.
     */
    var everythingReached by mutableStateOf(false)

    private val sayEverything get() = saveAttempted || everythingReached

    /** The postings as a whole have been reached: the last one's account was left, or the person asked to save. */
    val postingsReached: Boolean get() = sayEverything || rows.lastOrNull()?.accountLeft == true

    private fun accountLeft(account: String) = rows.any { it.account.trim() == account && it.accountLeft }

    /**
     * Whether to say [problem] now. A field is not scolded while it is being typed in or before it is reached: an
     * empty form is not wrong, it is empty, and "not a valid account" under three letters of the first account
     * is noise. Everything is said once Save is pressed.
     */
    fun isShown(problem: DraftProblem): Boolean = sayEverything || when (problem) {
        is DraftProblem.InvalidDate -> dateLeft
        is DraftProblem.InvalidAccount -> accountLeft(problem.account)
        is DraftProblem.UnknownAccount -> accountLeft(problem.account)
        is DraftProblem.ClosedAccount -> accountLeft(problem.account)
        is DraftProblem.UnreadableDetails -> accountLeft(problem.account)
        is DraftProblem.TooFewPostings,
        is DraftProblem.DoesNotBalance,
        is DraftProblem.TooManyElidedPostings,
        is DraftProblem.MissingAmount,
        -> postingsReached
        // About a tag, a link, a key or a commodity: said as it is typed, as before.
        else -> true
    }

    /** What [unreadableAmounts] says, for the boxes the person has left (all of them once Save was pressed). */
    fun shownUnreadableAmounts(): List<String> = rows
        .filter { it.amount.isNotBlank() && parseTypedAmount(it.amount) == null && (sayEverything || it.amountLeft) }
        .map { unreadableAmountMessage(it.amount) }

    /** The entry the boxes describe. A posting with no account is left out, as it always was. */
    fun draft(): TransactionDraft = TransactionDraft(
        date = date.trim(),
        flag = flagChoice.flag,
        payee = payee.trim().ifBlank { null },
        narration = narration.trim().ifBlank { null },
        tags = tagRows.map { it.value.trim().removePrefix("#") }.filter { it.isNotEmpty() },
        links = linkRows.map { it.value.trim().removePrefix("^") }.filter { it.isNotEmpty() },
        metadata = metaRows
            .filter { it.key.isNotBlank() }
            .associate { it.key.trim() to it.value.trim() },
        headerComment = headerComment,
        notes = leadingNotes,
        trailingNotes = trailingNotes,
        bareMetadata = metaRows.filter { it.bare && it.key.isNotBlank() }.map { it.key.trim() }.toSet(),
        postings = rows.filter { it.account.isNotBlank() }.map { row ->
            PostingDraft(
                comment = row.comment,
                notesBefore = row.notesBefore,
                bareMetadata = row.metadata.filter { it.bare && it.key.isNotBlank() }.map { it.key.trim() }.toSet(),
                metadata = row.metadata
                    .filter { it.key.isNotBlank() }
                    .associate { it.key.trim() to it.value.trim() },
                account = row.account.trim(),
                amount = row.amount.trim().takeIf { it.isNotBlank() }?.let { value ->
                    val denomination = row.commodity.trim().ifBlank { commodity.trim() }
                    parseTypedAmount(value)?.let { number -> runCatching { Amount(number, denomination) }.getOrNull() }
                },
                details = row.details.trim().takeIf { row.showDetails && it.isNotEmpty() },
            )
        },
    )

    /**
     * A box with something in it that is not a number. Without this the posting is built with no amount, which
     * reads as "let Beancount work it out" and drops what was typed.
     */
    fun unreadableAmounts(): List<String> = rows
        .filter { it.amount.isNotBlank() && parseTypedAmount(it.amount) == null }
        .map { unreadableAmountMessage(it.amount) }

    /** Whether words were typed or a figure entered: something to lose. Not the date, which the form fills in. */
    /** The text of every box, to be kept while the app may be killed. */
    fun snapshot() = io.github.pintofi.beanbook.core.data.EntryDraft(
        date = date,
        flag = flagChoice.flag,
        payee = payee,
        narration = narration,
        commodity = commodity,
        tags = tagRows.map { it.value },
        links = linkRows.map { it.value },
        metadata = metaRows.map { it.key to it.value },
        postings = rows.map {
            io.github.pintofi.beanbook.core.data.EntryDraft.Posting(it.account, it.amount, it.commodity, it.details)
        },
    )

    /** Puts a kept entry back box by box. Nothing is marked as reached: it is said as it is typed, as before. */
    fun restore(kept: io.github.pintofi.beanbook.core.data.EntryDraft) {
        date = kept.date
        flagChoice = FlagChoice.of(kept.flag)
        payee = kept.payee
        narration = kept.narration
        kept.commodity.takeIf { it.isNotBlank() }?.let { commodity = it }
        tagRows.clear()
        kept.tags.forEach { tagRows.add(WordRow(it)) }
        linkRows.clear()
        kept.links.forEach { linkRows.add(WordRow(it)) }
        metaRows.clear()
        kept.metadata.forEach { metaRows.add(MetadataRow(it.first, it.second)) }
        rows.clear()
        kept.postings.forEach { rows.add(PostingRow(it.account, it.amount, it.commodity, it.details)) }
        while (rows.size < 2) rows.add(PostingRow())
    }

    /** Back to an empty form on [today]. */
    fun clearAll(today: String) {
        restore(
            io.github.pintofi.beanbook.core.data.EntryDraft(
                today, "*", "", "", commodity, emptyList(), emptyList(), emptyList(), emptyList(),
            ),
        )
        dateLeft = false
        saveAttempted = false
        everythingReached = false
    }

    fun hasTypedContent(): Boolean = payee.isNotBlank() ||
        narration.isNotBlank() ||
        rows.any { it.account.isNotBlank() || it.amount.isNotBlank() || it.details.isNotBlank() } ||
        tagRows.any { it.value.isNotBlank() } ||
        linkRows.any { it.value.isNotBlank() } ||
        metaRows.any { it.key.isNotBlank() || it.value.isNotBlank() }
}
