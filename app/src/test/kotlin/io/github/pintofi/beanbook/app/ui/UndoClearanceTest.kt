package io.github.pintofi.beanbook.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoClearanceTest {

    @Test
    fun `the bar rises to the highest control at the foot, and not at all without one`() {
        val clearance = UndoClearance()
        assertEquals(0f, clearance.lift(barBottom = 2000f), 0f)

        clearance.put("toolbar", 1850f)
        clearance.put("row", 1900f)
        assertEquals(150f, clearance.lift(barBottom = 2000f), 0f)
        // Already above them.
        assertEquals(0f, clearance.lift(barBottom = 1800f), 0f)

        clearance.remove("toolbar")
        assertEquals(100f, clearance.lift(barBottom = 2000f), 0f)
    }

    /**
     * A control pinned to the foot of a screen is one the Undo bar lands on unless it says where it is. The files
     * left out draw over the whole window, where no bar is hosted.
     */
    @Test
    fun `every control pinned to the foot of a screen keeps the Undo bar clear of it`() {
        val overTheWholeWindow = setOf("ScannerScreen.kt", "NewFeaturesScreen.kt")
        val pinned = Regex("""Alignment\.Bottom(Center|Start|End)\b""")
        val sources = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("the sources were not found from ${File("").absolutePath}", sources.size > 50)

        val covered = sources.filter { it.name !in overTheWholeWindow }.filter { file ->
            val text = file.readText()
            pinned.findAll(text).count() > Regex("""\.keepClearOfUndoBar\(\)""").findAll(text).count()
        }

        assertEquals("add Modifier.keepClearOfUndoBar() to the control", emptyList<String>(), covered.map { it.name })
    }
}
