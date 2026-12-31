package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.core.domain.JournalEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class HeadingRunsTest {

    private fun entry(date: String, flag: String = "*", file: String? = "main.beancount") = JournalEntry(
        date = date, flag = flag, payee = null, narration = date, tags = emptyList(), links = emptyList(),
        postings = emptyList(), file = file, line = file?.let { 1 },
    )

    @Test fun `opening balances are a run of their own, not the previous month's`() {
        val rows = listOf(
            entry("2026-12-09"),
            entry("2026-12-02"),
            entry("2026-11-30", flag = "S", file = null),
            entry("2026-11-30", flag = "S", file = null),
            entry("2026-11-30"),
        )
        assertEquals(listOf(2, 2, 1), headingRuns(rows).map { it.size })
    }
}
