package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/**
 * Reading the numbers and dates a bank writes. Strict: a text with two honest readings, or none, gives nothing,
 * since a wrong amount or date in the ledger is worse than an empty field.
 */
internal object MessageValues {
    const val SPACES = "\\s\\u00A0\\u2007\\u2009\\u202F"
    private val OTHER_SPACE = Regex("[\\u00A0\\u2007\\u2009\\u202F]")

    /** Plain spaces, one apostrophe and 0-9, so a unit test reads what a phone does. */
    fun normalize(text: String): String = buildString(text.length) {
        for (c in OTHER_SPACE.replace(text, " ")) {
            append(
                when {
                    c == '’' -> '\''
                    Character.isDigit(c) -> '0' + Character.digit(c, 10)
                    else -> c
                },
            )
        }
    }

    // Currencies written with three decimals. A fixed set, since platforms disagree on some of them.
    private val THREE_DECIMALS = setOf("BHD", "IQD", "JOD", "KWD", "LYD", "OMR", "TND")

    /** Whether a payment in [currency] is never written with three decimals, so `1,234` can only be thousands. */
    private fun atMostTwoDecimals(currency: String): Boolean = currency !in THREE_DECIMALS &&
        runCatching { Currency.getInstance(currency).defaultFractionDigits in 0..2 }.getOrDefault(false)

    /** One point or comma with three digits after it: a thousand, or a decimal. */
    val AMBIGUOUS = Regex("[1-9][0-9]{0,2}[.,][0-9]{3}")
    private val PLAIN = Regex("[0-9]+(?:[.,][0-9]{1,4})?")
    private val GROUPED =
        Regex("([1-9][0-9]{0,2}([.,' ])[0-9]{3}(?:\\2[0-9]{3})*)(?:(?!\\2)[.,]([0-9]{1,4}))?")
    private val INDIAN = Regex("([1-9][0-9]?(?:,[0-9]{2})+,[0-9]{3})(?:\\.([0-9]{1,4}))?")

    // The two older styles. A last group of two digits is not thousands, and a zero never leads a group.
    private val DOT_NUMBER = Regex("(?:(?!0,)[0-9]{1,3}(?:,[0-9]{2,3})*,[0-9]{3}|[0-9]+)(?:\\.[0-9]{1,4})?")
    private val COMMA_NUMBER = Regex("(?:(?!0\\.)[0-9]{1,3}(?:\\.[0-9]{2,3})*\\.[0-9]{3}|[0-9]+)(?:,[0-9]{1,4})?")

    private fun number(whole: String, decimals: String): BigDecimal =
        BigDecimal(whole.filter { it in '0'..'9' } + if (decimals.isEmpty()) "" else ".$decimals")

    private fun byShape(text: String, currency: String): BigDecimal? {
        if (AMBIGUOUS.matches(text)) return if (atMostTwoDecimals(currency)) number(text, "") else null
        if (PLAIN.matches(text)) return BigDecimal(text.replace(',', '.'))
        val grouped = GROUPED.matchEntire(text) ?: INDIAN.matchEntire(text) ?: return null
        return number(grouped.groupValues[1], grouped.groupValues.last())
    }

    private fun inStyle(text: String, style: NumberStyle, currency: String): BigDecimal? {
        val dot = style == NumberStyle.DOT_DECIMAL
        if (!(if (dot) DOT_NUMBER else COMMA_NUMBER).matches(text)) return null
        // "1.234 EUR" in a point layout is not 1.234: no bank writes euros with three decimals.
        val mark = if (dot) '.' else ','
        if (mark in text && AMBIGUOUS.matches(text) && atMostTwoDecimals(currency)) return null
        val group = if (dot) "," else "."
        return BigDecimal(text.replace(group, "").replace(',', '.'))
    }

    /** The amount [text] is, above zero, or null. The text is a number and nothing else. */
    fun amount(text: String, style: NumberStyle, currency: String): BigDecimal? {
        val plain = normalize(text)
        val value = if (style == NumberStyle.BY_SHAPE) byShape(plain, currency) else inStyle(plain, style, currency)
        return value?.takeIf { it.signum() > 0 }
    }

    fun isZero(text: String): Boolean = normalize(text).let { plain ->
        PLAIN.matches(plain) && plain.none { it in '1'..'9' }
    }

    /** The styles a new layout could read [text] in. Two mean the person has to say which. */
    fun numberChoices(text: String, currency: String): List<NumberStyle> {
        if (!atMostTwoDecimals(currency)) {
            val fits = listOf(NumberStyle.DOT_DECIMAL, NumberStyle.COMMA_DECIMAL)
                .mapNotNull { style -> amount(text, style, currency)?.let { style to it } }
            if (fits.size == 1) return listOf(fits[0].first)
            if (fits.size == 2) {
                val same = fits[0].second.compareTo(fits[1].second) == 0
                return if (same) listOf(NumberStyle.BY_SHAPE) else fits.map { it.first }
            }
        }
        return listOfNotNull(NumberStyle.BY_SHAPE.takeIf { amount(text, it, currency) != null })
    }

    /** What a date text can mean: none, one, or two when the day and the month can be swapped. */
    data class DateReading(val dayFirst: LocalDate?, val monthFirst: LocalDate?, val shaped: Boolean) {
        /** Both the same date when the order does not come into it. */
        val all: Set<LocalDate> get() = setOfNotNull(dayFirst, monthFirst)
    }

    private const val YEAR4 = "((?:19|20)[0-9]{2})"
    private const val YEAR = "((?:19|20)[0-9]{2}|[0-9]{2})"
    private val MONTH = "(" + MonthNames.MARKED + ")"
    private const val DAY = "([0-9]{1,2})(?:st|nd|rd|th|er)?"
    private const val SEP = "(?:[-/., ]{0,2}| de )"

    private fun ci(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private val WEEKDAY = ci("(?:mon|tue(?:s)?|wed(?:nes)?|thu(?:r(?:s)?)?|fri|sat(?:ur)?|sun)(?:day)?[., ] ?")
    // A two-digit year has the same separator on both sides, so the "15" of "Jan 12-15" is not a year.
    private val DAY_NAME = ci("$DAY$SEP$MONTH$SEP$YEAR4")
    private val DAY_NAME_SHORT = ci("$DAY([-/. ]?)$MONTH\\2([0-9]{2})")
    private val NAME_DAY = ci("$MONTH$SEP$DAY[-/., ]{1,2}$YEAR4")
    private val NAME_DAY_SHORT = ci("$MONTH([-/ ])$DAY\\2([0-9]{2})")
    private val YEAR_NAME = ci("$YEAR4$SEP$MONTH$SEP$DAY")
    private val YEAR_FIRST = Regex("$YEAR4(\\. ?|[-/])([0-9]{1,2})\\2([0-9]{1,2})")
    private val EIGHT = Regex("$YEAR4([0-9]{2})([0-9]{2})")
    private val DIGITS = Regex("([0-9]{1,2})(\\. ?|[-/])([0-9]{1,2})\\2$YEAR")

    private fun on(year: String, month: Int, day: String): LocalDate? {
        val full = year.toInt().let { if (year.length == 2) 2000 + it else it }
        return runCatching { LocalDate.of(full, month, day.toInt()) }.getOrNull()
    }

    private fun month(name: String) = MonthNames.number(name)

    private fun one(date: LocalDate?) = DateReading(date, date, true)

    /** What [text], the whole of it, reads as a date. `shaped` with no date means a day that does not exist. */
    fun date(text: String): DateReading {
        var plain = normalize(text).trim()
        WEEKDAY.matchAt(plain, 0)?.let { plain = plain.substring(it.range.last + 1).trim() }
        DAY_NAME.matchEntire(plain)?.destructured?.let { (d, m, y) -> return one(on(y, month(m), d)) }
        NAME_DAY.matchEntire(plain)?.destructured?.let { (m, d, y) -> return one(on(y, month(m), d)) }
        DAY_NAME_SHORT.matchEntire(plain)?.groupValues?.let { return one(on(it[4], month(it[3]), it[1])) }
        NAME_DAY_SHORT.matchEntire(plain)?.groupValues?.let { return one(on(it[4], month(it[1]), it[3])) }
        YEAR_NAME.matchEntire(plain)?.destructured?.let { (y, m, d) -> return one(on(y, month(m), d)) }
        YEAR_FIRST.matchEntire(plain)?.groupValues?.let { return one(on(it[1], it[3].toInt(), it[4])) }
        EIGHT.matchEntire(plain)?.destructured?.let { (y, m, d) -> return one(on(y, m.toInt(), d)) }
        DIGITS.matchEntire(plain)?.groupValues?.let {
            val (first, second, year) = listOf(it[1], it[3], it[4])
            return DateReading(on(year, second.toInt(), first), on(year, first.toInt(), second), true)
        }
        return DateReading(null, null, false)
    }

    private val DAY_MONTH = ci("$DAY$SEP$MONTH")
    private val MONTH_DAY = ci("$MONTH$SEP$DAY")
    // No point between them: "12.50" is a number.
    private val TWO_NUMBERS = Regex("([0-9]{1,2})([-/])([0-9]{1,2})")

    /** The latest such day that is not past the day after [today]: a bank writes of what has happened. */
    private fun latest(month: Int, day: String, today: LocalDate): LocalDate? =
        // Nine years back: 29 February may be that far off.
        (today.year + 1 downTo today.year - 8).firstNotNullOfOrNull { year ->
            on(year.toString(), month, day)?.takeIf { !it.isAfter(today.plusDays(1)) }
        }

    /** What [text], the whole of it, reads as a day without a year, taken to be the last one before [today]. */
    fun noYear(text: String, today: LocalDate): DateReading {
        var plain = normalize(text).trim()
        WEEKDAY.matchAt(plain, 0)?.let { plain = plain.substring(it.range.last + 1).trim() }
        DAY_MONTH.matchEntire(plain)?.destructured?.let { (d, m) ->
            val date = latest(month(m), d, today)
            return DateReading(date, date, true)
        }
        MONTH_DAY.matchEntire(plain)?.destructured?.let { (m, d) ->
            val date = latest(month(m), d, today)
            return DateReading(date, date, true)
        }
        TWO_NUMBERS.matchEntire(plain)?.groupValues?.let {
            return DateReading(
                latest(it[3].toInt(), it[1], today), latest(it[1].toInt(), it[3], today), true,
            )
        }
        return DateReading(null, null, false)
    }

    /** The styles a new layout could read [text] in: two mean day or month first has to be asked. */
    fun dateChoices(text: String): List<DateStyle> {
        val plain = normalize(text).trim()
        val read = date(plain)
        if (read.all.isEmpty()) return noYearChoices(plain)
        if (!DIGITS.matches(WEEKDAY.replaceFirst(plain, ""))) return listOf(DateStyle.BY_SHAPE)
        return listOfNotNull(
            DateStyle.DAY_FIRST.takeIf { read.dayFirst != null },
            DateStyle.MONTH_FIRST.takeIf { read.monthFirst != null },
        )
    }

    private fun noYearChoices(plain: String): List<DateStyle> {
        val read = noYear(plain, LocalDate.now())
        // By name there is only one order to ask about.
        if (plain.any { it.isLetter() }) {
            return listOfNotNull(DateStyle.NO_YEAR_DAY_FIRST.takeIf { read.all.isNotEmpty() })
        }
        return listOfNotNull(
            DateStyle.NO_YEAR_DAY_FIRST.takeIf { read.dayFirst != null },
            DateStyle.NO_YEAR_MONTH_FIRST.takeIf { read.monthFirst != null },
        )
    }
}
