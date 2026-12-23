package io.github.pintofi.beanbook.core.domain

import io.github.pintofi.beanbook.core.domain.EditorCompletion.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorCompletionTest {

    private fun kindAt(text: String): Pair<Kind, String>? =
        EditorCompletion.at(text, text.length)?.let { it.kind to it.typed }

    @Test fun `a hash offers tags and a caret offers links`() {
        assertEquals(Kind.TAG to "tr", kindAt("2026-01-01 * \"A\" \"B\" #tr"))
        assertEquals(Kind.LINK to "in", kindAt("2026-01-01 * \"A\" \"B\" ^in"))
    }

    @Test fun `an indented capitalised word offers accounts and a lower case one does not`() {
        assertEquals(Kind.ACCOUNT to "Ass", kindAt("2026-01-01 * \"A\"\n  Ass"))
        assertNull(kindAt("2026-01-01 * \"A\"\n  note: x"))
    }

    @Test fun `capitals after a number offer a currency`() {
        assertEquals(Kind.CURRENCY to "EU", kindAt("2026-01-01 * \"A\"\n  Assets:Bank  10.00 EU"))
    }

    @Test fun `directives follow a date and file directives start a line`() {
        assertEquals(Kind.DIRECTIVE to "op", kindAt("2026-01-01 op"))
        assertEquals(Kind.DIRECTIVE to "", kindAt("2026-01-01 "))
        assertEquals(Kind.FILE_DIRECTIVE to "inc", kindAt("inc"))
    }

    @Test fun `the first string after a flag is the payee`() {
        val context = EditorCompletion.at("2026-01-01 * \"Gro", 17)!!
        assertEquals(Kind.PAYEE, context.kind)
        assertEquals("Gro", context.typed)
        assertEquals(14, context.from)
    }

    @Test fun `accounts follow open close balance pad and note`() {
        assertEquals(Kind.ACCOUNT to "Exp", kindAt("2026-01-01 open Exp"))
        assertEquals(Kind.ACCOUNT to "Ass", kindAt("2026-01-01 balance Ass"))
        assertEquals(Kind.ACCOUNT to "Eq", kindAt("2026-01-01 pad Assets:Bank Eq"))
    }

    @Test fun `currencies follow an open account and commodity`() {
        assertEquals(Kind.CURRENCY to "US", kindAt("2026-01-01 open Assets:Bank US"))
        assertEquals(Kind.CURRENCY to "US", kindAt("2026-01-01 open Assets:Bank EUR,US"))
        assertEquals(Kind.CURRENCY to "US", kindAt("2026-01-01 commodity US"))
    }

    @Test fun `comments and free text offer nothing`() {
        assertNull(kindAt("; a note about #ta"))
        assertNull(kindAt("2026-01-01 * \"A\" \"narration with #ta"))
        assertEquals(Kind.TAG to "ta", kindAt("2026-01-01 * \"A;B\" \"C\" #ta"))
    }

    @Test fun `only the line before the caret counts`() {
        val text = "2026-01-01 op\n2026-01-02 close"
        assertEquals(Kind.DIRECTIVE, EditorCompletion.at(text, 13)!!.kind)
    }

    @Test fun `suggestions match as Fava's inputs do and leave out a full word`() {
        val vocabulary = LedgerVocabulary(
            accounts = listOf("Assets:Bank", "Expenses:Food"), payees = listOf("Grocer", "Gym"),
            narrations = emptyList(), currencies = listOf("EUR", "USD"), tags = listOf("trip"),
        )
        val ctx = EditorCompletion.at("2026-01-01 * \"G", 15)!!
        assertEquals(listOf("Grocer", "Gym"), EditorCompletion.suggestions(ctx, vocabulary))
        val account = EditorCompletion.at("2026-01-01 open exp", 19)!!
        assertEquals(listOf("Expenses:Food"), EditorCompletion.suggestions(account, vocabulary))
        val full = EditorCompletion.at("x 1 EUR", 7)!!
        assertEquals(emptyList<String>(), EditorCompletion.suggestions(full, vocabulary).filter { it == "EUR" })
    }

    @Test fun `an account with letters outside ASCII is completed around`() {
        fun kind(line: String) = EditorCompletion.at(line, line.length)?.kind

        assertEquals(EditorCompletion.Kind.ACCOUNT, kind("2026-01-01 pad Assets:Girokonto-Süd Equity:"))
        assertEquals(EditorCompletion.Kind.CURRENCY, kind("2026-01-01 open Assets:Girokonto-Süd EU"))
        assertEquals(EditorCompletion.Kind.CURRENCY, kind("2026-01-01 open Активы:Банк EU"))
    }
}
