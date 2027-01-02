package io.github.pintofi.beanbook.core.domain

import java.util.Locale

/**
 * Month names in English, German, French, Spanish, Italian, Portuguese and Dutch. A fixed table, so that every
 * phone reads the same. No name here means two different months.
 */
internal object MonthNames {
    private val NAMES = listOf(
        "january jan januar jänner jän janvier janv enero ene gennaio gen janeiro januari",
        "february feb februar février fevrier févr fevr febrero febbraio fevereiro fev februari",
        "march mar märz maerz mär mrz mars marzo março marco maart mrt",
        "april apr avril avr abril abr aprile",
        "may mai mayo maggio mag maio mei",
        "june jun juni juin junio giugno giu junho",
        "july jul juli juillet juil julio luglio lug julho",
        "august aug augustus août aout agosto ago",
        "september sep sept septembre septiembre setiembre settembre set setembro",
        "october oct oktober okt octobre octubre ottobre ott outubro out",
        "november nov novembre noviembre novembro",
        "december dec dezember dez décembre decembre déc diciembre dic dicembre dezembro",
    ).map { it.split(' ') }

    private val NUMBER = NAMES.flatMapIndexed { index, names -> names.map { it to index + 1 } }.toMap()

    /** Also ordinary words in English, so they are only read inside a part the person marked as a date. */
    private val WORDS = setOf("out", "set")

    private fun pattern(names: Collection<String>) =
        names.sortedByDescending { it.length }.joinToString("|", "(?:", ")(?!\\p{L})")

    val MARKED = pattern(NUMBER.keys)
    val IN_TEXT = pattern(NUMBER.keys - WORDS)

    /** 1 to 12 for a name [MARKED] matched. */
    fun number(name: String): Int = NUMBER[name.lowercase(Locale.ROOT)] ?: 0
}
