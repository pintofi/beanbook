package io.github.pintofi.beanbook.app.about

import io.github.pintofi.beanbook.app.BuildConfig
import io.github.pintofi.beanbook.app.OpenPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The release guard: a new minor version ships with its page, so a feature release cannot forget it. */
class NewFeaturesTest {
    @Test fun aNewMinorHasItsPage() {
        val (major, minor) = BuildConfig.VERSION_NAME.split('.').map { it.toInt() }
        if (major == 1 && minor == 0) return // 1.0.x predates feature pages
        val page = NEW_FEATURES
        assertNotNull("$major.$minor.0 needs its page in about/NewFeatures.kt", page)
        assertEquals("$major.$minor.0", page!!.first)
        assertTrue("the page is empty", page.second.isNotEmpty())
    }

    @Test fun openTargetsAreRealPages() {
        NEW_FEATURES?.second?.mapNotNull { it.open }?.forEach { assertNotNull(it, OpenPage.known(it)) }
    }
}
