package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LayoutBuilderTest {
    private val sample =
        "Rs.450.00 debited from a/c **1234 on 12-Dec-26 to VPA zomato@upi Ref 998877. Not you? Call us."

    @Test fun `a number is a piece of its own`() {
        val pieces = LayoutBuilder.chips("Rs.450.00 on 12-Dec-26 a/c **1234").map { it.text }
        assertEquals(listOf("Rs.", "450.00", "on", "12", "-Dec-", "26", "a/c", "**", "1234"), pieces)
    }

    @Test fun `only the first piece of a word has a space before it`() {
        val spaces = LayoutBuilder.chips("Rs.450.00 on 12-Dec-26").map { it.spaceBefore }
        assertEquals(listOf(false, false, true, true, false, false), spaces)
    }

    @Test fun `the first guess finds the amount and the date and skips other numbers`() {
        val chips = LayoutBuilder.chips(sample)
        val roles = LayoutBuilder.suggest(chips)
        fun roleOf(text: String) = roles[chips.indexOfFirst { it.text == text }]
        assertEquals(Role.AMOUNT, roleOf("450.00"))
        assertEquals(Role.DATE, roleOf("-Dec-"))
        assertEquals(Role.SKIP, roleOf("1234"))
        assertEquals(Role.SKIP, roleOf("998877"))
        assertEquals(Role.TEXT, roleOf("debited"))
    }

    @Test fun `marking the payee gives a layout that reads the sample and the next message`() {
        val chips = LayoutBuilder.chips(sample)
        val roles = LayoutBuilder.suggest(chips).toMutableList()
        roles[chips.indexOfFirst { it.text == "zomato@upi" }] = Role.PAYEE
        val layout = assertNotNull(
            LayoutBuilder.layout("HDFC UPI", chips, roles, Direction.OUT, "inr", "Assets:Bank:HDFC"),
        )
        assertEquals(
            "Rs.{amount} debited from a/c {ignore} on {date} to VPA {payee} Ref {ignore} Not you? Call us.",
            layout.template,
        )
        assertEquals("INR", layout.currency)

        val first = assertNotNull(MessageLayouts.read(layout, sample))
        assertEquals(BigDecimal("450.00"), first.amount)
        assertEquals(LocalDate.of(2026, 12, 12), first.date)
        assertEquals("zomato@upi", first.payee)

        val next = "Rs.1,299.00 debited from a/c **5678 on 03-Jan-27 to VPA swiggy@upi Ref 123456. Not you? Call us."
        val second = assertNotNull(MessageLayouts.read(layout, next))
        assertEquals(BigDecimal("1299.00"), second.amount)
        assertEquals("swiggy@upi", second.payee)
    }

    @Test fun `neighbours with the same mark become one blank`() {
        val chips = LayoutBuilder.chips("Paid Rs.10.00 to Big Bazaar Mall today")
        val roles = MutableList(chips.size) { Role.TEXT }
        roles[chips.indexOfFirst { it.text == "10.00" }] = Role.AMOUNT
        listOf("Big", "Bazaar", "Mall").forEach { roles[chips.indexOfFirst { c -> c.text == it }] = Role.PAYEE }
        assertEquals("Paid Rs.{amount} to {payee} today", LayoutBuilder.assemble(chips, roles)?.template)
    }

    @Test fun `no amount, or two blanks with nothing between them, is no layout`() {
        val chips = LayoutBuilder.chips("Debit 10.00 99")
        assertNull(LayoutBuilder.assemble(chips, List(chips.size) { Role.TEXT }))
        val touching = LayoutBuilder.chips("Pay 450.00x12")
        val roles = listOf(Role.TEXT, Role.AMOUNT, Role.PAYEE, Role.TEXT)
        assertNull(LayoutBuilder.layout("x", touching, roles, Direction.OUT, "INR", ""))
    }

    @Test fun `a date that is not a date stops the layout`() {
        val chips = LayoutBuilder.chips("Paid 10.00 on 31-Feb-26 here")
        val roles = MutableList(chips.size) { Role.TEXT }
        roles[1] = Role.AMOUNT
        (3..5).forEach { roles[it] = Role.DATE }
        assertNull(LayoutBuilder.layout("x", chips, roles, Direction.OUT, "INR", ""))
    }

    @Test fun `the number style follows the amount`() {
        assertEquals(NumberStyle.DOT_DECIMAL, LayoutBuilder.numberStyleFor("1,23,456.50"))
        assertEquals(NumberStyle.COMMA_DECIMAL, LayoutBuilder.numberStyleFor("1.234,50"))
        assertNull(LayoutBuilder.numberStyleFor("12ab"))
    }

    @Test fun `a card message that ends in a blank reads back`() {
        val text = "Rs.99.50 spent on card ending 4321 at AMAZON on 15-Dec-26. Avl bal Rs.1000.00"
        val chips = LayoutBuilder.chips(text)
        val roles = LayoutBuilder.suggest(chips).toMutableList()
        roles[chips.indexOfFirst { it.text == "AMAZON" }] = Role.PAYEE
        val layout = assertNotNull(LayoutBuilder.layout("Card spend", chips, roles, Direction.OUT, "USD", ""))
        assertEquals(
            "Rs.{amount} spent on card ending {ignore} at {payee} on {date}. Avl bal {ignore}",
            layout.template,
        )
        assertNotNull(MessageLayouts.read(layout, text))
    }

    @Test fun `one layout fits messages whose day, time and shop change`() {
        val a = "Alert: card 1111-2***3333 was used for EUR 1,111.00 on 18-Dec-26 at 15:27:21 at SHOP ONE TOWN XX."
        val b = "Alert: card 1111-2***3333 was used for EUR 222.00 on 4-Dec-26 at 23:01:11 at SHOP TWO TOWN XX."
        val c = "Alert: card 1111-2***3333 was used for EUR 3,333.00 on 18-Nov-26 at 17:46:28 at SHOP THREE TOWN XX."
        for (from in listOf(a, b, c)) {
            val chips = LayoutBuilder.chips(from)
            val roles = LayoutBuilder.suggest(chips).toMutableList()
            for (i in chips.indexOfLast { it.text == "at" } + 1 until chips.size) roles[i] = Role.PAYEE
            val layout = assertNotNull(LayoutBuilder.layout("Card", chips, roles, Direction.OUT, "EUR", ""))
            assertEquals(BigDecimal("1111.00"), MessageLayouts.read(layout, a)?.amount)
            assertEquals(BigDecimal("222.00"), MessageLayouts.read(layout, b)?.amount)
            assertEquals(LocalDate.of(2026, 12, 4), MessageLayouts.read(layout, b)?.date)
            assertEquals(BigDecimal("3333.00"), MessageLayouts.read(layout, c)?.amount)
            assertEquals("SHOP THREE TOWN XX", MessageLayouts.read(layout, c)?.payee)
        }
    }

    @Test fun `a day or month may be written with one digit or two`() {
        assertEquals(LocalDate.of(2026, 12, 4), MessageLayouts.readDate("4-Dec-26", DateStyle.DAY_MONTH_NAME_YEAR))
        assertEquals(LocalDate.of(2026, 12, 4), MessageLayouts.readDate("04-Dec-26", DateStyle.DAY_MONTH_NAME_YEAR))
        assertEquals(LocalDate.of(2026, 3, 4), MessageLayouts.readDate("4/3/2026", DateStyle.DAY_MONTH_YEAR_SLASH))
        assertNull(MessageLayouts.readDate("32-Dec-26", DateStyle.DAY_MONTH_NAME_YEAR))
    }

    @Test fun `a message with stars, a time and a reference that change reads back with a template of blanks`() {
        val a = "EUR 444.00 paid to Sam Example from acct **1111 on 14-Dec-26 18:14:41 ref QQ1234567Zxxxxx"
        val b = "EUR 1555 paid to Pat Sample from acct *2222 on 04-Dec-26 15:56 ref QQ7654321Yxxxxx"
        val chips = LayoutBuilder.chips(a)
        val roles = LayoutBuilder.suggest(chips).toMutableList()
        for (word in listOf("Sam", "Example")) roles[chips.indexOfFirst { it.text == word }] = Role.PAYEE
        val layout = assertNotNull(LayoutBuilder.layout("Paid", chips, roles, Direction.OUT, "EUR", ""))
        assertEquals("EUR {amount} paid to {payee} from acct {ignore} on {date} {ignore} ref {ignore}", layout.template)
        assertEquals(BigDecimal("444.00"), MessageLayouts.read(layout, a)?.amount)
        val other = MessageLayouts.read(layout, b)
        assertEquals(BigDecimal("1555"), other?.amount?.stripTrailingZeros()?.let { BigDecimal(it.toPlainString()) })
        assertEquals("Pat Sample", other?.payee)
        assertEquals(LocalDate.of(2026, 12, 4), other?.date)
    }

    @Test fun `a saved template comes back as the same template`() {
        val template = "Rs.{amount} spent at {payee} on {date}. Ref {ignore}"
        val (chips, roles) = LayoutBuilder.fromTemplate(template)
        assertEquals(template, LayoutBuilder.assemble(chips, roles)?.template)
        assertEquals(Role.AMOUNT, roles[1])
    }

    @Test fun `an account that is not a full name is not saved`() {
        val chips = LayoutBuilder.chips("Rs.99.50 spent at SHOP")
        val roles = LayoutBuilder.suggest(chips)
        fun make(account: String) =
            LayoutBuilder.layout("Spend", chips, roles, Direction.OUT, "USD", account)
        assertNotNull(make(""))
        assertNotNull(make("Assets:Bank"))
        assertNull(make("Bank"))
        assertNull(make("Assets: Bank"))
    }

    @Test fun `editing keeps the styles and the switch and changes what was asked`() {
        val original = MessageLayout(
            "Old", "Rs.{amount} at {payee}", currency = "USD", numbers = NumberStyle.COMMA_DECIMAL, enabled = false,
        )
        val (chips, roles) = LayoutBuilder.fromTemplate(original.template)
        val newRoles = roles.toMutableList().also { it[chips.lastIndex] = Role.SKIP }
        val edited = LayoutBuilder.edited(original, "New", chips, newRoles, Direction.IN, "EUR", "Assets:Bank")
        assertEquals(
            original.copy(
                name = "New", template = "Rs.{amount} at {ignore}", direction = Direction.IN, currency = "EUR",
                bankAccount = "Assets:Bank",
            ),
            edited,
        )
        assertNull(LayoutBuilder.edited(original, "New", chips, newRoles, Direction.IN, "EUR", "Bank"))
    }
}
