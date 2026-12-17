package io.github.pintofi.beanbook.core.domain

import java.time.LocalDate
import java.time.temporal.IsoFields

/** Writes a chosen day, range, week, month or year as Fava's time filter reads it. */
object PeriodExpression {
    fun day(date: LocalDate): String = date.toString()

    /** The two days in either order; the earlier comes first. A range of one day is that day. */
    fun range(a: LocalDate, b: LocalDate): String {
        val (from, to) = if (a <= b) a to b else b to a
        return if (from == to) from.toString() else "$from to $to"
    }

    /** The ISO week (Monday to Sunday) the day falls in, as `2026-W05`; the year is the week's, not the day's. */
    fun week(date: LocalDate): String =
        "%d-W%02d".format(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

    fun month(year: Int, month: Int): String = "%d-%02d".format(year, month)

    fun year(year: Int): String = year.toString()
}
