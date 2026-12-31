package io.github.pintofi.beanbook.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeparatedSchemeTest {
    @Test fun thePageIsOneStepDownAndTheCardStaysWhite() {
        val wallpaper = lightColorScheme()
        val shifted = wallpaper.separated()

        assertEquals(wallpaper.surfaceContainerLow, shifted.background)
        assertEquals(wallpaper.surfaceContainerLow, shifted.surface)
        assertEquals(wallpaper.surfaceContainer, shifted.surfaceContainerLow)
        assertEquals(wallpaper.surfaceContainerLowest, shifted.surfaceContainerLowest)
    }

    @Test fun aLightDialogIsLighterThanAFieldAndATonalButtonDeeperThanMaterials() {
        val scheme = lightColorScheme()
        val apart = scheme.apart()

        assertEquals(scheme.surfaceContainerLow, apart.surfaceContainerHigh)
        assertTrue(apart.secondaryContainer.luminance() < scheme.secondaryContainer.luminance())
    }

    @Test fun aWallpaperOnBlackKeepsItsOwnGreysDimmed() {
        val scheme = darkColorScheme()
        val black = scheme.dimmedOnBlack()

        assertEquals(Color.Black, black.background)
        assertTrue(black.surfaceContainerHigh.luminance() < scheme.surfaceContainerHigh.luminance())
        assertTrue(black.surfaceContainerHigh.luminance() > 0f)
    }
}
