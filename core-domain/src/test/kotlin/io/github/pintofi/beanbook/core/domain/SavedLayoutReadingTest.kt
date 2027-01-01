package io.github.pintofi.beanbook.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** What layouts saved by earlier versions read. A change here changes what a person's saved layout does. */
class SavedLayoutReadingTest {
    private fun read(
        template: String,
        message: String,
        numbers: NumberStyle = NumberStyle.DOT_DECIMAL,
        dates: DateStyle = DateStyle.DAY_MONTH_NAME_YEAR,
        currency: String = "INR",
    ): String? = MessageLayouts.read(
        MessageLayout("x", template, currency = currency, numbers = numbers, dates = dates), message,
    )?.let { "${it.amount.toPlainString()}|${it.date ?: "-"}|${it.payee ?: "-"}" }

    @Test fun `what read correctly still reads the same`() {
        val comma = NumberStyle.COMMA_DECIMAL
        assertEquals("1234.50|-|-", read("Paid {amount} now", "Paid 1,234.50 now"))
        assertEquals("123456.50|-|-", read("Paid {amount} now", "Paid 1,23,456.50 now"))
        assertEquals("1234.50|-|-", read("Paid {amount} now", "Paid 1.234,50 now", comma, currency = "EUR"))
        assertEquals("12.50|-|-", read("Paid {amount} now", "Paid 12,50 now", comma, currency = "EUR"))
        assertEquals("1234|-|-", read("Paid {amount} now", "Paid 1,234 now"))
        assertEquals("1.234|-|-", read("Paid {amount} now", "Paid 1.234 now", currency = "KWD"))
        assertEquals("500|-|123 Shop", read("Paid {amount} {payee}", "Paid 500 123 Shop"))
        assertEquals(
            "5.00|2027-01-04|Shop",
            read("{amount} at {payee} on {date}.", "5.00 at Shop on 04-Jan-27."),
        )
        assertEquals(
            "5.00|2027-01-04|-",
            read("{amount} on {date}", "5.00 on 4/1/2027", dates = DateStyle.DAY_MONTH_YEAR_SLASH),
        )
        assertEquals(
            "5.00|2027-04-01|-",
            read("{amount} on {date}", "5.00 on 4/1/2027", dates = DateStyle.MONTH_DAY_YEAR_SLASH),
        )
        assertEquals(
            "5.00|2027-01-04|-",
            read("{amount} on {date} {ignore}", "5.00 on 2027-01-04 ref", dates = DateStyle.YEAR_MONTH_DAY),
        )
    }
}
