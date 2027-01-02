package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LayoutCheckTest {
    private val newYear = LocalDate.of(2027, 1, 1)

    private fun guess(message: String) = LayoutBuilder.chips(message).let { it to LayoutBuilder.suggest(it) }

    /** Marks the pieces with these texts, the first of each. */
    private fun marked(message: String, vararg marks: Pair<Role, List<String>>): Pair<List<Chip>, List<Role>> {
        val chips = LayoutBuilder.chips(message)
        val roles = MutableList(chips.size) { Role.TEXT }
        for ((role, texts) in marks) {
            var from = 0
            for (text in texts) {
                val at = (from until chips.size).first { chips[it].text == text }
                roles[at] = role
                from = at + 1
            }
        }
        return chips to roles
    }

    private fun problems(pair: Pair<List<Chip>, List<Role>>, currency: String = "INR") =
        LayoutCheck.check(pair.first, pair.second, currency).problems

    @Test fun `the first guess makes a layout that reads its own message`() {
        // No year in the message: the last 1 January.
        val lastNewYear = MessageValues.noYear("1 Jan", LocalDate.now()).dayFirst
        val cases = listOf(
            Triple("INR 450.00 paid to Corner Shop on Jan 01, 2027 15:27:10 ref AB12", "450.00", newYear),
            Triple("INR 450.00 paid on Jan 01, 2027, ref 12", "450.00", newYear),
            Triple("Paid INR 450.00 on Jan 01, 2027.", "450.00", newYear),
            Triple("Paid INR 450.00 on Jan 01, 2027", "450.00", newYear),
            Triple("On Fri, 01 Jan 2027 at 10:15 you paid 1 234,50 EUR at Shop", "1234.50", newYear),
            Triple("Spent on 25.12.26 EUR 12,50", "12.50", LocalDate.of(2026, 12, 25)),
            Triple("Sent 12.50.", "12.50", null),
            Triple("INR 450.00 paid on Jan 01 15:27 ref", "450.00", lastNewYear),
            Triple("INR 450.00 paid on 01 Jan 15:27 ref", "450.00", lastNewYear),
            Triple("Paid 12.50 123 Shop", "12.50", null),
            Triple("Paid at 2027-01-01T14:30:00 EUR 5.00 now", "5.00", newYear),
        )
        for ((message, amount, date) in cases) {
            val (chips, roles) = guess(message)
            val layout = assertNotNull(
                LayoutBuilder.layout("x", chips, roles, Direction.OUT, "INR", ""),
                "$message: ${LayoutCheck.check(chips, roles, "INR").problems}",
            )
            val read = assertNotNull(MessageLayouts.read(layout, message), "$message with ${layout.template}")
            assertEquals(BigDecimal(amount), read.amount, message)
            assertEquals(date, read.date, message)
        }
    }

    @Test fun `a layout made from one month reads the next, and not a date without a year`() {
        val (chips, roles) = guess("INR 450.00 paid to Corner Shop on Jan 01, 2027 15:27:10 ref AB12")
        val layout = assertNotNull(LayoutBuilder.layout("x", chips, roles, Direction.OUT, "INR", ""))
        val june = "INR 450.00 paid to Corner Shop on June 01, 2027 09:00:00 ref ZZ9"
        assertEquals(LocalDate.of(2027, 6, 1), MessageLayouts.read(layout, june)?.date)
        assertNull(MessageLayouts.read(layout, "INR 450.00 paid to Corner Shop on Jan 01 15:27:10 ref AB12"))
    }

    @Test fun `a spaced number is not cut or joined to its neighbour`() {
        fun read(template: String, message: String, style: NumberStyle = NumberStyle.BY_SHAPE) =
            MessageLayouts.read(MessageLayout("x", template, currency = "EUR", numbers = style), message)?.amount
        assertNull(read("{payee} {amount} EUR", "Shop 7 500 EUR"))
        assertNull(read("{payee} {amount}", "Shop 7 500"))
        assertNull(read("Paid {amount} {payee}", "Paid 1 234.50 Shop"))
        assertNull(read("Paid {amount} {payee}", "Paid 500 123 Shop"))
        assertNull(read("Paid {amount} {payee}", "Paid 1.5 lakh Shop"))
        assertEquals(BigDecimal("500"), read("Paid {amount} {payee}", "Paid 500 1234 Shop"))
        val dot = NumberStyle.DOT_DECIMAL
        assertNull(read("Paid {amount} {payee}", "Paid 1 234.500 Shop", dot))
        assertNull(read("Paid {amount} {payee}", "Paid 1 234 567.50 Shop", dot))
        assertEquals(BigDecimal("500"), read("Paid {amount} {payee}", "Paid 500 123 Shop", dot))
    }

    @Test fun `a debit layout does not read a credit or a minus`() {
        val (chips, roles) = guess("Rs.450.00 Dr at Shop")
        val layout = assertNotNull(LayoutBuilder.layout("x", chips, roles, Direction.OUT, "INR", ""))
        assertNull(MessageLayouts.read(layout, "Rs.450.00 Cr at Shop"))
        assertNull(MessageLayouts.read(layout, "Rs.-450.00 Dr at Shop"))
    }

    private fun one(pair: Pair<List<Chip>, List<Role>>, role: Role?, why: Why, currency: String = "INR") {
        val got = problems(pair, currency)
        assertEquals(listOf(role to why), got.map { it.role to it.why }, got.toString())
    }

    @Test fun `each problem names its part`() {
        val a = Role.AMOUNT
        val d = Role.DATE
        val p = Role.PAYEE
        one(marked("Paid 5.00 and 6.00", a to listOf("5.00", "6.00")), a, Why.TWO_PLACES)
        one(marked("Paid xx now", a to listOf("xx")), a, Why.NOT_READ)
        one(marked("Paid 0.00 now", a to listOf("0.00")), a, Why.ZERO)
        one(marked("Paid Rs.1.5 lakh now", a to listOf("1.5")), a, Why.WORDS)
        one(marked("Paid 1 234,50 EUR", a to listOf("1")), a, Why.PART, "EUR")
        one(marked("Paid 1 234,50 EUR", a to listOf("234,50")), a, Why.PART, "EUR")
        one(marked("Paid 1.500 now", a to listOf("1.500")), a, Why.CHOOSE, "KWD")
        fun dated(message: String, vararg date: String) = marked(message, a to listOf("5.00"), d to date.toList())
        one(dated("5.00 on 31-Feb-26 x", "31", "-Feb-", "26"), d, Why.NOT_REAL)
        one(dated("5.00 on Jan 01 15:27", "Jan", "01", "15"), d, Why.NOT_READ)
        one(dated("5.00 on 01/02/2027 x", "01", "/", "02", "/", "2027"), d, Why.CHOOSE)
        val shop = "Paid 5.00 to Shop on Main on Jan 01, 2027"
        val date = listOf("Jan", "01", ",", "2027")
        val stops = marked(shop, a to listOf("5.00"), p to listOf("Shop", "on", "Main"), d to date)
        one(stops, p, Why.STOPS_EARLY)
        assertEquals("on", problems(stops).single().word)
    }

    @Test fun `an answer makes the layout, in the style it names`() {
        val (chips, roles) = guess("EUR 5.00 on 01/02/2027")
        assertNull(LayoutBuilder.layout("x", chips, roles, Direction.OUT, "EUR", ""))
        val first = LocalDate.of(2027, 2, 1)
        val second = LocalDate.of(2027, 1, 2)
        for ((style, day) in listOf(DateStyle.DAY_FIRST to first, DateStyle.MONTH_FIRST to second)) {
            val layout = assertNotNull(LayoutBuilder.layout("x", chips, roles, Direction.OUT, "EUR", "", dates = style))
            assertEquals(style, layout.dates)
            assertEquals(day, MessageLayouts.read(layout, "EUR 5.00 on 01/02/2027")?.date)
        }
    }

    @Test fun `tapping one piece of a spaced number marks all of it, and punctuation joins`() {
        val chips = LayoutBuilder.chips("Paid 1 234,50 EUR on Jan 01, 2027")
        val none = List(chips.size) { Role.TEXT }
        for (piece in listOf("1", "234,50")) {
            val roles = LayoutBuilder.tap(chips, none, chips.indexOfFirst { it.text == piece }, Role.AMOUNT)
            assertEquals("1 234,50", LayoutCheck.marked(chips, roles, Role.AMOUNT))
        }
        var roles = none
        for (piece in listOf("Jan", "01", "2027")) {
            roles = LayoutBuilder.tap(chips, roles, chips.indexOfFirst { it.text == piece }, Role.DATE)
        }
        assertEquals("Jan 01, 2027", LayoutCheck.marked(chips, roles, Role.DATE))
    }

    @Test fun `the currency beside the amount, not the balance's`() {
        fun beside(message: String) = guess(message).let { (c, r) -> MessageCurrency.beside(c, r) }
        assertEquals("USD", beside("USD 10.00 spent, bal INR 5,000.00"))
        assertEquals("EUR", beside("Paid 12,50 €"))
        assertEquals("INR", beside("Paid ₹450.00"))
        assertNull(beside("Paid Rs.450.00"))
        assertNull(beside("Paid $5.00"))
    }

    @Test fun `editing keeps the styles and cannot learn a date`() {
        val saved = MessageLayout(
            "x", "Paid {amount} at {payee}", currency = "EUR", numbers = NumberStyle.COMMA_DECIMAL,
        )
        val (chips, roles) = LayoutBuilder.fromTemplate(saved.template)
        val withDate = roles.toMutableList().also { it[chips.lastIndex] = Role.DATE }
        val marks = LayoutCheck.check(chips, withDate, "EUR", editing = saved)
        assertEquals(listOf(Why.NEW_DATE), marks.problems.map { it.why })
    }

    @Test fun `a long message stays quick with a date blank`() {
        val layout = MessageLayout("x", "{amount} on {date} {ignore}", currency = "EUR", dates = DateStyle.BY_SHAPE)
        val text = "5.00 on " + "a ".repeat(4_900)
        val started = System.nanoTime()
        assertNull(MessageLayouts.read(layout, text))
        assert(System.nanoTime() - started < 1_000_000_000L)
    }
}
