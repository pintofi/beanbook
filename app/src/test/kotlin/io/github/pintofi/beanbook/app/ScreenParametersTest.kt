package io.github.pintofi.beanbook.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LedgerApp and SurfaceContent used to take well over a hundred hand-passed parameters each. A feature's state and
 * callbacks now travel as one holder (MirrorUi, BackupUi, RemoteUi and the others), so a new one adds a line, not
 * four. These ceilings only go down: lower them when a holder removes parameters, and add a holder rather than
 * raising them.
 */
class ScreenParametersTest {

    private val main = File("src/main/kotlin/io/github/pintofi/beanbook/app")

    private fun parameters(file: String, function: String): Int {
        val source = File(main, file).readText()
        val start = source.indexOf("fun $function(")
        val end = source.indexOf("\n) {", start)
        return Regex("""^ {4}\w+: """, RegexOption.MULTILINE).findAll(source.substring(start, end)).count()
    }

    @Test
    fun `LedgerApp and SurfaceContent do not take more parameters than they do now`() {
        val ledgerApp = parameters("LedgerApp.kt", "LedgerApp")
        val surface = parameters("SurfaceContent.kt", "SurfaceContent")
        assertTrue("LedgerApp takes $ledgerApp parameters, over 52. Group them in a holder.", ledgerApp <= 52)
        assertTrue("SurfaceContent takes $surface parameters, over 57. Group them in a holder.", surface <= 57)
    }
}
