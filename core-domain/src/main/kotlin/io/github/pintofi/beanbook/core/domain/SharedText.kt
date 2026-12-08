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

    // Codes only from this list: a bare three-capital word before a number ("THE 5") is not a currency.
    private const val CODES = "EUR|USD|GBP|CHF|JPY|CAD|AUD|NZD|SEK|NOK|DKK|PLN|CZK|HUF|INR|CNY|BRL|MXN|ZAR"
    private const val NUMBER = "\\d+(?:\\.\\d{1,2})?"

    // A number is only taken whole. Another digit, a separator (. , ' or a space) before or after, or a
    // minus or bracket in front, means it may be part of "1 234,50", "1'234.50" or "-20.00": left alone.
    private const val SPACES = " \\u00A0\\u202F"
    private const val EDGE_BEFORE = "(?<![\\d.,'\u2019\\-\u2212(])" +
        "(?:(?<!\\d[$SPACES])|(?!\\d{3}(?!\\d)))"
    private const val EDGE_AFTER = "(?!\\d|[.,'\u2019]\\d|[$SPACES]\\d{3}(?!\\d)|[-\u2212\u2013]\\d)"
    private val AMOUNT_AFTER = Regex("$EDGE_BEFORE($NUMBER)$EDGE_AFTER\\s?($CODES)\\b")
    private val AMOUNT_BEFORE = Regex("\\b($CODES)\\s?$EDGE_BEFORE($NUMBER)$EDGE_AFTER")
    private val SYMBOL = Regex("(?<![-\u2212(])([\u20AC\u00A3])\\s?$EDGE_BEFORE($NUMBER)$EDGE_AFTER")
    private val DATE = Regex("(?<!\\d)(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)")

    fun read(text: CharSequence?): Result {
        val raw = text?.toString().orEmpty()
        if (raw.isBlank()) return Result.Refused("There was no text to make an entry from.")
        if (raw.length > MAX_CHARS) return Result.Refused("That text is too long to be one entry.")
        // Control and invisible format characters (bidi overrides, zero-width) would reach the ledger file.
        if (raw.any { (it.isISOControl() && it !in "\n\r\t") || Character.getType(it) == Character.FORMAT.toInt() }) {
            return Result.Refused("That is not plain text, so it was not used.")
        }
        val description = raw.trim().replace(Regex("\\s+"), " ").take(MAX_DESCRIPTION)
        val dates = DATE.findAll(raw).mapNotNull { m ->
            runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }
                .getOrNull()
        }.toSet()
        val amounts = buildSet {
            AMOUNT_AFTER.findAll(raw).forEach { add(it.groupValues[2] to it.groupValues[1]) }
            AMOUNT_BEFORE.findAll(raw).forEach { add(it.groupValues[1] to it.groupValues[2]) }
            SYMBOL.findAll(raw).forEach { add((if (it.groupValues[1] == "€") "EUR" else "GBP") to it.groupValues[2]) }
        }.map { (code, number) -> code to BigDecimal(number) }
            .distinctBy { (code, number) -> code to number.stripTrailingZeros() }
        val one = amounts.singleOrNull()
        return Result.Ok(description, dates.singleOrNull(), one?.second, one?.first)
    }
}
