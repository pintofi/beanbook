package io.github.pintofi.beanbook.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogLineTest {
    @Test
    fun appLineSplitsIntoParts() {
        val l = parseLogLines(listOf("2026-12-12 19:14:48.266 I/LedgerState: ledger loaded entries=22314: ok")).single()
        assertEquals("2026-12-12 19:14:48.266", l.time)
        assertEquals(LogLevel.INFO, l.level)
        assertEquals("LedgerState", l.tag)
        assertEquals("ledger loaded entries=22314: ok", l.message)
    }

    @Test
    fun systemLineWithPaddedPidAndDottedTag() {
        val l = parseLogLines(listOf("12-12 19:20:53.706 W/System.err( 1234): oops (12): x")).single()
        assertEquals(LogLevel.WARN, l.level)
        assertEquals("System.err", l.tag)
        assertEquals("oops (12): x", l.message)
    }

    @Test
    fun verboseAndFatalMapKeepingTheLetter() {
        val (v, f) = parseLogLines(listOf("12-12 19:20:53.706 V/A(1): a", "12-12 19:20:53.706 F/B(1): b"))
        assertEquals(LogLevel.DEBUG to 'V', v.level to v.letter)
        assertEquals(LogLevel.ERROR to 'F', f.level to f.letter)
    }

    @Test
    fun stackTraceFoldsIntoItsEntry() {
        val lines = listOf(
            "2026-12-12 19:14:48.266 E/Crash: crash on main: X",
            "    at a.b(C.kt:1)",
            "  caused by Y",
            "2026-12-12 19:14:49.000 I/Next: fine",
        )
        val parsed = parseLogLines(lines)
        assertEquals(2, parsed.size)
        assertEquals(lines.take(3).joinToString("\n"), parsed[0].raw)
    }

    @Test
    fun orphansAndBannersBecomePlainEntries() {
        val parsed = parseLogLines(listOf("--------- beginning of main", "first line"))
        assertEquals(2, parsed.size)
        parsed.forEach { assertNull(it.level) }
    }

    @Test
    fun duplicatesGetDistinctIdsAndRoundTripIsExact() {
        val lines = listOf("2026-12-12 19:14:48.266 I/A: same", "2026-12-12 19:14:48.266 I/A: same", "    tail")
        val parsed = parseLogLines(lines)
        assertEquals(listOf(0, 1), parsed.map { it.id })
        assertEquals(lines.joinToString("\n"), parsed.joinToString("\n") { it.raw })
    }

    @Test
    fun whatTheWriterRendersParsesBack() {
        val entry = LogEntry(1_765_566_888_266L, LogLevel.WARN, "Tag", "something: odd")
        val l = parseLogLines(listOf(entry.render())).single()
        assertEquals(LogLevel.WARN, l.level)
        assertEquals("Tag", l.tag)
        assertEquals("something: odd", l.message)
    }

    @Test fun `a selection joins oldest first whatever order it was picked in`() {
        val lines = parseLogLines(
            listOf(
                "2026-01-01 10:00:00.000 I/A: one",
                "2026-01-01 10:00:01.000 E/B: two",
                "    at trace",
                "2026-01-01 10:00:02.000 W/C: three",
            ),
        )
        assertEquals(
            "2026-01-01 10:00:01.000 E/B: two\n    at trace\n2026-01-01 10:00:02.000 W/C: three",
            joinSelected(lines, setOf(2, 1)),
        )
    }

    @Test fun `a range runs between two rows in either direction`() {
        val shown = parseLogLines(List(5) { "2026-01-01 10:00:0$it.000 I/A: m$it" }).asReversed()
        assertEquals(setOf(1, 2, 3), idsBetween(shown, 3, 1))
        assertEquals(setOf(1, 2, 3), idsBetween(shown, 1, 3))
    }
}
