package io.github.pintofi.beanbook.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** How far each component stands off what is under it, in every accent the app gives. */
class SeparationTest {
    private fun contrast(a: Color, b: Color): Float =
        (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)

    private fun schemes(): List<Triple<String, Boolean, ColorScheme>> = AccentPalette.entries.flatMap {
        listOf(
            Triple("${it.name} light", false, LightColours.withAccent(it, false).apart()),
            Triple("${it.name} dark", true, DarkColours.withAccent(it, true)),
        )
    }

    @Test fun cardsDialogsAndButtonsStandApartInEveryAccent() {
        val failures = mutableListOf<String>()
        schemes().forEach { (name, dark, s) ->
            val card = if (dark) s.surfaceContainerHigh else s.surfaceContainerLowest
            val dialog = s.surfaceContainerHigh
            fun need(what: String, a: Color, b: Color, least: Float) {
                val got = contrast(a, b)
                println("$name $what %.2f".format(got))
                if (got < least) failures += "$name $what %.2f < $least".format(got)
            }
            need("card on page", card, s.background, 1.08f)
            need("button on dialog", s.secondaryContainer, dialog, 1.2f)
            need("button on card", s.secondaryContainer, card, 1.2f)
            need("button on page", s.secondaryContainer, s.background, 1.15f)
            need("button text", s.onSecondaryContainer, s.secondaryContainer, 4.5f)
            need("hero on page", s.primaryContainer, s.background, 1.15f)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
