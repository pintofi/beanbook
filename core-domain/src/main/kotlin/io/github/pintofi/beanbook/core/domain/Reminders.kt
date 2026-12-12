package io.github.pintofi.beanbook.core.domain

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** The unit of a reminder's interval, with the largest number of them a reminder may use. */
enum class RepeatUnit(val wire: String, val max: Int) {
    DAYS("days", 366),
    WEEKS("weeks", 52),
    MONTHS("months", 24),
    YEARS("years", 5),
    ;

    companion object {
        fun fromWire(wire: String): RepeatUnit? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * When a template is due: every [every] [unit], counted from [first]. [handledThrough] is the last
 * occurrence the person has entered or marked done; nothing on or before it is due again.
 */
data class Repeat(
    val unit: RepeatUnit,
    val every: Int,
    val first: LocalDate,
    val handledThrough: LocalDate? = null,
)

/**
 * The dates of a reminder. Everything is a calendar date in the device's own time zone, so a clock change
 * moves nothing: "every 10 days" is ten calendar days apart whatever the clocks do.
 */
object Reminders {
    /** The quick choices the dialog offers: every month, 3 months, 6 months, year. */
    val QUICK = listOf(RepeatUnit.MONTHS to 1, RepeatUnit.MONTHS to 3, RepeatUnit.MONTHS to 6, RepeatUnit.YEARS to 1)

    /** A queue never holds more than this many missed occurrences. */
    const val MAX_PENDING = 12

    private val EARLIEST = LocalDate.of(1970, 1, 1)
    private val LATEST = LocalDate.of(2200, 12, 31)

    /**
     * The n-th occurrence (0 is [Repeat.first]). Months and years are always counted from the first date, never
     * from the previous occurrence, so the 31st is the 28th in February and the 31st again in March.
     */
    fun occurrence(repeat: Repeat, n: Long): LocalDate = when (repeat.unit) {
        RepeatUnit.DAYS -> repeat.first.plusDays(n * repeat.every)
        RepeatUnit.WEEKS -> repeat.first.plusWeeks(n * repeat.every)
        RepeatUnit.MONTHS -> repeat.first.plusMonths(n * repeat.every)
        RepeatUnit.YEARS -> repeat.first.plusYears(n * repeat.every)
    }

    /** The first index whose occurrence is after [date]; 0 when [date] is before the first occurrence. */
    fun indexAfter(repeat: Repeat, date: LocalDate): Long {
        if (date < repeat.first) return 0
        val guess = when (repeat.unit) {
            RepeatUnit.DAYS -> ChronoUnit.DAYS.between(repeat.first, date) / repeat.every
            RepeatUnit.WEEKS -> ChronoUnit.DAYS.between(repeat.first, date) / (7L * repeat.every)
            RepeatUnit.MONTHS -> ChronoUnit.MONTHS.between(repeat.first, date) / repeat.every
            RepeatUnit.YEARS -> ChronoUnit.YEARS.between(repeat.first, date) / repeat.every
        }
        // Division is exact for days and weeks; for months and years the month end can put the guess a step off.
        var n = maxOf(0L, guess - 1)
        while (occurrence(repeat, n) <= date) n++
        return n
    }

    /** The occurrences after [Repeat.handledThrough] and on or before [today], oldest first, at most [limit]. */
    fun pending(repeat: Repeat, today: LocalDate, limit: Int = MAX_PENDING): List<LocalDate> {
        var n = repeat.handledThrough?.let { indexAfter(repeat, it) } ?: 0L
        val due = mutableListOf<LocalDate>()
        while (due.size < limit) {
            val date = occurrence(repeat, n++)
            if (date > today) break
            due += date
        }
        return due
    }

    /** The first occurrence not yet handled; it may be in the past. */
    fun next(repeat: Repeat): LocalDate =
        occurrence(repeat, repeat.handledThrough?.let { indexAfter(repeat, it) } ?: 0L)

    /** The next [count] occurrences not yet handled, for the dialog's "Next: ...". */
    fun preview(repeat: Repeat, count: Int = 3): List<LocalDate> {
        val start = repeat.handledThrough?.let { indexAfter(repeat, it) } ?: 0L
        return (0 until count).map { occurrence(repeat, start + it) }
    }

    /** [repeat] with [date] handled. It never moves back, so a clock set back does not bring occurrences back. */
    fun handled(repeat: Repeat, date: LocalDate): Repeat =
        repeat.copy(handledThrough = maxOf(date, repeat.handledThrough ?: date))

    /** A repeat of [every] [unit] from [first], or null when the number or the date is out of range. */
    fun clean(unit: RepeatUnit, every: Int, first: LocalDate): Repeat? =
        Repeat(unit, every, first).takeIf { every in 1..unit.max && first in EARLIEST..LATEST }

    /**
     * A repeat from the fields of a stored line (`repeat`, unit, number, first date, handled date or empty), or null
     * when any of them is unusable. A reminder from a newer version with another unit is dropped, not guessed at.
     */
    fun read(fields: List<String>): Repeat? {
        if (fields.size < 4) return null
        val unit = RepeatUnit.fromWire(fields[1]) ?: return null
        val every = fields[2].toIntOrNull() ?: return null
        val first = runCatching { LocalDate.parse(fields[3]) }.getOrNull() ?: return null
        val handled = fields.getOrNull(4)?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() ?: return null }
        return clean(unit, every, first)?.copy(handledThrough = handled)
    }

    /**
     * Whether [draft] is the entry [template] stands for: every account the template uses is still in it. A form
     * opened from a reminder that was cleared and filled with something else does not count as that entry.
     */
    fun isEntryFor(template: EntryTemplate, draft: TransactionDraft): Boolean {
        val wanted = template.postings.map { it.account }.filter { it.isNotBlank() }.toSet()
        return wanted.isNotEmpty() && draft.postings.map { it.account }.toSet().containsAll(wanted)
    }
}

/**
 * The hours of the day in which a reminder may be posted: from [start] (0 to 23) up to [end] (1 to 24, where 24 is
 * midnight). A window with [start] after [end] runs past midnight.
 */
data class ReminderWindow(val start: Int = 8, val end: Int = 22) {
    fun allows(hour: Int): Boolean = if (start < end) hour in start until end else hour >= start || hour < end

    /** The next moment the window opens after [now], in [now]'s zone, so a skipped or repeated hour is handled. */
    fun nextOpening(now: ZonedDateTime): ZonedDateTime {
        val today = ZonedDateTime.of(LocalDateTime.of(now.toLocalDate(), java.time.LocalTime.of(start, 0)), now.zone)
        return if (today.isAfter(now)) today else ZonedDateTime.of(
            LocalDateTime.of(now.toLocalDate().plusDays(1), java.time.LocalTime.of(start, 0)),
            now.zone,
        )
    }

    /** How long from [now] until the window next opens. */
    fun untilOpening(now: ZonedDateTime): Duration = Duration.between(now, nextOpening(now))

    companion object {
        /** A window, or null when the hours are out of range or equal. */
        fun of(start: Int, end: Int): ReminderWindow? =
            ReminderWindow(start, end).takeIf { start in 0..23 && end in 1..24 && start != end }
    }
}
