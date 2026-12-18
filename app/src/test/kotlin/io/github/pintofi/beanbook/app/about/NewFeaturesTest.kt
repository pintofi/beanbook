package io.github.pintofi.beanbook.app.about

import io.github.pintofi.beanbook.app.BuildConfig
import io.github.pintofi.beanbook.app.MoreSection
import io.github.pintofi.beanbook.app.OpenPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The release guard: a new minor version ships with its page, or with an empty list that says it has nothing to
 * show, so a feature release cannot forget it.
 */
class NewFeaturesTest {
    @Test fun aNewMinorHasItsPage() {
        val (major, minor) = BuildConfig.VERSION_NAME.split('.').map { it.toInt() }
        if (major == 1 && minor == 0) return // 1.0.x predates feature pages
        val page = NEW_FEATURES
        assertNotNull("$major.$minor.0 needs its page in about/NewFeatures.kt", page)
        assertEquals("$major.$minor.0", page!!.first)
    }

    @Test fun openTargetsAreRealPages() {
        NEW_FEATURES?.second?.mapNotNull { it.open }?.forEach { assertNotNull(it, OpenPage.known(it)) }
    }

    @Test fun everyFeatureHasTwoOrThreeStepsAndATimeForEach() {
        NEW_FEATURES?.second?.forEach {
            assertTrue("steps", it.steps.size in 2..3)
            assertEquals("a time for each step", it.steps.size, it.stepAt.size)
            assertTrue("the still frame is within the play", it.stillMs <= it.totalMs)
        }
    }

    @Test fun openTargetsHaveANameForTheButton() {
        NEW_FEATURES?.second?.mapNotNull { it.open }?.forEach { assertNotNull("no name for $it", openLabel(it)) }
    }

    @Test fun everyPageOpenTargetInTheAppHasAName() {
        val targets = listOf("JOURNAL", "BALANCES", "REPORTS", "HOME") + MoreSection.entries.map { "MORE:${it.name}" }
        targets.forEach { assertNotNull("no name for $it", openLabel(it)) }
    }
}
