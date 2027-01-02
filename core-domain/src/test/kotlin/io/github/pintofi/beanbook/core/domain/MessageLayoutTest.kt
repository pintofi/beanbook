package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MessageLayoutTest {

    private val upi = MessageLayout(
        name = "HDFC UPI",
        template = "Rs.{amount} debited from a/c **{ignore} on {date} to VPA {payee} Ref {ignore}",
        currency = "INR",
        bankAccount = "Assets:Bank:HDFC",
    )
    private val sms =
        "Rs.1,23,456.50 debited from a/c **1234 on 12-Dec-26 to VPA zomato@upi Ref 998877. Not you? Call us."

    @Test fun `a message that fits gives its amount, date and payee`() {
        val got = assertNotNull(MessageLayouts.read(upi, sms))
        assertEquals(BigDecimal("123456.50"), got.amount)
        assertEquals(LocalDate.of(2026, 12, 12), got.date)
        assertEquals("zomato@upi", got.payee)
    }

    @Test fun `case and runs of space do not matter, and greetings and footers are allowed`() {
        val loose = "Dear customer,   RS.450.00  DEBITED FROM A/C **9 ON 01-JAN-27 to vpa Shop Ref 1\nThanks"
        val got = assertNotNull(MessageLayouts.read(upi, loose))
        assertEquals(BigDecimal("450.00"), got.amount)
        assertEquals(LocalDate.of(2027, 1, 1), got.date)
    }

    @Test fun `a message the layout does not describe gives nothing`() {
        assertNull(MessageLayouts.read(upi, "Your OTP is 123456. Do not share it."))
        assertNull(MessageLayouts.read(upi, "Rs.450.00 credited to a/c **1234 on 12-Dec-26"))
    }

    @Test fun `an amount that is not a clean number gives nothing, never a guess`() {
        assertNull(MessageLayouts.read(upi, sms.replace("1,23,456.50", "12ab.50")))
        assertNull(MessageLayouts.read(upi, sms.replace("1,23,456.50", "-5.00")))
        assertNull(MessageLayouts.read(upi, sms.replace("1,23,456.50", "0.00")))
    }

    @Test fun `a date that does not exist gives nothing`() {
        assertNull(MessageLayouts.read(upi, sms.replace("12-Dec-26", "31-Feb-26")))
        assertNull(MessageLayouts.read(upi, sms.replace("12-Dec-26", "yesterday")))
    }

    @Test fun `comma-decimal numbers are read in their own style`() {
        val layout = MessageLayout(
            "EU", "Paid {amount} EUR to {payee}", currency = "EUR", numbers = NumberStyle.COMMA_DECIMAL,
        )
        assertEquals(BigDecimal("1234.50"), MessageLayouts.read(layout, "Paid 1.234,50 EUR to Bakery")?.amount)
        // Written the other way, and with one meaning only.
        val other = MessageLayouts.read(layout, "Paid 1,234.50 EUR to Bakery")
        assertEquals(BigDecimal("1234.50"), other?.amount)
    }

    @Test fun `a blank at the end takes the rest and the payee loses trailing punctuation`() {
        val layout = MessageLayout("Card", "Spent INR {amount} at {payee}", currency = "INR")
        assertEquals("Big Bazaar", MessageLayouts.read(layout, "Spent INR 99.00 at Big Bazaar.")?.payee)
    }

    @Test fun `a message with no payee blank still reads`() {
        val layout = MessageLayout("Plain", "Debit of INR {amount}", currency = "INR")
        val got = assertNotNull(MessageLayouts.read(layout, "Debit of INR 10"))
        assertNull(got.payee)
        assertNull(got.date)
    }

    @Test fun `the first layout that fits wins and a switched-off layout is skipped`() {
        val off = upi.copy(name = "off", enabled = false)
        val hit = MessageLayouts.firstMatch(listOf(off, upi), sms)
        assertEquals("HDFC UPI", hit?.first?.name)
        assertNull(MessageLayouts.firstMatch(listOf(off), sms))
    }

    @Test fun `a template needs one amount and text between blanks`() {
        assertNotNull(MessageLayouts.cleanTemplate("Rs {amount} to {payee}"))
        assertNull(MessageLayouts.cleanTemplate("Rs to {payee}"))
        assertNull(MessageLayouts.cleanTemplate("{amount} {amount} x"))
        assertNull(MessageLayouts.cleanTemplate("{amount}{payee}"))
        assertNull(MessageLayouts.cleanTemplate("Rs {amount} {oops}"))
        assertNull(MessageLayouts.cleanTemplate("x".repeat(MessageLayouts.MAX_TEMPLATE + 1) + "{amount}"))
    }

    @Test fun `a debit is a positive expense side and a credit the other way round`() {
        val match = LayoutMatch(BigDecimal("450.00"), "Zomato", LocalDate.of(2026, 12, 12))
        val out = MessageLayouts.toDraft(upi, match, LocalDate.of(2026, 1, 1))
        assertEquals("2026-12-12", out.date)
        assertEquals("Zomato", out.payee)
        assertEquals("HDFC UPI", out.narration)
        assertEquals(listOf("", "Assets:Bank:HDFC"), out.postings.map { it.account })
        assertEquals(listOf(BigDecimal("450.00"), BigDecimal("-450.00")), out.postings.map { it.amount?.number })
        val credit = upi.copy(direction = Direction.IN)
        val back = MessageLayouts.toDraft(credit, match.copy(date = null), LocalDate.of(2026, 1, 1))
        assertEquals("2026-01-01", back.date)
        assertEquals(BigDecimal("-450.00"), back.postings.first().amount?.number)
    }

    @Test fun `without a bank account there is one posting`() {
        val none = LayoutMatch(BigDecimal.ONE, null, null)
        val draft = MessageLayouts.toDraft(upi.copy(bankAccount = ""), none, LocalDate.now())
        assertEquals(1, draft.postings.size)
    }

    @Test fun `a layout without a currency cannot make a draft`() {
        assertFailsWith<IllegalArgumentException> {
            MessageLayouts.toDraft(upi.copy(currency = ""), LayoutMatch(BigDecimal.ONE, null, null), LocalDate.now())
        }
    }

    @Test fun `a very long message is refused quickly`() {
        val long = "Rs.1.00 debited " + "a ".repeat(MessageLayouts.MAX_MESSAGE)
        val started = System.nanoTime()
        assertNull(MessageLayouts.read(upi, long))
        assertTrue((System.nanoTime() - started) < 1_000_000_000L)
    }

    @Test fun `the worst case for a repeated text stays fast`() {
        val layout = MessageLayout("Rep", "a {ignore} a {ignore} a {ignore} a {ignore} a {amount} b", currency = "INR")
        val text = "a ".repeat(4_900) + "z"
        val started = System.nanoTime()
        assertNull(MessageLayouts.read(layout, text))
        assertTrue((System.nanoTime() - started) < 1_000_000_000L)
    }

    @Test fun `names and currencies are cleaned`() {
        assertEquals("My bank", MessageLayouts.cleanName("  My   bank "))
        assertNull(MessageLayouts.cleanName(""))
        assertNull(MessageLayouts.cleanName("bad\u0000name"))
        assertEquals("INR", MessageLayouts.cleanCurrency(" inr "))
        assertNull(MessageLayouts.cleanCurrency(""))
        assertNull(MessageLayouts.cleanCurrency("Rs ."))
    }

    @Test fun `a short word in the template is a whole word in the message`() {
        val layout = MessageLayout(
            name = "Card",
            template = "Rs.{amount} spent at {payee} on {date}. Bal {ignore}",
            currency = "USD",
            dates = DateStyle.DAY_MONTH_NAME_YEAR,
        )
        val match = MessageLayouts.read(layout, "Rs.9.50 spent at AMAZON on 15-Dec-26. Bal 10.00")
        assertEquals("AMAZON", match?.payee)
        assertEquals(LocalDate.of(2026, 12, 15), match?.date)
    }
}
