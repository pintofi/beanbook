package io.github.pintofi.beanbook.app.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.pintofi.beanbook.app.ui.theme.AccentPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The colours a widget is drawn in, for light and dark, with and without dynamic colour. */
class WidgetPaletteTest {

    /** A stand-in for the system's colour resources: each resource reads as its own id, so a pick is visible. */
    private val system: (Int) -> Int = { it }

    @Test fun `light and dark are different palettes`() {
        val light = WidgetPalette.build(dark = false, black = false, dynamic = null)
        val dark = WidgetPalette.build(dark = true, black = false, dynamic = null)
        assertNotEquals(light.paper, dark.paper)
        assertNotEquals(light.value, dark.value)
    }

    @Test fun `amoled is black paper, and only in dark`() {
        assertEquals(0xFF000000.toInt(), WidgetPalette.build(dark = true, black = true, dynamic = null).paper)
        assertNotEquals(0xFF000000.toInt(), WidgetPalette.build(dark = false, black = true, dynamic = null).paper)
    }

    @Test fun `without dynamic colour the app's own teal is the accent`() {
        assertNotEquals(
            WidgetPalette.build(false, false, null).rule,
            WidgetPalette.build(false, false, system).rule,
        )
    }

    @Test fun `dynamic colour takes paper, text, segments and accent from the system, light and dark`() {
        val light = WidgetPalette.build(dark = false, black = false, dynamic = system)
        assertEquals(android.R.color.system_neutral1_10, light.paper)
        assertEquals(android.R.color.system_neutral1_900, light.value)
        assertEquals(android.R.color.system_accent2_100, light.segmentOn)
        assertEquals(android.R.color.system_accent1_600, light.rule)

        val dark = WidgetPalette.build(dark = true, black = false, dynamic = system)
        assertEquals(android.R.color.system_neutral1_900, dark.paper)
        assertEquals(android.R.color.system_neutral1_100, dark.value)
        assertEquals(android.R.color.system_accent2_700, dark.segmentOn)
        assertEquals(android.R.color.system_accent1_200, dark.rule)
    }

    @Test fun `net worth stands on the accent ground, under dynamic colour the system's, and stays on it in amoled`() {
        val light = WidgetPalette.build(dark = false, black = false, dynamic = system).onAccent()
        assertEquals(android.R.color.system_accent1_100, light.paper)
        assertEquals(android.R.color.system_accent1_900, light.value)
        val black = WidgetPalette.build(dark = true, black = true, dynamic = null).onAccent()
        assertNotEquals(0xFF000000.toInt(), black.paper)
    }

    @Test fun `the launcher's dark set stands on the accent ground too`() {
        val night = WidgetPalette.build(dark = true, black = false, dynamic = null)
        val both = WidgetPalette.build(dark = false, black = false, dynamic = null).copy(night = night)
        assertEquals(night.hero, both.onAccent().night?.paper)
    }

    @Test fun `text on the accent ground, the segments and the add button is readable in every palette`() {
        AccentPalette.entries.forEach { accent ->
            listOf(false, true).forEach { dark ->
                val hero = WidgetPalette.build(dark, black = false, dynamic = null, accent = accent).onAccent()
                val where = "${accent.name} ${if (dark) "dark" else "light"}"
                readable("$where figure", hero.value, hero.paper)
                readable("$where footnote", hero.footnote, hero.paper)
                readable("$where segment", hero.label, hero.segment)
                readable("$where chosen segment", hero.segmentOnText, hero.segmentOn)
                readable("$where add button", hero.onRule, hero.rule)
            }
        }
    }

    private fun readable(what: String, ink: Int, ground: Int) {
        val tones = listOf(Color(ink).luminance(), Color(ground).luminance())
        val contrast = (tones.max() + 0.05) / (tones.min() + 0.05)
        assertTrue("$what is $contrast to 1", contrast >= 4.5)
    }

    @Test fun `amoled stays black under dynamic colour`() {
        assertEquals(0xFF000000.toInt(), WidgetPalette.build(dark = true, black = true, dynamic = system).paper)
    }
}
