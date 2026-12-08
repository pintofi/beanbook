package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedTextTest {

    private fun ok(text: String) = SharedText.read(text) as SharedText.Result.Ok

    @Test fun `one date and one amount with a code are taken`() {
        val r = ok("Card payment of 12.50 EUR at Corner grocer on 2026-09-12.")
        assertEquals(LocalDate.of(2026, 9, 12), r.date)
        assertEquals(BigDecimal("12.50"), r.amount)
        assertEquals("EUR", r.currency)
    }

    @Test fun `a symbol and a code before the number are read`() {
        assertEquals("EUR", ok("Paid €8.20 to Bakery").currency)
        assertEquals("GBP", ok("Paid £8 to Bakery").currency)
        assertEquals(BigDecimal("30"), ok("Total USD 30").amount)
    }

    @Test fun `two different amounts or dates are left out`() {
        val r = ok("12.50 EUR paid, balance 340.00 EUR, 2026-09-12 and 2026-09-13")
        assertNull(r.amount)
        assertNull(r.date)
    }

    @Test fun `the same amount twice is still one amount`() {
        assertEquals(BigDecimal("12.50"), ok("12.50 EUR charged, 12.5 EUR in total").amount)
    }

    @Test fun `a number with a comma or no currency is not guessed`() {
        assertNull(ok("1,234.50 EUR").amount)
        assertNull(ok("12,50 EUR").amount)
        assertNull(ok("Total 12.50").amount)
        assertNull(ok("THE 5 items").amount)
        assertNull(ok("Paid $12.50").amount)
    }

    @Test fun `an impossible date is left out`() {
        assertNull(ok("on 2026-13-45").date)
    }

    @Test fun `the description is one line and capped`() {
        val r = ok("line one\n\n  line   two " + "x".repeat(500))
        assertTrue(r.description.startsWith("line one line two "))
        assertEquals(300, r.description.length)
    }

    @Test fun `empty, huge and binary text is refused`() {
        assertTrue(SharedText.read(null) is SharedText.Result.Refused)
        assertTrue(SharedText.read("   ") is SharedText.Result.Refused)
        assertTrue(SharedText.read("a".repeat(SharedText.MAX_CHARS + 1)) is SharedText.Result.Refused)
        assertTrue(SharedText.read("ab\u0000cd") is SharedText.Result.Refused)
    }

    @Test fun `grouped or signed numbers are not guessed`() {
        listOf(
            "EUR 1 234,50", "\u20AC 2 500", "1 234 EUR", "EUR 1\u00A0234.50", "CHF 1'234.50", "1'234.50 CHF",
            "CHF 1\u2019234.50", "Refund -20.00 EUR", "refund \u221220 EUR", "-\u20AC20", "(20.00 EUR)", "EUR 10-20",
        ).forEach { assertNull(it, ok(it).amount) }
    }

    @Test fun `a plain amount next to a date is still taken`() {
        assertEquals(BigDecimal("12.50"), ok("EUR 12.50 on 2026-09-12").amount)
        assertEquals(BigDecimal("30"), ok("USD 30 for 3 items").amount)
    }

    @Test fun `invisible format characters are refused`() {
        assertTrue(SharedText.read("pay \u202Eevil").let { it is SharedText.Result.Refused })
        assertTrue(SharedText.read("a\u200Bb").let { it is SharedText.Result.Refused })
    }
}
