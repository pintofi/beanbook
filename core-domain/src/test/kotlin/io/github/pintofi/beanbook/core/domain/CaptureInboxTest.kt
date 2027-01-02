package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptureInboxTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_800_000_000_000L

    private fun item(
        id: String,
        at: Long = now,
        amount: String = "450.00",
        date: LocalDate? = LocalDate.of(2026, 12, 12),
    ) =
        CapturedEntry(
            id, "main", at, "HDFC UPI", Direction.OUT, "INR", "Assets:Bank:HDFC", BigDecimal(amount), "zomato@upi",
            date,
        )

    @Test fun `a date with the month first is taken, and a comma is not read as thousands`() {
        val dated = MessageLayout(
            "Card", "Rs.{amount} on {date} {ignore}", currency = "INR", numbers = NumberStyle.BY_SHAPE,
            dates = DateStyle.BY_SHAPE,
        )
        val read = CaptureInbox.read("Rs.99.50 on Jan 01, 2027 15:27", listOf("a" to listOf(dated)), now, "x")
        assertEquals(LocalDate.of(2027, 1, 1), read?.date)
        val point = MessageLayout("Old", "Paid {amount} EUR", currency = "EUR")
        val comma = CaptureInbox.read("Paid 12,50 EUR", listOf("a" to listOf(point)), now, "y")
        assertEquals(BigDecimal("12.50"), comma?.amount)
    }

    @Test fun `a message is read with the first project whose layout fits`() {
        val layout = MessageLayout("Card", "Rs.{amount} spent at {payee}", currency = "INR")
        val other = MessageLayout("Other", "Paid {amount}", currency = "USD")
        val read = CaptureInbox.read(
            "Rs.99.50 spent at AMAZON", listOf("a" to listOf(other), "b" to listOf(layout)), now, "x",
        )
        assertNotNull(read)
        assertEquals("b", read.projectId)
        assertEquals("AMAZON", read.payee)
        assertEquals(BigDecimal("99.50"), read.amount)
        assertNull(CaptureInbox.read("hello", listOf("b" to listOf(layout)), now, "y"))
    }

    @Test fun `the same transaction within fifteen minutes is kept once, a later one is not a repeat`() {
        val first = item("1")
        val again = item("2", at = now + 10 * 60 * 1000)
        assertEquals(listOf(first), CaptureInbox.add(listOf(first), again, now + 10 * 60 * 1000))
        val later = item("3", at = now + 16 * 60 * 1000)
        assertEquals(2, CaptureInbox.add(listOf(first), later, later.receivedAt).size)
        assertFalse(CaptureInbox.isRepeat(listOf(first), item("4", amount = "451.00")))
        assertTrue(CaptureInbox.isRepeat(listOf(first), item("5", amount = "450")))
    }

    @Test fun `what is older than a week goes and at most twenty are kept, newest first`() {
        val items = (1..25).map { item("$it", at = now - it * 1000L, amount = "$it") } + item("old", at = now - 8 * day)
        val kept = CaptureInbox.tidy(items, now)
        assertEquals(20, kept.size)
        assertEquals("1", kept.first().id)
        assertTrue(kept.none { it.id == "old" })
    }

    @Test fun `the draft has the amount on a first posting with no account and the bank on the other`() {
        val draft = CaptureInbox.toDraft(item("1"), ZoneOffset.UTC)
        assertEquals("2026-12-12", draft.date)
        assertEquals("zomato@upi", draft.payee)
        assertEquals("HDFC UPI", draft.narration)
        assertEquals(listOf("", "Assets:Bank:HDFC"), draft.postings.map { it.account })
        val undated = CaptureInbox.toDraft(item("2", date = null), ZoneOffset.UTC)
        assertEquals("2027-01-15", undated.date)
    }
}
