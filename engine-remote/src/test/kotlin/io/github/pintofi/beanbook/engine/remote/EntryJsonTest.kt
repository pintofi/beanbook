package io.github.pintofi.beanbook.engine.remote

import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.Cost
import io.github.pintofi.beanbook.core.domain.PostingDraft
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A remote save carries everything in the entry, or does not send it. */
class EntryJsonTest {

    private val client = FavaClient(RemoteAddress.parse("https://fava.example.com").getOrThrow())
    private val cash = PostingDraft("Assets:Cash")
    private val units = Amount("10".toBigDecimal(), "HOOL")
    private val usd = Amount("500.00".toBigDecimal(), "USD")

    private fun draft(posting: PostingDraft) = TransactionDraft("2026-01-02", postings = listOf(posting, cash))

    private fun held(details: String) = draft(PostingDraft("Assets:Fund", units, details = details))

    @Test fun `the lot, the price and a posting's metadata are sent`() {
        val typed = client.entryJson(held("{500.00 USD, 2025-01-01} @ 600 USD"), "k")
        assertTrue(""""amount":"10 HOOL {500.00 USD, 2025-01-01} @ 600 USD"""" in typed)

        val fields = PostingDraft("Assets:Fund", units, Cost(usd), usd, metadata = mapOf("invoice" to "A-1"))
        val json = client.entryJson(draft(fields), "k")
        assertTrue(""""amount":"10 HOOL {500.00 USD} @ 500.00 USD","meta":{"invoice":"A-1"}""" in json)
    }

    @Test fun `forms a server keeps are accepted`() {
        listOf("{500 USD}", "{{5000 USD}}", "{500 # 5 USD}", "{}", "{2025-01-01}", "@ 1.1 USD", "{} @ 600 USD")
            .forEach { assertNull(FavaClient.refusal(held(it)), it) }
    }

    @Test fun `what a server would drop or rewrite is refused`() {
        val plain = PostingDraft("Assets:Fund", units)
        listOf(
            held("@@ 11 USD"),
            held("{500 USD, \"lot-a\"}"),
            held("{USD}"),
            held("{500 USD} ; why"),
            draft(plain.copy(cost = Cost(usd, label = "a"))),
            draft(plain.copy(comment = "why")),
            draft(plain.copy(notesBefore = listOf("why"))),
            draft(plain.copy(metadata = mapOf("n" to "1"), bareMetadata = setOf("n"))),
            draft(plain).copy(headerComment = "why"),
            draft(plain).copy(notes = listOf("why")),
            draft(plain).copy(trailingNotes = listOf("why")),
            draft(plain).copy(metadata = mapOf("n" to "1"), bareMetadata = setOf("n")),
            draft(PostingDraft("Assets:Fund", details = "{500 USD}")),
        ).forEach { assertNotNull(FavaClient.refusal(it), it.toString()) }
    }
}
