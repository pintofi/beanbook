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
        assertNull(ok("1,234 EUR").amount)
        assertNull(ok("1.659 EUR").amount)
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
            "EUR 1 234,50", "\u20AC 2 500", "1 234 EUR", "EUR 1\u00A0234.50",
            "Refund -20.00 EUR", "refund \u221220 EUR", "-\u20AC20", "(20.00 EUR)", "EUR 10-20",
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

    private fun amount(text: String) = ok(text).amount?.toPlainString()

    @Test fun `amounts written with separators are read`() {
        assertEquals("1234.50", amount("1,234.50 EUR"))
        assertEquals("12.50", amount("12,50 EUR"))
        assertEquals("12.50", amount("12,50 €"))
        assertEquals("1234.50", amount("CHF 1'234.50"))
        assertEquals("1234.50", amount("1’234.50 CHF"))
        assertEquals("123456.50", amount("INR 1,23,456.50"))
        assertEquals("450", amount("₹450"))
        assertEquals("5.00", amount("12.12.2026 EUR 5.00"))
    }

    @Test fun `an amount that cannot be told leaves none`() {
        listOf(
            "1,234 INR", "1.659 EUR and 20.00 EUR", "INR 1.5 lakh", "KWD 1.234", "EUR 5,10,20", "Paid \$12.50",
            "Rs.450", "TRY 5", "paid EUR 1,234.50, fee 2.00 EUR", "EUR 5,10,20 and 7 EUR",
        ).forEach { assertNull(it, ok(it).amount) }
    }

    @Test fun `dates in words and digits, and only one clear one`() {
        assertEquals(LocalDate.of(2027, 1, 1), ok("paid on Jan 01, 2027").date)
        assertEquals(LocalDate.of(2026, 12, 12), ok("on 12-Dec-26").date)
        assertEquals(LocalDate.of(2026, 12, 25), ok("on 25/12/2026").date)
        assertEquals(LocalDate.of(2027, 1, 1), ok("at 2027-01-01T14:30").date)
        listOf("on 01/02/2027", "on 25/12/26", "for 5 May 20 people", "ref 20270101", "Jan 01, 2027 and 01/02/2027")
            .forEach { assertNull(it, ok(it).date) }
    }
}
