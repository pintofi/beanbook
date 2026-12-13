package io.github.pintofi.beanbook.core.domain

/** Finds plain text in a file for the editor's find bar. No pattern syntax: what is typed is what is matched. */
object TextFind {
    /** Past this many matches the bar says "10,000+" and stops looking, so a one-letter query stays quick. */
    const val CAP = 10_000

    /** Where [query] occurs in [text], as start offsets, without overlapping matches. Empty for an empty query. */
    fun find(text: String, query: String, matchCase: Boolean, cap: Int = CAP): List<Int> {
        if (query.isEmpty()) return emptyList()
        val out = ArrayList<Int>()
        var at = text.indexOf(query, 0, ignoreCase = !matchCase)
        while (at >= 0 && out.size < cap) {
            out += at
            at = text.indexOf(query, at + query.length, ignoreCase = !matchCase)
        }
        return out
    }

    /** The match after [current], wrapping to the first; -1 when there are none. */
    fun next(count: Int, current: Int): Int = if (count == 0) -1 else (current + 1).mod(count)

    /** The match before [current], wrapping to the last; -1 when there are none. */
    fun previous(count: Int, current: Int): Int = if (count == 0) -1 else (current - 1).mod(count)

    /** The first match at or after [caret], so opening the bar mid-file starts where the person is. */
    fun firstFrom(matches: List<Int>, caret: Int): Int =
        if (matches.isEmpty()) -1 else matches.indexOfFirst { it >= caret }.let { if (it < 0) 0 else it }

    /** The offset where the 1-based [line] starts in [text], or the end of the text if there are fewer lines. */
    fun offsetOfLine(text: String, line: Int): Int {
        var offset = 0
        repeat(line - 1) {
            val next = text.indexOf('\n', offset)
            if (next < 0) return text.length
            offset = next + 1
        }
        return offset
    }

    /** The character ranges of the 1-based [lines] of [text], without their line breaks, in one pass. */
    fun lineRanges(text: String, lines: Set<Int>): List<IntRange> {
        if (lines.isEmpty()) return emptyList()
        val last = lines.max()
        val out = ArrayList<IntRange>(lines.size)
        var start = 0
        var number = 1
        while (number <= last && start <= text.length) {
            var end = text.indexOf('\n', start)
            if (end < 0) end = text.length
            if (number in lines && end > start) out += start until end
            start = end + 1
            number++
        }
        return out
    }
}
