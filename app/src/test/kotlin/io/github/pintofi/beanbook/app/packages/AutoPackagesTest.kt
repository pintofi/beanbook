package io.github.pintofi.beanbook.app.packages

import io.github.pintofi.beanbook.core.data.AutoUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPackagesTest {
    private fun update(
        name: String = "pkg",
        from: String? = "1.0",
        url: String = "https://files.pythonhosted.org/p/pkg-2.0-py3-none-any.whl",
    ) = PackageUpdate(name, from, "2.0", Wheel(name, "2.0", url, "a".repeat(64), native = false))

    private fun reason(verdict: AutoUpdate.Verdict) = (verdict as AutoUpdate.Verdict.Announce).reason

    @Test
    fun newerPyPiPackagesInstall() {
        assertEquals(AutoUpdate.Verdict.Install, AutoPackages.decide(listOf(update(), update("other")), emptySet()))
    }

    @Test
    fun nothingFoundIsNotAnInstall() {
        assertTrue(AutoPackages.decide(emptyList(), emptySet()) is AutoUpdate.Verdict.Announce)
    }

    @Test
    fun aPackageNotFetchedBeforeMakesTheWholeSetAnnounceOnly() {
        val set = listOf(update(), update("new", from = null))
        assertTrue("fetched before" in reason(AutoPackages.decide(set, emptySet())))
    }

    @Test
    fun aChaquopyPackageHasNoPublishedDigestAndMakesTheSetAnnounceOnly() {
        val chaquopy = update("numpy", url = "https://chaquo.com/pypi-13.1/numpy/numpy-2.0-cp313-android.whl")
        assertTrue("digest" in reason(AutoPackages.decide(listOf(update(), chaquopy), emptySet())))
    }

    @Test
    fun aHostThatOnlyLooksLikePyPiIsRefused() {
        val fake = update(url = "https://files.pythonhosted.org.evil.example/p/pkg.whl")
        assertTrue(AutoPackages.decide(listOf(fake), emptySet()) is AutoUpdate.Verdict.Announce)
    }

    @Test
    fun aVersionThatFailedBeforeIsNotTriedAgainButANewerOneIs() {
        assertTrue("failed" in reason(AutoPackages.decide(listOf(update()), setOf("pkg:pkg@2.0"))))
        assertEquals(AutoUpdate.Verdict.Install, AutoPackages.decide(listOf(update()), setOf("pkg:pkg@1.9")))
    }
}
