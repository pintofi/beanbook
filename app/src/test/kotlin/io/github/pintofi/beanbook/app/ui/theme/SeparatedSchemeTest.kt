package io.github.pintofi.beanbook.app.ui.theme

import androidx.compose.material3.lightColorScheme
import org.junit.Assert.assertEquals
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
}
