package io.github.pintofi.beanbook.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Text in the app stays short: at most 200 characters and two sentences, so it is read. The two safety
 * warnings below carry a consequence that cannot be cut, so they may run to three sentences.
 */
class StringLengthTest {

    private val threeSentences = setOf("backup_schedule_passphrase_warning", "sharing_edit_warning")
    private val entry = Regex("""<string name="([^"]+)"([^>]*)>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
    private val stop = Regex("""[.!?](\s|$)""")

    @Test
    fun `every string is short`() {
        val xml = listOf("src/main/res/values/strings.xml", "src/expert/res/values/strings.xml")
            .joinToString("\n") { File(it).readText() }
        val long = entry.findAll(xml).filter { "translatable=\"false\"" !in it.groupValues[2] }.mapNotNull {
            val (name, _, text) = it.destructured
            val sentences = stop.findAll(text).count()
            val limit = if (name in threeSentences) 3 else 2
            val tooLong = text.length > 200 || sentences > limit
            if (tooLong) "$name (${text.length} characters, $sentences sentences)" else null
        }.toList()
        assertEquals("Shorten these, or allow a third sentence only for a safety warning.", emptyList<String>(), long)
    }
}
