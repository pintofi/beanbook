package io.github.pintofi.beanbook.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The app has two ordinary kinds of button: a filled one for a page's main action and a tonal one for
 * everything else (`Button`, and `TonalButton` or Material's `FilledTonalButton`).
 *
 * There used to be a third, a wrapper called `SecondaryButton` that forced a taller, tighter
 * outlined button than Material draws, so a row of buttons mixed two heights. An outlined, elevated
 * or text button turning up beside them is the same drift, so they are listed here, each with the one
 * reason it is allowed.
 */
class ButtonStylesTest {

    private val main = File("src/main/kotlin/io/github/pintofi/beanbook/app")

    /** Where a style other than filled or tonal is allowed, and why. */
    private val allowed = mapOf(
        "UndoBar.kt" to "the action inside a snackbar, which Material draws as a text button",
    )

    private val others = listOf("OutlinedButton(", "ElevatedButton(", "TextButton(", "SecondaryButton")

    @Test
    fun `buttons are filled or tonal, apart from the listed exceptions`() {
        val found = main.walkTopDown().filter { it.isFile && it.extension == "kt" }.mapNotNull { file ->
            val path = file.relativeTo(main).path
            val source = file.readText()
            // A word boundary, so "TonalButton(" is not read as another style ending in the same letters.
            val used = others.filter { Regex("""\b""" + Regex.escape(it)).containsMatchIn(source) }
            if (used.isNotEmpty() && path !in allowed) "$path uses ${used.joinToString()}" else null
        }.toList()

        assertEquals(
            "Use Button for the main action and TonalButton for the others. If a page really needs " +
                "another style, name its file in ButtonStylesTest.allowed with the reason.",
            emptyList<String>(),
            found,
        )
    }

    @Test
    fun `a button that removes is filled red, never red words`() {
        val words = main.walkTopDown().filter { it.isFile && "textButtonColors" in it.readText() }
        assertEquals("Use destructiveButtonColors().", emptyList<String>(), words.map { it.name }.toList())
    }

    @Test
    fun `every exception still uses the style it is excused for`() {
        val stale = allowed.keys.filter { path ->
            val source = File(main, path).takeIf { it.isFile }?.readText().orEmpty()
            others.none { Regex("""\b""" + Regex.escape(it)).containsMatchIn(source) }
        }
        assertEquals("These no longer need an exception.", emptyList<String>(), stale)
    }
}
