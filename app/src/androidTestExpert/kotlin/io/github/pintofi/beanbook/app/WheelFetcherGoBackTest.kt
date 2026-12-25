package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.packages.FetchResult
import io.github.pintofi.beanbook.app.packages.WheelFetcher
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Going back to a kept version, on folders built by hand: no network, no engine. */
@RunWith(AndroidJUnit4::class)
class WheelFetcherGoBackTest {
    private val base: File = Files.createTempDirectory("goback").toFile()
    private val root = File(base, "ondemand")
    private val fetcher = WheelFetcher(root, allowed = true, allowNative = false)

    @After fun cleanUp() = base.deleteRecursively().let { }

    /** A package with one module file, listed in its RECORD, at [version]. */
    private fun pkg(into: File, name: String, version: String, vararg requires: String) {
        File(into, "$name/__init__.py").apply { parentFile!!.mkdirs() }.writeText("VERSION = '$version'\n")
        val dist = File(into, "$name-$version.dist-info").apply { mkdirs() }
        File(dist, "METADATA").writeText(
            "Metadata-Version: 2.1\nName: $name\nVersion: $version\n" +
                requires.joinToString("") { "Requires-Dist: $it\n" } + "\n",
        )
        File(dist, "RECORD").writeText("$name/__init__.py,,\n$name-$version.dist-info/METADATA,,\n")
    }

    private fun snapshot(dir: File): Map<String, String> = dir.walkTopDown().filter { it.isFile }
        .associate { it.relativeTo(dir).path to it.readText() }

    @Test
    fun theEarlierFilesComeBackAndTheNewerOnesGo() {
        pkg(root, "numpy", "2.1.0")
        pkg(File(root, ".kept/numpy"), "numpy", "1.26.0")

        assertEquals(mapOf("numpy" to "1.26.0"), fetcher.keptVersions())
        assertTrue(fetcher.goBack("numpy") is FetchResult.Installed)

        assertEquals("VERSION = '1.26.0'\n", File(root, "numpy/__init__.py").readText())
        assertTrue(File(root, "numpy-1.26.0.dist-info").isDirectory)
        assertFalse(File(root, "numpy-2.1.0.dist-info").exists())
        assertTrue("the kept copy is used up", fetcher.keptVersions().isEmpty())
    }

    @Test
    fun aPackageThatNeedsTheNewerOneStopsTheGoBackAndNothingChanges() {
        pkg(root, "numpy", "2.1.0")
        pkg(root, "pandas", "2.2.0", "numpy>=2.0")
        pkg(File(root, ".kept/numpy"), "numpy", "1.26.0")
        val before = snapshot(root)

        val result = fetcher.goBack("numpy")

        assertTrue(result is FetchResult.Failed)
        val reason = (result as FetchResult.Failed).reason
        assertTrue(reason, "pandas 2.2.0 needs numpy>=2.0" in reason)
        assertEquals(before, snapshot(root))
    }

    @Test
    fun withNothingKeptThereIsNothingToGoBackTo() {
        pkg(root, "numpy", "2.1.0")

        assertTrue(fetcher.goBack("numpy") is FetchResult.Failed)
    }

    @Test
    fun theImportCheckAlsoCoversWhatNeedsTheChangedPackage() {
        pkg(root, "numpy", "2.1.0")
        pkg(root, "pandas", "2.2.0", "numpy>=2.0")
        File(root, "numpy-2.1.0.dist-info/top_level.txt").writeText("numpy\n")
        File(root, "pandas-2.2.0.dist-info/top_level.txt").writeText("pandas\n")

        assertEquals(setOf("numpy", "pandas"), fetcher.importNamesOf(listOf("numpy")).toSet())
    }

    @Test
    fun aPackageWithNoRecordIsNotKeptSoNoGoBackIsOffered() {
        pkg(root, "numpy", "2.1.0")
        File(root, "numpy-2.1.0.dist-info/RECORD").delete()

        fetcher.keepCopy(root, "numpy")

        assertTrue(fetcher.keptVersions().isEmpty())
        assertFalse(File(root, ".kept/numpy").exists())
    }

    @Test
    fun aPackageWithARecordIsKeptWithItsFiles() {
        pkg(root, "numpy", "2.1.0")

        fetcher.keepCopy(root, "numpy")

        assertEquals(mapOf("numpy" to "2.1.0"), fetcher.keptVersions())
        assertTrue(File(root, ".kept/numpy/numpy/__init__.py").isFile)
    }
}
