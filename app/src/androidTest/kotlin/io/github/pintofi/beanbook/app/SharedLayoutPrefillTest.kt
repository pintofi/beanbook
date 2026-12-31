package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import io.github.pintofi.beanbook.core.domain.ShareRuleSet
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A bank message that a layout fits arrives in the form read; one that none fits arrives as before. */
@RunWith(AndroidJUnit4::class)
class SharedLayoutPrefillTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val layout = MessageLayout(
        name = "HDFC UPI",
        template = "Rs.{amount} debited from a/c **{ignore} on {date} to VPA {payee} Ref {ignore}",
        currency = "INR",
        bankAccount = "Assets:Bank:HDFC",
    )
    private val text = "Rs.450.00 debited from a/c **1234 on 12-Dec-26 to VPA zomato@upi Ref 998877."
    private val shared = TransactionDraft(date = "2026-12-17", narration = text)

    @Test fun aLayoutThatFitsReadsTheMessageAndSaysSo() {
        val prefill = context.withShareRule(shared, ShareRuleSet(), null, null, listOf(layout))

        assertEquals("2026-12-12", prefill.draft.date)
        assertEquals("zomato@upi", prefill.draft.payee)
        assertEquals("HDFC UPI", prefill.draft.narration)
        assertEquals(Amount(BigDecimal("450.00"), "INR"), prefill.draft.postings.first().amount)
        assertEquals("Assets:Bank:HDFC", prefill.draft.postings.last().account)
        assertTrue(prefill.ruleNote.orEmpty().contains("HDFC UPI"))
    }

    @Test fun aMessageNoLayoutFitsIsTheSharedTextAsBefore() {
        val lunch = shared.copy(narration = "Lunch 12 EUR")
        val prefill = context.withShareRule(lunch, ShareRuleSet(), null, null, listOf(layout))

        assertEquals("Lunch 12 EUR", prefill.draft.narration)
        assertNull(prefill.ruleNote)
    }

    @Test fun aRuleStillMatchesWordsTheLayoutDidNotKeep() {
        val rules = ShareRuleSet(rules = listOf(ShareRule("a/c **1234", "Expenses:Food")))
        val empty = LedgerSnapshot(
            title = "", operatingCurrencies = emptyList(), entryCount = 0, entryCounts = emptyMap(),
            accounts = emptyList(), journal = emptyList(), errors = emptyList(), includedFiles = emptyList(),
            loadMillis = 0,
        )
        // The ledger has no such account, so the note names it: proof the rule was found.
        val prefill = context.withShareRule(shared, rules, empty, null, listOf(layout))

        assertTrue(prefill.ruleNote.orEmpty().contains("Expenses:Food"))
    }

    @Test fun aSwitchedOffLayoutIsNotUsed() {
        val prefill = context.withShareRule(shared, ShareRuleSet(), null, null, listOf(layout.copy(enabled = false)))

        assertEquals(shared, prefill.draft)
        assertNotNull(prefill.draft.narration)
    }
}
