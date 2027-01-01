package io.github.pintofi.beanbook.core.domain

import java.time.LocalDate

/** The dates inside a longer text, for shared text that nobody has marked. Stricter than a marked date. */
internal object MessageDates {
    private const val MONTH = "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|" +
        "sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?![a-z])"
    private const val DAY = "[0-9]{1,2}(?:st|nd|rd|th)?"
    private const val SEP = "[-/., ]{0,2}"
    private const val YEAR4 = "(?:19|20)[0-9]{2}"

    // A two-digit year needs the same "-" or "/" on both sides of the month, so neither "5 May 20 people" nor the
    // end of a range such as "Jan 12-15" is a year. Nothing ends inside a number, and no day starts inside one.
    private const val END = "(?![0-9]|[.,'][0-9])"
    private const val NOT_IN_NUMBER = "(?<![0-9\\p{L}]|[0-9][.,'\\-])"

    // Not straight after "12/", but after the year of another date: "25/12/2026-31/12/2026".
    private const val NOT_AFTER_PART = "(?<![0-9]|(?<!(?:19|20)[0-9])[0-9][-/.])"

    private val FOUND = listOf(
        "(?<![0-9])$YEAR4(\\. ?|[-/])[0-9]{1,2}\\1[0-9]{1,2}$END",
        "$NOT_AFTER_PART[0-9]{1,2}(\\. ?|[-/])[0-9]{1,2}\\1$YEAR4$END",
        "$NOT_IN_NUMBER$DAY(?:$SEP$MONTH$SEP$YEAR4|([-/])$MONTH\\1[0-9]{2})$END",
        "(?<!\\p{L})$MONTH(?:$SEP$DAY[-/., ]{1,2}$YEAR4|([-/])$DAY\\1[0-9]{2})$END",
        "(?<![0-9])$YEAR4[-/.]$MONTH[-/.][0-9]{1,2}$END",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    /** Every date the text could mean, and the text with the dates blanked out so none is taken for an amount. */
    fun find(text: String): Pair<Set<LocalDate>, String> {
        val dates = mutableSetOf<LocalDate>()
        var rest = text
        for (pattern in FOUND) {
            rest = pattern.replace(rest) { match ->
                val read = MessageValues.date(match.value)
                dates += read.all
                if (read.shaped) "#" else match.value
            }
        }
        return dates to rest
    }
}
