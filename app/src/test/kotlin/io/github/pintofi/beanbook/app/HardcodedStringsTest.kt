package io.github.pintofi.beanbook.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Screen text lives in strings.xml, so it can be translated and read in one place. A literal that cannot take a
 * resource (a lambda that is not composable, a template with values in it) stays where it is; this counts them per
 * file and fails when a count goes up, or a file with none gets one. The counts only go down: after moving a
 * literal, lower its file's number in hardcoded-strings.txt.
 */
class HardcodedStringsTest {

    private val main = File("src/main/kotlin/io/github/pintofi/beanbook/app")
    private val recorded = File("src/test/resources/hardcoded-strings.txt")

    // A literal starting a call (also when it sits on the next line) or a named argument that is shown to people.
    private val literal = Regex(
        """\b(Text|FolioNote|Hint|MessageBox|StatusLine|Notice)\(\s*"[^"$]*[A-Za-z]""" +
            """|\b(contentDescription|label|title|placeholder|supportingText|description|detail|describe|""" +
            """doneLabel|message|saveMessage|body)\s*=\s*"[A-Z]""",
    )

    private fun counts(): Map<String, Int> = main.walkTopDown().filter { it.isFile && it.extension == "kt" }
        .associate { f ->
            val code = f.readLines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
            f.relativeTo(main).path to literal.findAll(code).count()
        }
        .filterValues { it > 0 }
        .toSortedMap()

    @Test
    fun `no file holds more hard-coded screen text than it did`() {
        val now = counts()
        val before = recorded.readLines().filter { it.isNotBlank() }.associate {
            it.substringBeforeLast(' ') to it.substringAfterLast(' ').toInt()
        }
        val worse = now.filter { (file, n) -> n > (before[file] ?: 0) }
            .map { (file, n) -> "$file has $n, was ${before[file] ?: 0}" }
        assertEquals(
            "Use stringResource(R.string.…) and add the text to strings.xml. If it cannot take a resource, " +
                "raise the file's number in hardcoded-strings.txt and say why in the PR.",
            emptyList<String>(),
            worse,
        )
    }
}
