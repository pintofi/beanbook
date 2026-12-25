package io.github.pintofi.beanbook.core.domain

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Finds text in a file for the editor's find bar, and replaces it. Plain by default: what is typed is what is
 * matched. A regular expression and whole-word matching are options, and a pattern that is not valid matches
 * nothing rather than failing.
 */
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

    /** The compiled search, or null for an empty query or a regular expression that is not valid. */
    private fun pattern(query: String, matchCase: Boolean, wholeWord: Boolean, regex: Boolean): Pattern? {
        if (query.isEmpty()) return null
        var source = if (regex) query else Pattern.quote(query)
        if (wholeWord) source = "(?<![\\p{L}\\p{N}_])(?:$source)(?![\\p{L}\\p{N}_])"
        val flags = if (matchCase) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        return runCatching { Pattern.compile(source, flags or Pattern.MULTILINE) }.getOrNull()
    }

    /** Whether [query] can be searched for: always for plain text, and for a regular expression only if it compiles. */
    fun isValid(query: String, regex: Boolean): Boolean =
        query.isEmpty() || pattern(query, matchCase = true, wholeWord = false, regex = regex) != null

    /** Where [query] occurs in [text], as character ranges. Empty matches are skipped. */
    fun findRanges(
        text: String,
        query: String,
        matchCase: Boolean,
        wholeWord: Boolean = false,
        regex: Boolean = false,
        cap: Int = CAP,
    ): List<IntRange> {
        val matcher = pattern(query, matchCase, wholeWord, regex)?.matcher(text) ?: return emptyList()
        val out = ArrayList<IntRange>()
        while (out.size < cap && matcher.find()) {
            if (matcher.end() > matcher.start()) out += matcher.start() until matcher.end()
        }
        return out
    }

    /**
     * [text] with the match at [range] replaced by [replacement], which for a regular expression may use groups
     * (`$1`). Null when the replacement is not valid for the pattern.
     */
    fun replaceOne(
        text: String,
        range: IntRange,
        query: String,
        replacement: String,
        matchCase: Boolean,
        wholeWord: Boolean = false,
        regex: Boolean = false,
    ): String? {
        val insert = if (regex) {
            val matcher = pattern(query, matchCase, wholeWord, true)?.matcher(text) ?: return null
            if (!matcher.find(range.first) || matcher.start() != range.first) return null
            val out = StringBuffer()
            val _ = runCatching { matcher.appendReplacement(out, replacement) }.getOrElse { return null }
            out.substring(range.first)
        } else {
            replacement
        }
        return text.substring(0, range.first) + insert + text.substring(range.last + 1)
    }

    /** [text] with every match replaced, and how many there were; null when the replacement is not valid. */
    fun replaceAll(
        text: String,
        query: String,
        replacement: String,
        matchCase: Boolean,
        wholeWord: Boolean = false,
        regex: Boolean = false,
    ): Pair<String, Int>? {
        val matcher = pattern(query, matchCase, wholeWord, regex)?.matcher(text) ?: return null
        val with = if (regex) replacement else Matcher.quoteReplacement(replacement)
        var count = 0
        val out = StringBuffer()
        val _ = runCatching {
            while (matcher.find()) {
                if (matcher.end() == matcher.start()) continue
                count++
                matcher.appendReplacement(out, with)
            }
            matcher.appendTail(out)
        }.getOrElse { return null }
        return out.toString() to count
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
