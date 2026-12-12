package io.github.pintofi.beanbook.core.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemindersTest {
    private fun d(text: String) = LocalDate.parse(text)
    private fun rep(unit: RepeatUnit, every: Int, first: String, handled: String? = null) =
        Repeat(unit, every, d(first), handled?.let(::d))
    private fun dates(r: Repeat, count: Int) = (0 until count).map { Reminders.occurrence(r, it.toLong()).toString() }

    @Test fun `days and weeks are exact steps`() {
        val tens = rep(RepeatUnit.DAYS, 10, "2027-01-05")
        assertEquals(listOf("2027-01-05", "2027-01-15", "2027-01-25", "2027-02-04"), dates(tens, 4))
        // Every 2 weeks from a Monday stays on Mondays.
        val fortnights = dates(rep(RepeatUnit.WEEKS, 2, "2027-01-04"), 6)
        assertTrue(fortnights.all { d(it).dayOfWeek == java.time.DayOfWeek.MONDAY })
    }

    @Test fun `months come from the first date, so the month end does not drift`() {
        assertEquals(
            listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31"),
            dates(rep(RepeatUnit.MONTHS, 1, "2027-01-31"), 5),
        )
        assertEquals("2028-02-29", Reminders.occurrence(rep(RepeatUnit.MONTHS, 1, "2028-01-31"), 1).toString())
        val fives = rep(RepeatUnit.MONTHS, 5, "2027-03-31")
        assertEquals(listOf("2027-03-31", "2027-08-31", "2028-01-31", "2028-06-30"), dates(fives, 4))
        assertEquals("2029-01-31", Reminders.occurrence(rep(RepeatUnit.MONTHS, 24, "2027-01-31"), 1).toString())
    }

    @Test fun `years handle 29 February`() {
        assertEquals(
            listOf("2028-02-29", "2029-02-28", "2030-02-28", "2031-02-28", "2032-02-29"),
            dates(rep(RepeatUnit.YEARS, 1, "2028-02-29"), 5),
        )
        assertEquals("2032-02-29", Reminders.occurrence(rep(RepeatUnit.YEARS, 4, "2028-02-29"), 1).toString())
        assertEquals("2033-02-28", Reminders.occurrence(rep(RepeatUnit.YEARS, 5, "2028-02-29"), 1).toString())
        assertEquals("2100-02-28", Reminders.occurrence(rep(RepeatUnit.YEARS, 4, "2096-02-29"), 1).toString())
    }

    @Test fun `a clock change moves no date`() {
        val before = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
            assertEquals("2027-04-04", Reminders.occurrence(rep(RepeatUnit.DAYS, 10, "2027-03-25"), 1).toString())
            assertEquals("2027-11-01", Reminders.occurrence(rep(RepeatUnit.WEEKS, 1, "2027-10-25"), 1).toString())
        } finally {
            java.util.TimeZone.setDefault(before)
        }
    }

    @Test fun `pending is oldest first, capped, and never includes the handled date`() {
        val r = rep(RepeatUnit.MONTHS, 1, "2027-01-01")
        assertEquals(emptyList(), Reminders.pending(r, d("2026-12-31")))
        assertEquals(listOf(d("2027-01-01")), Reminders.pending(r, d("2027-01-01")))
        val missed = Reminders.pending(r, d("2027-03-15")).map { it.toString() }
        assertEquals(listOf("2027-01-01", "2027-02-01", "2027-03-01"), missed)
        val afterFeb = r.copy(handledThrough = d("2027-02-01"))
        assertEquals(listOf(d("2027-03-01")), Reminders.pending(afterFeb, d("2027-03-15")))
        val old = rep(RepeatUnit.DAYS, 1, "1990-01-01")
        assertEquals(Reminders.MAX_PENDING, Reminders.pending(old, d("2027-01-01")).size)
        val daily = rep(RepeatUnit.DAYS, 1, "2027-01-01")
        assertEquals(3, Reminders.pending(daily, d("2027-01-03")).size)
    }

    @Test fun `handled never moves back, and a handled date in the future leaves nothing pending`() {
        val r = rep(RepeatUnit.MONTHS, 1, "2027-01-01")
        val march = Reminders.handled(r, d("2027-03-01"))
        assertEquals(d("2027-03-01"), Reminders.handled(march, d("2027-02-01")).handledThrough)
        assertEquals(emptyList(), Reminders.pending(r.copy(handledThrough = d("2030-01-01")), d("2027-06-01")))
        val early = r.copy(handledThrough = d("2026-01-01"))
        assertEquals(listOf(d("2027-01-01")), Reminders.pending(early, d("2027-01-01")))
    }

    @Test fun `indexAfter is correct and quick whatever the unit, from far back`() {
        val today = d("2027-01-01")
        for (unit in RepeatUnit.entries) {
            for (every in listOf(1, 2, unit.max)) {
                val r = Repeat(unit, every, d("1990-01-31"))
                val n = Reminders.indexAfter(r, today)
                assertTrue(Reminders.occurrence(r, n) > today)
                assertTrue(n == 0L || Reminders.occurrence(r, n - 1) <= today, "$unit $every")
            }
        }
        // On an occurrence itself the index is the next one.
        val r = rep(RepeatUnit.DAYS, 10, "2027-01-05")
        assertEquals(2, Reminders.indexAfter(r, d("2027-01-15")))
    }

    @Test fun `next and preview start at the first unhandled occurrence`() {
        val r = rep(RepeatUnit.DAYS, 10, "2027-01-05", handled = "2027-01-15")
        assertEquals(d("2027-01-25"), Reminders.next(r))
        assertEquals(listOf("2027-01-25", "2027-02-04", "2027-02-14"), Reminders.preview(r).map { it.toString() })
    }

    @Test fun `limits per unit`() {
        val first = d("2027-01-01")
        assertNotNull(Reminders.clean(RepeatUnit.DAYS, 366, first))
        assertNull(Reminders.clean(RepeatUnit.DAYS, 367, first))
        assertNull(Reminders.clean(RepeatUnit.WEEKS, 53, first))
        assertNotNull(Reminders.clean(RepeatUnit.MONTHS, 24, first))
        assertNull(Reminders.clean(RepeatUnit.MONTHS, 25, first))
        assertNull(Reminders.clean(RepeatUnit.YEARS, 6, first))
        assertNull(Reminders.clean(RepeatUnit.DAYS, 0, first))
        assertNull(Reminders.clean(RepeatUnit.DAYS, 1, d("1960-01-01")))
    }

    @Test fun `read takes a stored line and refuses an unusable one`() {
        val monthly = listOf("repeat", "months", "1", "2027-01-01", "2026-12-01")
        assertEquals(rep(RepeatUnit.MONTHS, 1, "2027-01-01", "2026-12-01"), Reminders.read(monthly))
        val tens = rep(RepeatUnit.DAYS, 10, "2027-01-05")
        assertEquals(tens, Reminders.read(listOf("repeat", "days", "10", "2027-01-05", "")))
        assertEquals(tens, Reminders.read(listOf("repeat", "days", "10", "2027-01-05")))
        for (bad in listOf(
            listOf("repeat", "fortnights", "1", "2027-01-01", ""),
            listOf("repeat", "months", "0", "2027-01-01", ""),
            listOf("repeat", "months", "-1", "2027-01-01", ""),
            listOf("repeat", "months", "25", "2027-01-01", ""),
            listOf("repeat", "months", "1.5", "2027-01-01", ""),
            listOf("repeat", "months", "x", "2027-01-01", ""),
            listOf("repeat", "months", "1", "not-a-date", ""),
            listOf("repeat", "months", "1", "2027-01-01", "nope"),
            listOf("repeat", "months", "1"),
        )) assertNull(Reminders.read(bad), bad.toString())
    }

    @Test fun `the quick choices are all valid`() {
        Reminders.QUICK.forEach { (unit, every) -> assertNotNull(Reminders.clean(unit, every, d("2027-01-01"))) }
    }

    @Test fun `an entry is the template's when it keeps the template's accounts`() {
        val postings = listOf(TemplatePosting("Expenses:Rent"), TemplatePosting("Assets:Bank"))
        val template = EntryTemplate("Rent", "EUR", postings)
        fun draft(vararg accounts: String) =
            TransactionDraft(date = "2027-01-01", postings = accounts.map { PostingDraft(it) })
        assertTrue(Reminders.isEntryFor(template, draft("Expenses:Rent", "Assets:Bank")))
        assertTrue(Reminders.isEntryFor(template, draft("Assets:Bank", "Expenses:Rent", "Expenses:Fee")))
        assertFalse(Reminders.isEntryFor(template, draft("Expenses:Rent", "Assets:Cash")))
        assertFalse(Reminders.isEntryFor(EntryTemplate("Empty", "EUR", emptyList()), draft("Expenses:Rent")))
    }

    @Test fun `a window allows its hours, also past midnight`() {
        val day = ReminderWindow(8, 22)
        assertTrue(day.allows(8) && day.allows(21))
        assertFalse(day.allows(7) || day.allows(22))
        val night = ReminderWindow(22, 6)
        assertTrue(night.allows(23) && night.allows(5))
        assertFalse(night.allows(6) || night.allows(12))
        assertTrue((0..23).all { ReminderWindow(0, 24).allows(it) })
        assertNull(ReminderWindow.of(8, 8))
        assertNull(ReminderWindow.of(-1, 5))
        assertNull(ReminderWindow.of(3, 25))
        assertNotNull(ReminderWindow.of(22, 6))
    }

    @Test fun `the next opening of a window`() {
        val berlin = ZoneId.of("Europe/Berlin")
        fun at(text: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(text), berlin)
        assertEquals(at("2027-01-06T08:00"), ReminderWindow(8, 22).nextOpening(at("2027-01-05T23:00")))
        assertEquals(at("2027-01-05T08:00"), ReminderWindow(8, 22).nextOpening(at("2027-01-05T07:30")))
        assertEquals(at("2027-01-05T22:00"), ReminderWindow(22, 6).nextOpening(at("2027-01-05T07:00")))
        // 02:00 does not exist on the Berlin spring-forward day: the first valid instant is 03:00.
        assertEquals(at("2027-03-28T03:00"), ReminderWindow(2, 6).nextOpening(at("2027-03-27T23:00")))
    }
}
