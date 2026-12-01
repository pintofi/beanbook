package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.core.domain.DirectiveDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the Undo bar says after an account is opened or closed. */
class AccountUndoTest {

    @Test fun `opening an account offers an undo that names it`() {
        val draft = DirectiveDraft.Open(date = "2026-12-01", account = "Assets:Bank:Savings", currencies = emptyList())

        assertEquals("opened Assets:Bank:Savings", accountUndoWhat(draft))
    }

    @Test fun `closing an account offers an undo that names it`() {
        val draft = DirectiveDraft.Close(date = "2026-12-01", account = "Assets:Bank:Old")

        assertEquals("closed Assets:Bank:Old", accountUndoWhat(draft))
    }

    @Test fun `other directives offer nothing`() {
        assertNull(accountUndoWhat(DirectiveDraft.Commodity(date = "2026-12-01", currency = "EUR")))
    }

    @Test fun `the form's own message is unchanged for a saved account`() {
        val draft = DirectiveDraft.Open(date = "2026-12-01", account = "Assets:Cash", currencies = emptyList())

        assertEquals("Opened Assets:Cash.", accountSaveMessage(draft, "Saved."))
        assertEquals("Not saved: no.", accountSaveMessage(draft, "Not saved: no."))
    }
}
