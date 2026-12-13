package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PackageRequirementsTest {

    private val root: File = Files.createTempDirectory("requirements").toFile()

    @AfterTest fun cleanUp() = root.deleteRecursively().let { }

    private fun pkg(name: String, version: String, vararg requires: String) {
        val dist = File(root, "$name-$version.dist-info").apply { mkdirs() }
        File(dist, "METADATA").writeText(
            "Metadata-Version: 2.1\nName: $name\nVersion: $version\n" +
                requires.joinToString("") { "Requires-Dist: $it\n" } + "\nbody\n",
        )
    }

    @Test
    fun `a need that is met, and one that is not`() {
        pkg("numpy", "2.1.0")
        pkg("pandas", "2.2.0", "numpy>=1.26", "tzdata")
        pkg("scipy", "1.0", "numpy<2")

        val unmet = PackageRequirements.unmet(root)

        assertEquals(listOf("scipy"), unmet.map { it.dependant })
        assertEquals("numpy", unmet.single().needs)
        assertEquals("2.1.0", unmet.single().installed)
    }

    @Test
    fun `markers, extras, unreadable specifiers and packages that are not there are not conflicts`() {
        pkg("numpy", "2.1.0")
        pkg("a", "1", "numpy<2; python_version < \"3.0\"", "numpy<2; extra == \"test\"")
        pkg("b", "1", "numpy ~~ nonsense")
        pkg("c", "1", "bundled<1")

        assertTrue(PackageRequirements.unmet(root).isEmpty())
    }

    @Test
    fun `only breakage a change adds is reported`() {
        pkg("numpy", "2.1.0")
        pkg("scipy", "1.0", "numpy<2")
        val before = PackageRequirements.unmet(root)
        pkg("pandas", "3", "numpy<2")

        val added = PackageRequirements.added(before, PackageRequirements.unmet(root))

        assertEquals(listOf("pandas"), added.map { it.dependant })
    }

    @Test
    fun `a requirement with an extra in brackets and parentheses is read`() {
        pkg("numpy", "1.0.0")
        pkg("x", "1", "numpy[extra] (>=2)")

        assertEquals(listOf("x"), PackageRequirements.unmet(root).map { it.dependant })
    }

    @Test
    fun `dependants are the packages whose metadata names a changed one`() {
        pkg("numpy", "2.1.0")
        pkg("pandas", "2.2.0", "numpy>=1.26")
        pkg("other", "1")

        assertEquals(setOf("pandas"), PackageRequirements.dependantsOf(root, setOf("NumPy")))
    }
}
