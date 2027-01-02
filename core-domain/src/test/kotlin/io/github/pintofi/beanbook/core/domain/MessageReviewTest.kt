package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Texts that were once read wrong. */
class MessageReviewTest {
    private fun ok(text: String) = SharedText.read(text) as SharedText.Result.Ok
    private fun read(text: String) = ok(text).let { "${it.amount?.toPlainString() ?: "-"}|${it.date ?: "-"}" }

    @Test fun `a month after an amount does not cut its decimals`() {
        assertEquals("12.50|-", read("Rent EUR 12.50 Jan 2027"))
        assertEquals("450.20|-", read("Paid EUR 450.20 Jan 2027"))
        assertEquals("12.50|-", read("Paid EUR 12,50 Jan 2027"))
    }

    @Test fun `ranges and amounts are not taken for years`() {
        assertNull(ok("Hotel Jan 12-15, 2027 EUR 300.00").date)
        assertEquals("2000.00|-", read("On 5 Jan 2000.00 EUR paid"))
        assertEquals("2000|-", read("Paid EUR 2000 Mar 12"))
        assertNull(ok("25/12/2026-31/12/2026").date)
        assertNull(MessageLayouts.readDate("Jan 12-15", DateStyle.BY_SHAPE))
        assertNull(MessageLayouts.readDate("12 Jan-15", DateStyle.BY_SHAPE))
        assertEquals(LocalDate.of(2027, 1, 1), MessageLayouts.readDate("Jan-01-27", DateStyle.BY_SHAPE))
        assertEquals(LocalDate.of(2027, 1, 1), MessageLayouts.readDate("1 Jan 27", DateStyle.BY_SHAPE))
    }

    @Test fun `prices and rates are not amounts`() {
        listOf("Diesel 0.859 EUR", "Rate 1.0834 USD", "1234.567 EUR").forEach { assertNull(ok(it).amount, it) }
    }

    @Test fun `a symbol after an amount does not take the next number`() {
        listOf("450.00 ₹ 3 items", "12,50 ₹ 15:27", "12,50 € 15:27").forEach {
            assertNull(ok(it).amount?.takeIf { n -> n.compareTo(BigDecimal("15")) <= 0 }, it)
        }
    }

    @Test fun `an amount that cannot be read blocks the other one`() {
        listOf("EUR 1 234.50 paid, fee 2.00 EUR", "Paid -500.00 EUR, fee 2.00 EUR")
            .forEach { assertNull(ok(it).amount, it) }
    }

    @Test fun `two currencies around the amount give none`() {
        val chips = LayoutBuilder.chips("Converted 100 USD 92.50 EUR")
        assertNull(MessageCurrency.beside(chips, LayoutBuilder.suggest(chips)))
    }

    @Test fun `a saved layout still ends its amount at a comma that is not part of it`() {
        val layout = MessageLayout("x", "Amt {amount},{ignore}", currency = "INR")
        assertEquals(BigDecimal("450.00"), MessageLayouts.read(layout, "Amt 450.00,12345")?.amount)
    }

    @Test fun `an older style never takes the front of a number it cannot read`() {
        fun read(template: String, message: String, numbers: NumberStyle) = MessageLayouts.read(
            MessageLayout("x", template, currency = "EUR", numbers = numbers), message,
        )?.amount
        assertNull(read("Sent {amount}.", "Sent 12.50.", NumberStyle.COMMA_DECIMAL))
        assertNull(read("Amt {amount},{ignore}", "Amt 450,50", NumberStyle.DOT_DECIMAL))
        assertNull(read("Amt {amount},{ignore}", "Amt 450,50,Shop", NumberStyle.DOT_DECIMAL))
    }

    @Test fun `long texts full of currencies are read quickly`() {
        val start = System.nanoTime()
        listOf("€", "1EUR ", "1 ", "12 Jan ", "2027-").forEach { SharedText.read(it.repeat(10_000 / it.length)) }
        assertEquals(true, System.nanoTime() - start < 3_000_000_000)
    }

    // The readings of saved layouts that stop or change on purpose.
    @Test fun `readings a bank cannot have meant are no longer taken`() {
        fun saved(template: String, message: String, numbers: NumberStyle = NumberStyle.DOT_DECIMAL) =
            MessageLayouts.read(MessageLayout("x", template, currency = "EUR", numbers = numbers), message)?.amount
        assertEquals(BigDecimal("12.50"), saved("Paid {amount} now", "Paid 12,50 now"))
        assertNull(saved("Paid {amount} now", "Paid 0,500 now"))
        assertNull(saved("Paid {amount} now", "Paid 1.234 now"))
        assertNull(saved("Paid {amount} {payee}", "Paid 1 234.50 Shop"))
        assertEquals(BigDecimal("12.50"), saved("Sent {amount}.", "Sent 12.50."))
    }
}
