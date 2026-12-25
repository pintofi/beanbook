package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The search box and the Filters button share a line only while the box stays wide enough to read. */
@RunWith(AndroidJUnit4::class)
class EntryFilterBarTest {
    @get:Rule val compose = createComposeRule()

    private fun show(fontScale: Float) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            MaterialTheme { EntryFilterBar(snapshot = null, modifier = Modifier.width(360.dp)) }
        }
    }

    private fun search() = compose.onNodeWithContentDescription("Search entries by", substring = true)

    private fun filters() = compose.onNodeWithContentDescription("Filters:", substring = true)

    @Test fun atOrdinaryTextTheyShareALine() {
        show(1f)
        assertTrue(filters().getBoundsInRoot().left >= search().getBoundsInRoot().right)
    }

    @Test fun atDoubleTextFiltersMovesBelowAFullWidthBox() {
        show(2f)
        val box = search().getBoundsInRoot()
        assertTrue(box.right - box.left > 300.dp)
        assertTrue(filters().getBoundsInRoot().top >= box.bottom)
    }
}
