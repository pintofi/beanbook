package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.about.EDITIONS_URL
import io.github.pintofi.beanbook.app.about.HELP_URL
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Help opens a page in the repository by address, and every release that ships an address keeps it working for as
 * long as that release is installed. So a page the app has linked to is never renamed or removed: the list of
 * shipped addresses only grows, and each one must still name a file in docs/.
 */
class HelpLinksTest {

    private val docs = File("../docs")
    private val shipped = File("src/test/resources/shipped-help-urls.txt")
    private val prefix = "https://github.com/PintoFi/beanbook/blob/main/docs/"

    private fun page(url: String) = File(docs, url.removePrefix(prefix).substringBefore('#'))

    @Test
    fun `every address the app links to is in the shipped list`() {
        val urls = shipped.readLines().filter { it.isNotBlank() }
        assertEquals(emptyList<String>(), listOf(EDITIONS_URL, HELP_URL).filterNot { it in urls })
    }

    @Test
    fun `every shipped address still names a page`() {
        val missing = shipped.readLines().filter { it.isNotBlank() }.filterNot {
            it.startsWith(prefix) && page(it).isFile
        }
        assertEquals("Never rename or remove a page the app has linked to.", emptyList<String>(), missing)
    }

    @Test
    fun `the Help page is the guide index`() {
        assertTrue(page(HELP_URL).readText().startsWith("# Beanbook help"))
    }
}
