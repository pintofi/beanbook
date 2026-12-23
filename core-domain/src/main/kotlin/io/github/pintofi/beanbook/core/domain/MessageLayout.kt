package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** Whether the money in a message left the account or came into it. */
enum class Direction { OUT, IN }

/** How a message writes its numbers: `1,234.50` (and `1,23,456.00`), or `1.234,50`. */
enum class NumberStyle { DOT_DECIMAL, COMMA_DECIMAL }

/**
 * How a message writes its dates. Java pattern (u, not y, so strict parsing works); month names are English. A day
 * or month written with one digit or two ("4-Dec-26", "04-Dec-26") is the same style.
 */
enum class DateStyle(val pattern: String) {
    YEAR_MONTH_DAY("uuuu-M-d"),
    DAY_MONTH_YEAR_DASH("d-M-uuuu"),
    DAY_MONTH_YEAR_SLASH("d/M/uuuu"),
    MONTH_DAY_YEAR_SLASH("M/d/uuuu"),
    DAY_MONTH_NAME_YEAR("d-MMM-uu"),
    DAY_MONTH_NAME_LONG_YEAR("d-MMM-uuuu"),
}

/**
 * What the person wrote about one kind of bank message: a [template] that is the message with its changing parts
 * replaced by blanks, and how to read what lands in them. The blanks are `{amount}`, `{payee}`, `{date}` and
 * `{ignore}`; everything else is text that must be there. Plain text and blanks, no pattern language.
 */
data class MessageLayout(
    val name: String,
    val template: String,
    val direction: Direction = Direction.OUT,
    val currency: String = "",
    val numbers: NumberStyle = NumberStyle.DOT_DECIMAL,
    val dates: DateStyle = DateStyle.DAY_MONTH_NAME_YEAR,
    /** The account the money moved through, e.g. `Assets:Bank:HDFC`; blank when not said. */
    val bankAccount: String = "",
    val enabled: Boolean = true,
)

/** What a message gave when a layout fitted it. [amount] is always positive. */
data class LayoutMatch(val amount: BigDecimal, val payee: String?, val date: LocalDate?)

/** The layouts, their limits, and reading a message with one. */
object MessageLayouts {
    const val MAX_LAYOUTS = 50
    const val MAX_NAME = 60
    const val MAX_TEMPLATE = 400
    const val MAX_MESSAGE = 10_000
    private const val MAX_PAYEE = 100
    private const val MAX_BLANK = 200

    private sealed interface Part {
        data class Text(val text: String) : Part
        data class Blank(val kind: String) : Part
    }

    private val WHITESPACE = Regex("\\s+")
    private val BLANK = Regex("\\{(amount|payee|date|ignore)\\}")
    private val DOT_NUMBER = Regex("(?:\\d{1,3}(?:,\\d{2,3})+|\\d+)(?:\\.\\d{1,4})?")
    private val COMMA_NUMBER = Regex("(?:\\d{1,3}(?:\\.\\d{2,3})+|\\d+)(?:,\\d{1,4})?")

    private fun squeeze(text: String) = text.trim().replace(WHITESPACE, " ")

    private fun bad(text: String) = text.any { (it.isISOControl() && it !in "\n\r\t") || it.isFormat() }

    /** The layout's name as it is kept, or null when it cannot be one. */
    fun cleanName(typed: String): String? =
        squeeze(typed).takeIf { it.isNotEmpty() && it.length <= MAX_NAME && !bad(it) }

    /** The currency code as it is kept (`INR`), or null when it is not one. */
    fun cleanCurrency(typed: String): String? =
        typed.trim().uppercase(Locale.ROOT).takeIf { Regex("[A-Z][A-Z0-9'._-]{0,23}").matches(it) }

    /** Squeezed, but a space at either end stays, so "on" between blanks is the word and not the end of "AMAZON". */
    private fun edged(text: String): String =
        if (text.isBlank()) {
            " "
        } else {
            (if (text.first().isWhitespace()) " " else "") + squeeze(text) +
                (if (text.last().isWhitespace()) " " else "")
        }

    private fun parts(template: String): List<Part>? {
        val text = template.trim()
        if (text.isEmpty() || text.length > MAX_TEMPLATE || bad(text)) return null
        val out = mutableListOf<Part>()
        var from = 0
        for (blank in BLANK.findAll(text)) {
            if (blank.range.first > from) out += Part.Text(edged(text.substring(from, blank.range.first)))
            out += Part.Blank(blank.groupValues[1])
            from = blank.range.last + 1
        }
        if (from < text.length) out += Part.Text(edged(text.substring(from)))
        // Stray braces would be taken as text that must be in the message; refuse them as a typing slip.
        if (out.filterIsInstance<Part.Text>().any { '{' in it.text || '}' in it.text }) return null
        return out
    }

    /**
     * The template as it is kept (one line, spaces collapsed), or null when it cannot work: it needs exactly one
     * `{amount}`, at most one `{payee}` and one `{date}`, and two blanks must have text between them (otherwise
     * there is no telling where one ends).
     */
    fun cleanTemplate(typed: String): String? {
        val parts = parts(typed) ?: return null
        val blanks = parts.filterIsInstance<Part.Blank>().map { it.kind }
        val apart = parts.zipWithNext().none { (a, b) -> a is Part.Blank && b is Part.Blank }
        val ok = blanks.count { it == "amount" } == 1 && blanks.count { it == "payee" } <= 1 &&
            blanks.count { it == "date" } <= 1 && apart
        return squeeze(typed).takeIf { ok }
    }

    private fun dateFormat(style: DateStyle): DateTimeFormatter =
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(style.pattern)
            .toFormatter(Locale.ENGLISH).withResolverStyle(java.time.format.ResolverStyle.STRICT)

    internal fun readAmount(text: String, style: NumberStyle): BigDecimal? {
        val pattern = if (style == NumberStyle.DOT_DECIMAL) DOT_NUMBER else COMMA_NUMBER
        if (!pattern.matches(text)) return null
        val plain = if (style == NumberStyle.DOT_DECIMAL) {
            text.replace(",", "")
        } else {
            text.replace(".", "").replace(',', '.')
        }
        return BigDecimal(plain).takeIf { it.signum() > 0 }
    }

    internal fun readDate(text: String, style: DateStyle): LocalDate? =
        runCatching { LocalDate.parse(text, dateFormat(style)) }.getOrNull()

    private fun readPayee(text: String): String? {
        val payee = squeeze(text).trimEnd('.', ',', ';', ':', '-').trim()
        return payee.take(MAX_PAYEE).takeIf { it.isNotEmpty() }
    }

    /**
     * Reads [message] with [layout], or null when it does not fit. The message must hold the template's text in
     * order (case and runs of space do not matter); a blank takes whatever lies between the text before it and the
     * text after it, and a blank at the end takes the rest of the message. The amount must be a clean number in
     * the layout's style, and a date must be a real date in its style: a blank that holds anything else means the
     * message is not the kind the layout describes, so nothing is taken from it. Text before the first line of the
     * template and after the last is allowed, since banks add greetings and footers.
     */
    fun read(layout: MessageLayout, message: String): LayoutMatch? {
        val template = parts(layout.template) ?: return null
        if (message.length > MAX_MESSAGE || bad(message)) return null
        val text = squeeze(message)
        var at = 0
        val held = mutableMapOf<String, String>()
        var pending: String? = null
        for (part in template) {
            when (part) {
                is Part.Blank -> pending = part.kind
                is Part.Text -> {
                    val found = text.indexOf(part.text, at, ignoreCase = true)
                    if (found < 0) return null
                    pending?.let { held[it] = text.substring(at, found).trim() }
                    pending = null
                    at = found + part.text.length
                }
            }
        }
        pending?.let { held[it] = text.substring(at).trim() }
        if (held.values.any { it.length > MAX_BLANK }) return null
        val amount = readAmount(held["amount"] ?: return null, layout.numbers) ?: return null
        val date = held["date"]?.let { readDate(it, layout.dates) ?: return null }
        val payee = held["payee"]?.let { readPayee(it) }
        return LayoutMatch(amount, payee, date)
    }

    /** The first layout that is on and fits [message], with what it read. */
    fun firstMatch(layouts: List<MessageLayout>, message: String): Pair<MessageLayout, LayoutMatch>? {
        for (layout in layouts) {
            if (!layout.enabled) continue
            read(layout, message)?.let { return layout to it }
        }
        return null
    }

    /**
     * The entry a match makes: the amount on the first posting, which has no account yet (the person or a share
     * rule chooses it), and the opposite amount on [MessageLayout.bankAccount] when that is set. Money going out
     * is a positive first posting; money coming in is a negative one.
     */
    fun toDraft(layout: MessageLayout, match: LayoutMatch, today: LocalDate): TransactionDraft {
        val currency = requireNotNull(cleanCurrency(layout.currency)) { "a layout needs a currency" }
        val sign = if (layout.direction == Direction.OUT) 1 else -1
        val first = Amount(match.amount.multiply(BigDecimal(sign)), currency)
        val postings = buildList {
            add(PostingDraft("", first))
            if (layout.bankAccount.isNotBlank()) {
                add(PostingDraft(layout.bankAccount, Amount(first.number.negate(), currency)))
            }
        }
        return TransactionDraft(
            date = (match.date ?: today).toString(),
            payee = match.payee?.takeIf { it.isNotBlank() },
            narration = layout.name,
            postings = postings,
        )
    }
}

private fun Char.isFormat() = Character.getType(this) == Character.FORMAT.toInt()
