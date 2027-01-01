package io.github.pintofi.beanbook.core.domain

import java.time.LocalDate

/** The dates inside a longer text, for shared text that nobody has marked. Stricter than a marked date. */
internal object MessageDates {
    private const val MONTH = "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|" +
        "sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?![a-z])"
    private const val DAY = "[0-9]{1,2}(?:st|nd|rd|th)?"
    private const val SEP = "[-/., ]{0,2}"
    private const val YEAR4 = "(?:19|20)[0-9]{2}"

    // A two-digit year needs "-" or "/" before it, so "5 May 20 people" is not a date.
    private const val YEAR_AFTER_NAME = "(?:$SEP$YEAR4|[-/][0-9]{2})(?![0-9])"

    private val FOUND = listOf(
        "(?<![0-9])$YEAR4(\\. ?|[-/])[0-9]{1,2}\\1[0-9]{1,2}(?![0-9])",
        "(?<![0-9]|[0-9][-/.])[0-9]{1,2}(\\. ?|[-/])[0-9]{1,2}\\1$YEAR4(?![0-9])",
        "(?<![0-9\\p{L}])$DAY$SEP$MONTH$YEAR_AFTER_NAME",
        "(?<!\\p{L})$MONTH$SEP$DAY(?:[-/., ]{1,2}$YEAR4|[-/][0-9]{2})(?![0-9])",
        "(?<![0-9])$YEAR4$SEP$MONTH$SEP[0-9]{1,2}(?![0-9])",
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
