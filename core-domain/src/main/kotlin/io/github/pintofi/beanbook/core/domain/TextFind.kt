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
}
