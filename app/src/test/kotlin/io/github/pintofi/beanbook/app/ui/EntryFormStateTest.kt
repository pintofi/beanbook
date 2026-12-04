package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.core.domain.TransactionDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the entry form's boxes write, without the screen. */
class EntryFormStateTest {

    /** The figures are padded to the ledger's column, which `TransactionDraft` tests; here only the words matter. */
    private fun TransactionDraft.words() = render().replace(Regex(" +"), " ")

    private fun form() = EntryFormState(date = "2026-12-01", commodity = "EUR")

    private fun EntryFormState.simple() = apply {
        payee = "Corner grocer"
        narration = "Weekly shop"
        rows[0].account = "Expenses:Food"
        rows[0].amount = "71.85"
        rows[1].account = "Assets:Cash"
    }

    @Test fun `a payee, a narration and two postings are written as the file writes them`() {
        val text = form().simple().draft().words()

        assertEquals(
            "2026-12-01 * \"Corner grocer\" \"Weekly shop\"\n" +
                " Expenses:Food 71.85 EUR\n" +
                " Assets:Cash\n",
            text,
        )
    }

    @Test fun `a posting with no account is left out`() {
        val state = form().simple()
        state.rows += PostingRow(amount = "5")

        assertEquals(2, state.draft().postings.size)
    }

    @Test fun `a blank commodity box uses the default, and a typed one wins`() {
        val state = form().simple()
        state.rows[1].amount = "-71.85"
        state.rows[1].commodity = "usd"

        val text = state.draft().words()

        assertTrue(text, "Expenses:Food 71.85 EUR" in text)
        assertTrue(text, "Assets:Cash -71.85 usd" in text)
    }

    @Test fun `details are written only while they are shown`() {
        val state = form().simple()
        state.rows[0].details = "{10 EUR}"
        state.rows[0].showDetails = false
        assertFalse(state.draft().render().contains("{10 EUR}"))

        state.rows[0].showDetails = true
        assertTrue(state.draft().render().contains("{10 EUR}"))
    }

    @Test fun `tags and links lose a typed prefix and blank boxes are dropped`() {
        val state = form().simple()
        state.tagRows += WordRow("#trip")
        state.tagRows += WordRow("  ")
        state.linkRows += WordRow("^receipt-1")

        val draft = state.draft()

        assertEquals(listOf("trip"), draft.tags)
        assertEquals(listOf("receipt-1"), draft.links)
    }

    @Test fun `metadata with a blank key is dropped and a bare key is kept bare`() {
        val state = form().simple()
        state.metaRows += MetadataRow(key = "trip-days", value = "5", bare = true)
        state.metaRows += MetadataRow(key = " ", value = "ignored")

        val draft = state.draft()

        assertEquals(mapOf("trip-days" to "5"), draft.metadata)
        assertEquals(setOf("trip-days"), draft.bareMetadata)
    }

    @Test fun `an amount left empty is elided, and one that is not a number is reported`() {
        val state = form().simple()
        assertEquals(emptyList<String>(), state.unreadableAmounts())
        assertEquals(null, state.draft().postings[1].amount)

        state.rows[1].amount = "ten"
        assertEquals(1, state.unreadableAmounts().size)
    }

    @Test fun `nothing is typed until something other than the date is entered`() {
        val state = form()
        assertFalse(state.hasTypedContent())

        state.date = "2026-01-01"
        assertFalse(state.hasTypedContent())

        state.rows[0].amount = "1"
        assertTrue(state.hasTypedContent())
    }

    @Test fun `held comments are carried into the draft`() {
        val state = form().simple()
        state.headerComment = "kept"
        state.leadingNotes = listOf("; above")

        val draft = state.draft()

        assertEquals("kept", draft.headerComment)
        assertEquals(listOf("; above"), draft.notes)
    }
}
