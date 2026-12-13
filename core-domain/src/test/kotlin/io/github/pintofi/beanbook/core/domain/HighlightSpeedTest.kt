package io.github.pintofi.beanbook.core.domain

import org.junit.Assert.assertTrue
import org.junit.Test

/** How long colouring a big ledger takes. It logs the figures and only fails on a gross regression. */
class HighlightSpeedTest {
    private fun ledger(entries: Int): String = buildString {
        repeat(entries) { i ->
            val date = "2026-%02d-%02d".format(1 + i % 12, 1 + i % 28)
            append("$date * \"Payee $i\" \"Narration of entry $i\" #tag$i ^link$i\n")
            append("  Expenses:Food:Groceries   ${i % 97}.%02d EUR ; a comment\n".format(i % 100))
            append("  Assets:Bank:Checking\n\n")
        }
    }

    @Test fun a25kEntryLedgerIsColouredQuickly() {
        val text = ledger(25_000)
        BeancountText.highlight(text.take(100_000)) // warm up
        val start = System.nanoTime()
        val tokens = BeancountText.highlight(text)
        val ms = (System.nanoTime() - start) / 1_000_000
        println("highlight: ${text.length / 1024} KB, ${tokens.size} tokens, $ms ms")
        assertTrue("colouring took $ms ms", ms < 20_000)
    }
}
