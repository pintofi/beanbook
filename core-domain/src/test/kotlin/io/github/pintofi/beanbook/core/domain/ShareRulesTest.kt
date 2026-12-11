package io.github.pintofi.beanbook.core.domain

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ShareRulesTest {
    private val food = ShareRule("Zomato", "Expenses:Food")
    private val gold = ShareRule("zomato gold", "Expenses:Food:Subscriptions")
    private fun set(vararg rules: ShareRule, enabled: Boolean = true) = ShareRuleSet(rules.toList(), enabled)

    @Test fun `text containing the rule's text matches, ignoring case and runs of space`() {
        assertEquals(food, ShareRules.match(set(food), "Paid 12.40 EUR to  ZOMATO*ORDER  today"))
        assertEquals(gold, ShareRules.match(set(gold), "ZOMATO   Gold renewal"))
    }

    @Test fun `no match gives null`() {
        assertNull(ShareRules.match(set(food), "Paid 12.40 EUR to a shop"))
        assertNull(ShareRules.match(ShareRuleSet(), "Zomato"))
    }

    @Test fun `the longest text wins and a tie goes to the earlier rule`() {
        assertEquals(gold, ShareRules.match(set(food, gold), "Zomato Gold monthly"))
        val a = ShareRule("shop", "Expenses:A")
        val b = ShareRule("SHOP", "Expenses:B")
        assertEquals(a, ShareRules.match(set(a, b), "the shop"))
    }

    @Test fun `a rule that is off is skipped, and the switch turns all of them off`() {
        val spare = food.copy(account = "Expenses:Out")
        assertEquals(spare, ShareRules.match(set(food.copy(enabled = false), spare), "zomato"))
        assertNull(ShareRules.match(set(food.copy(enabled = false)), "zomato"))
        assertNull(ShareRules.match(set(food, enabled = false), "zomato"))
    }

    @Test fun `case is folded the same in every locale`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"))
            assertNotNull(ShareRules.match(set(ShareRule("INFO", "Expenses:Fees")), "bank info message"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun `a rule's text is one line, not empty, not too long and free of control characters`() {
        assertEquals("a b", ShareRules.cleanText("  a \t b  "))
        assertNull(ShareRules.cleanText("   "))
        assertNull(ShareRules.cleanText("x".repeat(ShareRules.MAX_TEXT + 1)))
        assertNotNull(ShareRules.cleanText("x".repeat(ShareRules.MAX_TEXT)))
        assertNull(ShareRules.cleanText("a\u0000b"))
        assertNull(ShareRules.cleanText("a‎b"))
    }

    @Test fun `an account is a name with a colon and no spaces`() {
        assertEquals("Expenses:Food", ShareRules.cleanAccount(" Expenses:Food "))
        assertNull(ShareRules.cleanAccount("Expenses"))
        assertNull(ShareRules.cleanAccount("Expenses:Food Out"))
        assertNull(ShareRules.cleanAccount("Expenses:\u0000"))
    }

    @Test fun `a rule fills the account of the shared amount's posting, or adds one, and never overwrites`() {
        val amount = Amount(java.math.BigDecimal("12.40"), "EUR")
        val withAmount = TransactionDraft(date = "2026-12-12", postings = listOf(PostingDraft("", amount)))
        assertEquals(
            listOf(PostingDraft("Expenses:Food", amount)),
            ShareRules.apply(withAmount, food).postings,
        )
        assertEquals(
            listOf(PostingDraft("Expenses:Food")),
            ShareRules.apply(TransactionDraft(date = "2026-12-12"), food).postings,
        )
        val chosen = withAmount.copy(postings = listOf(PostingDraft("Expenses:Other", amount)))
        assertEquals(chosen, ShareRules.apply(chosen, food))
    }
}
