package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A bank message that a layout read, waiting for the person to check and save it. Only what the layout read is kept
 * (the amount, payee and date, and the layout's own settings): never the message, its sender or any other words
 * from it.
 */
data class CapturedEntry(
    val id: String,
    val projectId: String,
    /** When it arrived, in epoch milliseconds. */
    val receivedAt: Long,
    val layoutName: String,
    val direction: Direction,
    val currency: String,
    val bankAccount: String,
    val amount: BigDecimal,
    val payee: String?,
    val date: LocalDate?,
)

/** The waiting entries: how many and how long are kept, and what counts as the same message twice. */
object CaptureInbox {
    const val MAX_ITEMS = 20
    const val KEEP_MILLIS = 7L * 24 * 60 * 60 * 1000
    const val SAME_WITHIN_MILLIS = 15L * 60 * 1000

    /** What [layouts] of each project (in the order given) read from [text], or null when none fits. */
    fun read(
        text: String,
        projects: List<Pair<String, List<MessageLayout>>>,
        now: Long,
        id: String,
    ): CapturedEntry? {
        val arrived = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        for ((projectId, layouts) in projects) {
            val (layout, match) = MessageLayouts.firstMatch(layouts, text, arrived) ?: continue
            return CapturedEntry(
                id, projectId, now, layout.name, layout.direction, layout.currency, layout.bankAccount,
                match.amount, match.payee, match.date,
            )
        }
        return null
    }

    /** [items] without what is older than a week, newest first, at most [MAX_ITEMS]. */
    fun tidy(items: List<CapturedEntry>, now: Long): List<CapturedEntry> =
        items.filter { now - it.receivedAt < KEEP_MILLIS }.sortedByDescending { it.receivedAt }.take(MAX_ITEMS)

    /** Whether [item] is the same transaction as one already waiting: the bank and the app both told us of it. */
    fun isRepeat(items: List<CapturedEntry>, item: CapturedEntry): Boolean = items.any {
        it.projectId == item.projectId && it.amount.compareTo(item.amount) == 0 && it.currency == item.currency &&
            it.direction == item.direction && it.date == item.date &&
            kotlin.math.abs(it.receivedAt - item.receivedAt) <= SAME_WITHIN_MILLIS
    }

    /** [items] with [item] added, unless it is a repeat. */
    fun add(items: List<CapturedEntry>, item: CapturedEntry, now: Long): List<CapturedEntry> =
        if (isRepeat(items, item)) tidy(items, now) else tidy(items + item, now)

    /** The entry form's starting point for [item]: dated as the message said, or the day it arrived. */
    fun toDraft(item: CapturedEntry, zone: ZoneId = ZoneId.systemDefault()): TransactionDraft {
        val layout = MessageLayout(
            item.layoutName, "{amount}", item.direction, item.currency, bankAccount = item.bankAccount,
        )
        val arrived = Instant.ofEpochMilli(item.receivedAt).atZone(zone).toLocalDate()
        return MessageLayouts.toDraft(layout, LayoutMatch(item.amount, item.payee, item.date), arrived)
    }
}
