package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** Whether the money in a message left the account or came into it. */
enum class Direction { OUT, IN }

/** How a message writes its numbers: `1,234.50` (and `1,23,456.00`), or `1.234,50`. */
enum class NumberStyle {
    DOT_DECIMAL,
    COMMA_DECIMAL,

    /** Whichever separators the number has, when they can mean only one thing. */
    BY_SHAPE,
}

/**
 * How a message writes its dates. A [pattern] is a strict Java pattern (u, not y) with English month names, as
 * saved by earlier versions. The styles without one read any form of date.
 */
enum class DateStyle(val pattern: String?) {
    YEAR_MONTH_DAY("uuuu-M-d"),
    DAY_MONTH_YEAR_DASH("d-M-uuuu"),
    DAY_MONTH_YEAR_SLASH("d/M/uuuu"),
    MONTH_DAY_YEAR_SLASH("M/d/uuuu"),
    DAY_MONTH_NAME_YEAR("d-MMM-uu"),
    DAY_MONTH_NAME_LONG_YEAR("d-MMM-uuuu"),

    /** A month by name or the year first; all digits only when one order is possible. */
    BY_SHAPE(null),

    /** As [BY_SHAPE], and `01/02/2027` is 1 February. */
    DAY_FIRST(null),

    /** As [BY_SHAPE], and `01/02/2027` is January 2. */
    MONTH_FIRST(null),

    /** A day and a month with no year, `12 Jan` or `01/02` as 1 February. The year comes from when it arrived. */
    NO_YEAR_DAY_FIRST(null),

    /** As [NO_YEAR_DAY_FIRST], and `01/02` is January 2. */
    NO_YEAR_MONTH_FIRST(null);

    val noYear: Boolean get() = name.startsWith("NO_YEAR")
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
    internal const val MAX_BLANK = 200

    private sealed interface Part {
        data class Text(val text: String) : Part
        data class Blank(val kind: String) : Part
    }

    private val WHITESPACE = Regex("[${MessageValues.SPACES}]+")
    private val BLANK = Regex("\\{(amount|payee|date|ignore)\\}")
    private val AMOUNT_IN_WORDS = Regex("^ ?(lakhs?|lacs?|crores?|million|billion)\\b", RegexOption.IGNORE_CASE)
    private val NUMBER_RUN = Regex("[0-9 .,'’]*[0-9]")
    private val SHORT_NUMBER = Regex("\\d{1,3}")
    private val NEXT_GROUP = Regex("^ \\d{3}(?!\\d)")
    private val REST_OF_NUMBER = Regex("^(?: \\d{3})+[.,]\\d")
    private val TIME_FOLLOWS = Regex("^:\\d")
    private val NUMBER_FOLLOWS = Regex("^[-/.,' ]{0,2}[0-9]+(?![0-9:])")
    private val THREE_DIGITS = Regex("^[0-9]{3}(?![0-9])")
    private val PRICE = Regex("[0-9]+[.,][0-9]{3,}")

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

    private fun dateFormat(pattern: String): DateTimeFormatter =
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern)
            .toFormatter(Locale.ENGLISH).withResolverStyle(java.time.format.ResolverStyle.STRICT)

    internal fun readAmount(text: String, style: NumberStyle, currency: String): BigDecimal? =
        MessageValues.amount(text, style, currency)

    internal fun readDate(text: String, style: DateStyle, today: LocalDate = LocalDate.now()): LocalDate? {
        val pattern = style.pattern
        if (pattern != null) return runCatching { LocalDate.parse(text, dateFormat(pattern)) }.getOrNull()
        val read = if (style.noYear) MessageValues.noYear(text, today) else MessageValues.date(text)
        return when (style) {
            DateStyle.DAY_FIRST, DateStyle.NO_YEAR_DAY_FIRST -> read.dayFirst
            DateStyle.MONTH_FIRST, DateStyle.NO_YEAR_MONTH_FIRST -> read.monthFirst
            else -> read.all.singleOrNull()
        }
    }

    /** Whether [amount], in the blank at [at], has a space and only a space divides it from the blank before. */
    private fun joinsBefore(template: List<Part>, at: Int, amount: String) =
        ' ' in amount && at >= 2 && (template[at - 1] as? Part.Text)?.text == " "

    internal fun readPayee(text: String): String? {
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
    fun read(layout: MessageLayout, message: String, today: LocalDate = LocalDate.now()): LayoutMatch? {
        val template = parts(layout.template) ?: return null
        if (message.length > MAX_MESSAGE || bad(message)) return null
        val text = squeeze(message)
        val held = cut(layout, template, text) ?: return null
        if (held.values.any { it.length > MAX_BLANK }) return null
        val amount = amountHeld(layout, template, held["amount"] ?: return null) ?: return null
        val date = held["date"]?.let { readDate(it, layout.dates, today) ?: return null }
        val payee = held["payee"]?.let { readPayee(it) }
        return LayoutMatch(amount, payee, date)
    }

    /**
     * The amount in the layout's style, or, for an older style, in the other way of writing it when that has one
     * meaning: a point layout reads "12,50" as 12.50. Not a mark with three digits after it, and not where the
     * words after the amount start with a separator, since the number may have run into them.
     */
    private fun amountHeld(layout: MessageLayout, template: List<Part>, held: String): BigDecimal? {
        readAmount(held, layout.numbers, layout.currency)?.let { return it }
        val next = template.getOrNull(template.indexOf(Part.Blank("amount")) + 1) as? Part.Text
        val separator = next?.text?.firstOrNull()?.let { it in ".,'’" } == true
        if (layout.numbers == NumberStyle.BY_SHAPE || separator || PRICE.matches(held)) return null
        return readAmount(held, NumberStyle.BY_SHAPE, layout.currency)
    }

    /** What lands in each blank of [template], or null when [text] does not hold its words. */
    private fun cut(layout: MessageLayout, template: List<Part>, text: String): Map<String, String>? {
        var at = 0
        val held = mutableMapOf<String, String>()
        var pending: String? = null
        for ((index, part) in template.withIndex()) {
            when (part) {
                is Part.Blank -> pending = part.kind
                is Part.Text -> {
                    val found = end(layout, pending, part.text, text, at) ?: return null
                    pending?.let { held[it] = text.substring(at, found).trim() }
                    if (pending == "amount" && splitsNumber(layout.numbers, template, index, text, at, found)) {
                        return null
                    }
                    pending = null
                    at = found + part.text.length
                }
            }
        }
        pending?.let { held[it] = text.substring(at).trim() }
        if (splitFromPayee(template, held)) return null
        // The same for an amount that ends the message, looked at from the text that would follow it.
        if (pending == "amount" && joinsBefore(template, template.lastIndex, held.getValue("amount"))) return null
        return held
    }

    /** Where the blank of kind [blank] starting at [from] ends: the first place [next] is that does not cut it. */
    private fun end(layout: MessageLayout, blank: String?, next: String, text: String, from: Int): Int? {
        var found = text.indexOf(next, from, ignoreCase = true)
        val anyDate = blank == "date" && layout.dates.pattern == null
        val noYear = blank == "date" && layout.dates.noYear
        while (found >= 0) {
            val inNumber = blank == "amount" && cutsNumber(layout, text, from, found)
            if (anyDate && found - from > MAX_BLANK) return null
            val shortDate = anyDate && (
                readDate(text.substring(from, found).trim(), layout.dates) == null ||
                    TIME_FOLLOWS.containsMatchIn(text.substring(found))
                )
            // "1 Jan" must not be cut out of "1 Jan 2026" and given another year.
            val cutsYear = noYear && NUMBER_FOLLOWS.containsMatchIn(text.substring(found))
            if (!inNumber && !shortDate && !cutsYear) return found
            found = text.indexOf(next, found + 1, ignoreCase = true)
        }
        return null
    }

    /**
     * Whether ending the amount at [found] would cut a number. The older styles may end there only after the
     * decimals they were made for, when what follows does not read as part of the number.
     */
    private fun cutsNumber(layout: MessageLayout, text: String, from: Int, found: Int): Boolean {
        val inside = found > from && text[found - 1].isDigit() &&
            text.getOrNull(found)?.let { it in ".,'’" } == true && text.getOrNull(found + 1)?.isDigit() == true
        if (!inside || layout.numbers == NumberStyle.BY_SHAPE) return inside
        val decimal = if (layout.numbers == NumberStyle.COMMA_DECIMAL) ',' else '.'
        val longer = NUMBER_RUN.find(text, from)?.value.orEmpty().trim()
        return decimal !in text.substring(from, found) ||
            readAmount(longer, layout.numbers, layout.currency) != null
    }

    /** "Paid {payee} {amount}" over "Paid 1 234,50": a payee that is only the front of the number. */
    private fun splitFromPayee(template: List<Part>, held: Map<String, String>): Boolean {
        val at = template.indexOf(Part.Blank("amount"))
        val next = at >= 2 && template[at - 2] == Part.Blank("payee") && (template[at - 1] as Part.Text).text == " "
        return next && SHORT_NUMBER.matches(held["payee"].orEmpty()) &&
            THREE_DIGITS.containsMatchIn(held["amount"].orEmpty())
    }

    /** Whether the amount blank took part of a number written with spaces, or a number from the blank before it. */
    private fun splitsNumber(
        style: NumberStyle,
        template: List<Part>,
        index: Int,
        text: String,
        from: Int,
        found: Int,
    ): Boolean {
        val amount = text.substring(from, found).trim()
        val after = text.substring(found)
        val short = SHORT_NUMBER.matches(amount)
        if (joinsBefore(template, index - 1, amount)) return true
        if (style != NumberStyle.BY_SHAPE) return short && REST_OF_NUMBER.containsMatchIn(after)
        val wordsInBlank = (template[index] as Part.Text).text.isBlank() && template.getOrNull(index + 1) is Part.Blank
        return (short && NEXT_GROUP.containsMatchIn(after)) ||
            (wordsInBlank && AMOUNT_IN_WORDS.containsMatchIn(after))
    }

    /** The first layout that is on and fits [message], with what it read. */
    fun firstMatch(
        layouts: List<MessageLayout>,
        message: String,
        today: LocalDate = LocalDate.now(),
    ): Pair<MessageLayout, LayoutMatch>? {
        for (layout in layouts) {
            if (!layout.enabled) continue
            read(layout, message, today)?.let { return layout to it }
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
