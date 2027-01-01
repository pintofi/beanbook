package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class MessageValuesTest {
    private val byShape = NumberStyle.BY_SHAPE
    private val dot = NumberStyle.DOT_DECIMAL
    private val comma = NumberStyle.COMMA_DECIMAL

    private fun amount(text: String, style: NumberStyle, currency: String) =
        MessageValues.amount(text, style, currency)?.toPlainString() ?: "-"

    @Test fun `amounts in every style`() {
        // text | shape INR | shape KWD | dot INR | comma INR | dot KWD | comma KWD
        val table = """
            450          | 450        | 450        | 450        | -          | 450        | 450
            450.00       | 450.00     | 450.00     | 450.00     | -          | 450.00     | -
            12,50        | 12.50      | 12.50      | -          | 12.50      | -          | 12.50
            1,234        | 1234       | -          | 1234       | -          | 1234       | 1.234
            1.234        | 1234       | -          | -          | 1234       | 1.234      | 1234
            0.500        | 0.500      | 0.500      | 0.500      | -          | 0.500      | -
            1,234.50     | 1234.50    | 1234.50    | 1234.50    | -          | 1234.50    | -
            1.234,50     | 1234.50    | 1234.50    | -          | 1234.50    | -          | 1234.50
            1,23,456.50  | 123456.50  | 123456.50  | 123456.50  | -          | 123456.50  | -
            1,50,000     | 150000     | 150000     | 150000     | -          | 150000     | -
            1 234,50     | 1234.50    | 1234.50    | -          | -          | -          | -
            1'234.50     | 1234.50    | 1234.50    | -          | -          | -          | -
            1,234,567    | 1234567    | 1234567    | 1234567    | -          | 1234567    | -
            1.234.567,89 | 1234567.89 | 1234567.89 | -          | 1234567.89 | -          | 1234567.89
            1234.567     | 1234.567   | 1234.567   | 1234.567   | -          | 1234.567   | -
        """.trimIndent().lines()
        for (row in table) {
            val cells = row.split('|').map(String::trim)
            val text = cells[0]
            val columns = listOf(byShape, byShape, dot, comma, dot, comma)
                .zip(listOf("INR", "KWD", "INR", "INR", "KWD", "KWD"))
            val got = columns.map { (style, code) -> amount(text, style, code) }
            // A whole number has one reading in every style.
            val expected = if (text == "450") List(6) { "450" } else cells.drop(1)
            assertEquals(expected, got, text)
        }
    }

    @Test fun `spaces, apostrophes and digits of other scripts are the same number`() {
        for (text in listOf("1\u00A0234,50", "1\u202F234,50", "1’234.50")) {
            assertEquals("1234.50", amount(text, byShape, "INR"), text)
        }
        assertEquals("450", amount("٤٥٠", byShape, "INR"))
        assertEquals("450", amount("٤٥٠", dot, "INR"))
    }

    @Test fun `what is not an amount is refused in every style`() {
        val no = listOf(
            "12,34,56", "1.234.50", "1,234,50", "10.12.26", "01.01.27", "1,234 567", "0.00", "-5.00", "5.00-",
            "(5.00)", "₹450", "450 CR", "1.5 lakh", "1e5", "12345.67890", "",
        )
        for (text in no) for (style in NumberStyle.entries) assertEquals("-", amount(text, style, "INR"), text)
    }

    @Test fun `which styles a new layout could use`() {
        assertEquals(listOf(byShape), MessageValues.numberChoices("500", "KWD"))
        assertEquals(listOf(dot, comma), MessageValues.numberChoices("1.500", "KWD"))
        assertEquals(listOf(dot), MessageValues.numberChoices("0.500", "KWD"))
        assertEquals(listOf(byShape), MessageValues.numberChoices("1.500", "EUR"))
        assertEquals(emptyList(), MessageValues.numberChoices("12ab", "EUR"))
        assertEquals(listOf(byShape), MessageValues.numberChoices("1,234", "JPY"))
        assertEquals(listOf(dot, comma), MessageValues.numberChoices("1,234", "BTC"))
    }

    private fun readings(text: String) =
        listOf(DateStyle.BY_SHAPE, DateStyle.DAY_FIRST, DateStyle.MONTH_FIRST).map { MessageLayouts.readDate(text, it) }

    @Test fun `dates with one meaning`() {
        val newYear = LocalDate.of(2027, 1, 1)
        val same = listOf(
            "Jan 01, 2027", "JAN 01,2027", "Jan. 1, 2027", "January 1 2027", "Jan 1st, 2027", "1 Jan 2027",
            "01 January 2027", "01Jan27", "1/Jan/2027", "1st Jan, 2027", "Fri, 01 Jan 2027",
            "Friday, January 1, 2027", "2027-Jan-01", "2027-01-01", "2027/1/1", "2027.01.01", "20270101",
        )
        for (text in same) {
            assertEquals(listOf(newYear, newYear, newYear), readings(text), text)
            assertEquals(listOf(DateStyle.BY_SHAPE), MessageValues.dateChoices(text), text)
        }
        assertEquals(LocalDate.of(2026, 12, 12), MessageLayouts.readDate("12-Dec-26", DateStyle.BY_SHAPE))
        assertEquals(LocalDate.of(2027, 9, 5), MessageLayouts.readDate("Sept 5, 2027", DateStyle.BY_SHAPE))
        assertEquals(LocalDate.of(2028, 2, 29), MessageLayouts.readDate("Feb 29, 2028", DateStyle.BY_SHAPE))
    }

    @Test fun `dates in digits with the day or the month first`() {
        val feb1 = LocalDate.of(2027, 2, 1)
        val jan2 = LocalDate.of(2027, 1, 2)
        val both = listOf(DateStyle.DAY_FIRST, DateStyle.MONTH_FIRST)
        for (text in listOf("01/02/2027", "01-02-27", "01.02.2027")) {
            assertEquals(listOf(null, feb1, jan2), readings(text), text)
            assertEquals(both, MessageValues.dateChoices(text), text)
        }
        // One date either way, but the next message will not be: still asked.
        assertEquals(both, MessageValues.dateChoices("05/05/2027"))
        val christmas = LocalDate.of(2026, 12, 25)
        assertEquals(listOf(christmas, christmas, null), readings("25.12.2026"))
        assertEquals(listOf(christmas, christmas, null), readings("25. 12. 2026"))
        assertEquals(listOf(DateStyle.MONTH_FIRST), MessageValues.dateChoices("02/13/2027"))
    }

    @Test fun `what is not a date is refused`() {
        val unreal = listOf("31-Feb-26", "Feb 29, 2027", "13/13/2027", "2026-13-45")
        val unread = listOf(
            "Jan 01", "01/01", "Jan 2027", "January 27", "Jan 0127", "01012027", "25/12-2026",
            "01 Jan 2027 15:27", "1 janvier 2027", "yesterday",
        )
        for (text in unreal + unread) {
            assertEquals(listOf(null, null, null), readings(text), text)
            assertEquals(emptyList(), MessageValues.dateChoices(text), text)
        }
        for (text in unreal) assertEquals(true, MessageValues.date(text).shaped, text)
        for (text in unread) assertEquals(false, MessageValues.date(text).shaped, text)
        for (style in DateStyle.entries.filter { it.pattern != null }) {
            assertEquals(null, MessageLayouts.readDate("Jan 01, 2027", style), style.name)
            assertEquals(null, MessageLayouts.readDate("12 Dec 2026", style), style.name)
        }
    }

    @Test fun `amounts keep the digits they were written with`() {
        assertEquals(BigDecimal("1234.50"), MessageValues.amount("1,234.50", byShape, "INR"))
    }
}
