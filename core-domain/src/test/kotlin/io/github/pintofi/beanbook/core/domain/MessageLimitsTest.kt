package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Dates without a year, months in other languages, ranges, and numbers split between two blanks. */
class MessageLimitsTest {
    private val jan2 = LocalDate.of(2027, 1, 2)
    private fun shared(text: String) = (SharedText.read(text) as SharedText.Result.Ok)
    private fun layout(template: String, dates: DateStyle = DateStyle.NO_YEAR_DAY_FIRST) = MessageLayout(
        "x", template, currency = "EUR", numbers = NumberStyle.BY_SHAPE, dates = dates,
    )
    private fun date(template: String, message: String, dates: DateStyle = DateStyle.NO_YEAR_DAY_FIRST) =
        MessageLayouts.read(layout(template, dates), message, jan2)?.date

    @Test fun `a date without a year is the latest one up to the day after the message`() {
        val template = "Paid {amount} on {date} ok"
        assertEquals(LocalDate.of(2026, 12, 31), date(template, "Paid 5 on 31 Dec ok"))
        assertEquals(LocalDate.of(2027, 1, 3), date(template, "Paid 5 on Jan 3 ok"))
        assertEquals(LocalDate.of(2026, 1, 4), date(template, "Paid 5 on 4 Jan ok"))
        assertEquals(LocalDate.of(2024, 2, 29), date(template, "Paid 5 on 29 Feb ok"))
        assertEquals(LocalDate.of(2026, 2, 1), date(template, "Paid 5 on 01/02 ok"))
        assertEquals(LocalDate.of(2026, 1, 2), date(template, "Paid 5 on 01/02 ok", DateStyle.NO_YEAR_MONTH_FIRST)
            ?.let { it.minusYears(if (it.year == 2027) 1 else 0) })
        assertEquals(
            listOf(DateStyle.NO_YEAR_DAY_FIRST, DateStyle.NO_YEAR_MONTH_FIRST), MessageValues.dateChoices("01/02"),
        )
        assertEquals(listOf(DateStyle.NO_YEAR_DAY_FIRST), MessageValues.dateChoices("12 Jan"))
        assertEquals(emptyList(), MessageValues.dateChoices("12.50"))
    }

    @Test fun `a layout without a year does not drop a year the message has`() {
        assertNull(date("Paid {amount} on {date} {ignore}", "Paid 5 on 1 Jan 2026 ok"))
        assertNull(date("Paid {amount} on {date} {ignore}", "Paid 5 on 12/01/2026 ok"))
        assertEquals(LocalDate.of(2027, 1, 1), date("Paid {amount} on {date} {ignore}", "Paid 5 on 1 Jan 15:27 ok"))
    }

    @Test fun `text nobody marked needs the year`() {
        assertNull(shared("Paid EUR 5.00 on 12 Jan").date)
    }

    @Test fun `months are read in the listed languages`() {
        val expected = LocalDate.of(2027, 3, 1)
        listOf("1 März 2027", "1er mars 2027", "1 de marzo de 2027", "1 marzo 2027", "1 março 2027", "1 mrt 2027")
            .forEach { assertEquals(expected, MessageValues.date(it).all.singleOrNull(), it) }
        assertEquals(LocalDate.of(2027, 6, 5), MessageValues.date("5 juin 2027").all.singleOrNull())
        assertEquals(LocalDate.of(2027, 7, 5), MessageValues.date("5 juil. 2027").all.singleOrNull())
        assertEquals(LocalDate.of(2027, 12, 5), MessageValues.date("05-DIC-2027").all.singleOrNull())
        assertEquals(LocalDate.of(2027, 10, 5), MessageValues.date("5 out 2027").all.singleOrNull())
        assertNull(shared("5 out 2027 people").date)
        assertEquals(LocalDate.of(2027, 2, 5), shared("Bezahlt 5. Februar 2027").date)
    }

    @Test fun `a range of days gives no date`() {
        listOf(
            "12 Jan-15 Jan 2027", "12 - 15 Jan 2027", "12–15 Jan 2027", "12 Jan to 15 Jan 2027",
            "Jan 12-15, 2027", "25/12/2026-31/12/2026",
        ).forEach {
            assertNull(shared("Stay $it EUR 300.00").date, it)
            assertEquals(BigDecimal("300.00"), shared("Stay $it EUR 300.00").amount, it)
            val chips = LayoutBuilder.chips("Stay $it EUR 300.00")
            assertEquals(false, Role.DATE in LayoutBuilder.suggest(chips), it)
        }
    }

    @Test fun `a number is not split between the payee and the amount`() {
        val paid = layout("Paid {payee} {amount} EUR")
        assertNull(MessageLayouts.read(paid, "Paid 1 234,50 EUR"))
        assertNull(MessageLayouts.read(paid.copy(numbers = NumberStyle.COMMA_DECIMAL), "Paid 1 234,50 EUR"))
        assertEquals("Shop12", MessageLayouts.read(paid, "Paid Shop12 500,00 EUR")?.payee)
    }

    @Test fun `an older layout reads a number written the other way when it has one meaning`() {
        fun read(message: String, numbers: NumberStyle, template: String = "Paid {amount} now") = MessageLayouts.read(
            MessageLayout("x", template, currency = "EUR", numbers = numbers), message,
        )?.amount
        assertEquals(BigDecimal("12.50"), read("Paid 12,50 now", NumberStyle.DOT_DECIMAL))
        assertEquals(BigDecimal("12.50"), read("Paid 12.50 now", NumberStyle.COMMA_DECIMAL))
        assertEquals(BigDecimal("1234.50"), read("Paid 1 234.50 now", NumberStyle.DOT_DECIMAL))
        assertNull(read("Paid 1.234 now", NumberStyle.DOT_DECIMAL))
        assertNull(read("Paid 0,500 now", NumberStyle.DOT_DECIMAL))
    }
}
