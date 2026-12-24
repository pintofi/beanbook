package io.github.pintofi.beanbook.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Buttons that sit side by side are 8 dp apart, as the document list's rows are. A `Row` that holds two
 * buttons with no spacing in its arrangement draws them touching, which is how View and Share once looked
 * in an entry's details. Wrap them in a `FlowRow` or give the `Row` a `horizontalArrangement`.
 */
class ButtonSpacingTest {

    private val main = File("src/main/kotlin/io/github/pintofi/beanbook/app")

    /** A row of buttons that is spaced some other way, and how. */
    private val allowed = emptyMap<String, String>()

    @Test
    fun `a row of buttons is spaced`() {
        val found = main.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { file ->
            val path = file.relativeTo(main).path
            unspacedRows(file.readText()).map { "$path line $it" }
        }.filter { line -> allowed.keys.none { line.startsWith(it) } }.toList()

        assertEquals(
            "Give these rows horizontalArrangement = Arrangement.spacedBy(8.dp), or use FlowRow.",
            emptyList<String>(),
            found,
        )
    }

    @Test
    fun `the check notices a row that touches`() {
        val bad = "Row(modifier = m) {\n TonalButton(onClick = a) {}\n TonalButton(onClick = b) {}\n}"
        val good = "Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {\n" +
            " Button(onClick = a) {}\n Button(onClick = b) {}\n}"
        assertEquals(listOf(1), unspacedRows(bad))
        assertEquals(emptyList<Int>(), unspacedRows(good))
    }

    /** The lines of `Row(` calls that directly hold two or more buttons and say nothing about spacing. */
    private fun unspacedRows(source: String): List<Int> {
        val rows = Regex("""(?<![A-Za-z])Row\(""").findAll(source)
        return rows.mapNotNull { match ->
            val open = match.range.last
            val argsEnd = matching(source, open, '(', ')') ?: return@mapNotNull null
            val args = source.substring(open, argsEnd)
            val bodyStart = source.indexOf('{', argsEnd)
            if (bodyStart < 0) return@mapNotNull null
            val bodyEnd = matching(source, bodyStart, '{', '}') ?: return@mapNotNull null
            val body = source.substring(bodyStart, bodyEnd)
            val buttons = Regex("""(?<![A-Za-z])(Tonal|FilledTonal)?Button\(""").findAll(directOnly(body)).count()
            val spaced = "spacedBy" in args || "SpaceBetween" in args || "SpaceEvenly" in args ||
                "SpaceAround" in args
            if (buttons >= 2 && !spaced) source.substring(0, match.range.first).count { it == '\n' } + 1 else null
        }.toList()
    }

    /** [body] without the text inside nested layouts, so a button in a child row is not counted here. */
    private fun directOnly(body: String): String {
        val out = StringBuilder()
        var i = 0
        val nested = Regex("""(?<![A-Za-z])(Row|Column|Box|FlowRow|LazyRow|LazyColumn)\(""")
        while (i < body.length) {
            val m = nested.find(body, i)
            if (m == null || m.range.first != i && m.range.first > i) {
                val upTo = m?.range?.first ?: body.length
                out.append(body, i, upTo)
                i = upTo
                if (m == null) break
            }
            val argsEnd = matching(body, m.range.last, '(', ')') ?: break
            val bodyStart = body.indexOf('{', argsEnd)
            val end = if (bodyStart < 0) null else matching(body, bodyStart, '{', '}')
            i = (end ?: body.length) + 1
        }
        return out.toString()
    }

    /** The index of the bracket that closes the one at [open], ignoring brackets inside string literals. */
    private fun matching(text: String, open: Int, up: Char, down: Char): Int? {
        var depth = 0
        var inString = false
        var i = open
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && inString) i++
            else if (c == '"') inString = !inString
            else if (!inString && c == up) depth++
            else if (!inString && c == down && --depth == 0) return i
            i++
        }
        return null
    }
}
