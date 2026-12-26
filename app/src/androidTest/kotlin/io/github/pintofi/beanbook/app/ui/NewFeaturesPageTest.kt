package io.github.pintofi.beanbook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.about.NewFeaturesScreen
import io.github.pintofi.beanbook.app.about.newFeaturesPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The page this release ships: every feature shows, at normal and double text size, and Done closes it. */
@RunWith(AndroidJUnit4::class)
class NewFeaturesPageTest {
    @get:Rule val compose = createComposeRule()

    private fun walk(fontScale: Float) {
        val (version, features) = newFeaturesPage()!!
        var closed = 0
        compose.setContent {
            MaterialTheme {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                    NewFeaturesScreen(version, features, onClose = { closed++ }, onOpen = {})
                }
            }
        }
        // The cover first, then every feature, each with its hook, steps and note on the page.
        (0..features.size).forEach { i ->
            compose.onNodeWithText("Skip").assertIsDisplayed()
            if (i > 0) {
                val f = features[i - 1]
                val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
                compose.onNodeWithText(ctx.getString(f.title)).performScrollTo().assertIsDisplayed()
                compose.onNodeWithText(ctx.getString(f.hook)).performScrollTo().assertIsDisplayed()
                f.steps.forEach { compose.onNodeWithText(ctx.getString(it)).performScrollTo().assertIsDisplayed() }
                f.note?.let { compose.onNodeWithText(ctx.getString(it)).performScrollTo().assertIsDisplayed() }
            }
            if (i < features.size) {
                compose.onNodeWithText("Next").assertIsDisplayed().performClick()
                compose.waitForIdle()
            }
        }
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    @Test fun everyFeatureShowsAtNormalTextSize() = walk(1f)

    @Test fun everyFeatureShowsAtDoubleTextSize() = walk(2f)
}
