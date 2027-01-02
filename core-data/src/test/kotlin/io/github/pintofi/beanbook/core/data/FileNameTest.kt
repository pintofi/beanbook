package io.github.pintofi.beanbook.core.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileNameTest {
    private fun check(name: String, siblings: List<String> = emptyList()) = FileName.check(name, siblings)

    @Test fun `an ordinary name is fine, and dot files are allowed`() {
        assertNull(check("notes.txt"))
        assertNull(check(".gitignore"))
        assertNull(check("2027 budget.beancount"))
    }

    @Test fun `empty names and path separators are refused`() {
        assertEquals(FileName.Problem.EMPTY, check("  "))
        assertEquals(FileName.Problem.BAD_CHARACTER, check("a/b"))
        assertEquals(FileName.Problem.BAD_CHARACTER, check("a\\b"))
        assertEquals(FileName.Problem.BAD_CHARACTER, check("what?"))
        assertEquals(FileName.Problem.BAD_CHARACTER, check("tab\there"))
    }

    @Test fun `dots and a trailing dot or space are refused`() {
        assertEquals(FileName.Problem.DOTS, check(".."))
        assertEquals(FileName.Problem.DOTS, check("."))
        assertEquals(FileName.Problem.DOTS, check("name."))
        assertEquals(FileName.Problem.DOTS, check("name "))
    }

    @Test fun `a name over 255 bytes is refused`() {
        assertEquals(FileName.Problem.TOO_LONG, check("a".repeat(256)))
        assertEquals(FileName.Problem.TOO_LONG, check("é".repeat(128)))
        assertNull(check("a".repeat(255)))
    }

    @Test fun `the app's own names and leftovers are reserved`() {
        assertEquals(FileName.Problem.RESERVED, check(".journal"))
        assertEquals(FileName.Problem.RESERVED, check("mirror-state"))
        assertEquals(FileName.Problem.RESERVED, check("main.beancount.tmp"))
        assertEquals(FileName.Problem.RESERVED, check("main.beancount.bbtmp"))
        assertEquals(FileName.Problem.RESERVED, check("main.beancount.restore"))
        assertEquals(FileName.Problem.RESERVED, check("a.conflict-17"))
    }

    @Test fun `a name that matches a sibling without regard to case is taken`() {
        assertEquals(FileName.Problem.EXISTS, check("Notes.txt", listOf("notes.TXT")))
        assertNull(check("notes2.txt", listOf("notes.txt")))
    }
}
