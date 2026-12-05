package io.github.pintofi.beanbook.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewLedgerFileTest {

    private val existing = listOf("ledger.bean", "books/2026.bean")

    @Test
    fun `any name is accepted, with folders from the main file's folder`() {
        assertEquals(NewLedgerFile.Result.Ok("2027.txt"), NewLedgerFile.check(" 2027.txt ", existing))
        assertEquals(NewLedgerFile.Result.Ok("books/2027.bean"), NewLedgerFile.check("books/2027.bean", existing))
    }

    @Test
    fun `a name that leaves the folder or changes the include line is refused`() {
        listOf("", "  ", "/etc/x", "C:x", "../x", "a/../x", "a//b", "a/", "./x", "a\"b", "a\\b", "a*b", "a?b", "a[1]")
            .forEach { assertTrue(NewLedgerFile.check(it, existing) is NewLedgerFile.Result.Problem, "'$it'") }
    }

    @Test
    fun `a file the ledger already reads is not new`() {
        assertTrue(NewLedgerFile.check("Books/2026.BEAN", existing) is NewLedgerFile.Result.Problem)
    }
}
