package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate

/**
 * What an entry can take from text another app shared: the text itself, and a date or an amount only when the
 * text names exactly one and there is no doubt what it means. The text came from outside, so it is checked and
 * capped, and it is only ever offered as a description; nothing here chooses a project, a file or an account.
 */
object SharedText {

    sealed interface Result {
        data class Ok(
            val description: String,
            val date: LocalDate?,
            val amount: BigDecimal?,
            val currency: String?,
        ) : Result

        /** [reason] is a sentence for the person. */
        data class Refused(val reason: String) : Result
    }

    const val MAX_CHARS = 10_000
    private const val MAX_DESCRIPTION = 300

    private const val CODES = MessageCurrency.CODES
    private val SYMBOL_NAMED = MessageCurrency.SYMBOL
    private const val NUMBER = "[0-9][0-9.,']*[0-9]|[0-9]"

    // A number is only taken whole. Another digit, a separator (. , ' or a space) before or after, or a
    // minus or bracket in front, means it may be part of "1 234,50" or "-20.00": left alone.
    private const val EDGE_BEFORE = "(?<![0-9.,'\\-\u2212(])" +
        "(?:(?<![0-9] )|(?![0-9]{3}(?![0-9])))"
    private const val EDGE_AFTER = "(?![0-9]|[.,'][0-9]| [0-9]{3}(?![0-9])|[-\u2212\u2013][0-9])"
    private val AMOUNT_AFTER = Regex("$EDGE_BEFORE($NUMBER)$EDGE_AFTER\\s?($CODES)\\b")
    private val AMOUNT_BEFORE = Regex("\\b($CODES)\\s?$EDGE_BEFORE($NUMBER)$EDGE_AFTER")
    private val SYMBOL_BEFORE = Regex("(?<![-\u2212(])($SYMBOL_NAMED)\\s?$EDGE_BEFORE($NUMBER)$EDGE_AFTER")
    private val SYMBOL_AFTER = Regex("$EDGE_BEFORE($NUMBER)$EDGE_AFTER ?($SYMBOL_NAMED)(?! ?[0-9])")
    private val IN_WORDS = Regex("^ ?(lakhs?|lacs?|crores?|million|billion)\\b", RegexOption.IGNORE_CASE)

    /**
     * The amount [number] is, or null when it cannot be told. One mark and three digits is never read here, in any
     * currency: free text also holds fuel prices and exchange rates, and nobody has confirmed the reading.
     */
    private fun amount(text: String, number: MatchGroup, code: String): BigDecimal? {
        if (MessageValues.AMBIGUOUS.matches(number.value)) return null
        if (IN_WORDS.containsMatchIn(text.substring(number.range.last + 1))) return null
        return MessageValues.amount(number.value, NumberStyle.BY_SHAPE, code)
    }

    private fun amounts(text: String): List<Pair<String, BigDecimal?>> {
        fun found(pattern: Regex, numberAt: Int, code: (MatchResult) -> String) = pattern.findAll(text).map { m ->
            val named = code(m)
            named to amount(text, requireNotNull(m.groups[numberAt]), named)
        }.toList()
        return found(AMOUNT_AFTER, 1) { it.groupValues[2] } + found(AMOUNT_BEFORE, 2) { it.groupValues[1] } +
            found(SYMBOL_BEFORE, 2) { MessageCurrency.ofSymbol(it.groupValues[1]) } +
            found(SYMBOL_AFTER, 1) { MessageCurrency.ofSymbol(it.groupValues[2]) }
    }

    fun read(text: CharSequence?): Result {
        val raw = text?.toString().orEmpty()
        if (raw.isBlank()) return Result.Refused("There was no text to make an entry from.")
        if (raw.length > MAX_CHARS) return Result.Refused("That text is too long to be one entry.")
        // Control and invisible format characters (bidi overrides, zero-width) would reach the ledger file.
        if (raw.any { (it.isISOControl() && it !in "\n\r\t") || Character.getType(it) == Character.FORMAT.toInt() }) {
            return Result.Refused("That is not plain text, so it was not used.")
        }
        val description = raw.trim().replace(Regex("\\s+"), " ").take(MAX_DESCRIPTION)
        val (dates, rest) = MessageDates.find(MessageValues.normalize(raw))
        val found = amounts(rest)
        // One that cannot be read still counts: the other amount in the text is then not known to be the payment.
        val one = found.takeIf { all -> all.none { it.second == null } }
            ?.distinctBy { (code, number) -> code to number?.stripTrailingZeros() }
            ?.singleOrNull()
        return Result.Ok(description, dates.singleOrNull(), one?.second, one?.first)
    }
}
