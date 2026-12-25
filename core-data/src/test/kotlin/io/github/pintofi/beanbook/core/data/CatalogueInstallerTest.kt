package io.github.pintofi.beanbook.core.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Catalogue plugins install and remove one at a time, and only from the pinned archive. */
class CatalogueInstallerTest {

    private val root: File = Files.createTempDirectory("catalogue").toFile()
    private val installer = CatalogueInstaller(root)

    @AfterTest
    fun cleanUp() = root.deleteRecursively().let { }

    private fun zip(vararg files: Pair<String, String>): ByteArray =
        ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use { zip ->
                files.forEach { (name, text) ->
                    zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
                }
            }
        }.toByteArray()

    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun entry(
        id: String,
        archive: ByteArray,
        paths: List<String>,
        strip: String = "",
        importName: String? = null,
    ) =
        PluginCatalogue.Entry(
            id = id, name = id, kind = "beancount-plugin", description = "", repo = "", licence = "MIT",
            licenceNote = null, status = "supported", statusReason = null,
            install = PluginCatalogue.Install(
                source = "github", archive = "https://example.invalid/a.zip", sha256 = sha(archive),
                version = "abc123", strip = strip, paths = paths, importName = importName,
                requires = emptyList(), modules = listOf("$id.plugin"),
            ),
        )

    @Test
    fun `the named package is taken out of a GitHub archive and nothing else`() {
        val archive = zip(
            "repo-abc/src/lazy/__init__.py" to "", "repo-abc/src/lazy/valuation.py" to "x = 1",
            "repo-abc/tests/test_x.py" to "", "repo-abc/README.md" to "",
        )
        val lazy = entry("lazy.valuation", archive, listOf("src/lazy"), strip = "repo-abc/")

        val site = installer.installCode(lazy, archive).getOrThrow()
        installer.markInstalled(lazy)

        assertTrue(File(site, "lazy/valuation.py").isFile)
        assertFalse(File(site, "tests").exists())
        assertFalse(File(site, "README.md").exists())
        assertEquals(mapOf("lazy.valuation" to "abc123"), installer.installed())
    }

    @Test
    fun `a single-file plugin and a root-level extension`() {
        val single = zip("m-1/mortgage.py" to "def f(): pass")
        val mortgage = entry("beancount-mortgage", single, listOf("mortgage.py"), strip = "m-1/")
        val _ = installer.installCode(mortgage, single).getOrThrow()
        assertTrue(File(installer.siteFor("beancount-mortgage"), "mortgage.py").isFile)

        val rootLevel = zip("s-1/__init__.py" to "", "s-1/templates/Summary.html" to "")
        val summary = entry(
            "fava-portfolio-summary", rootLevel, listOf(""), strip = "s-1/", importName = "fava_portfolio_summary",
        )
        val _ = installer.installCode(summary, rootLevel).getOrThrow()
        val template = File(
            installer.siteFor("fava-portfolio-summary"),
            "fava_portfolio_summary/templates/Summary.html",
        )
        assertTrue(template.isFile)
    }

    @Test
    fun `an archive that is not the pinned one is refused and leaves nothing`() {
        val pinned = zip("p/__init__.py" to "")
        val other = zip("p/__init__.py" to "import os; os.remove('/')")
        val result = installer.installCode(entry("p", pinned, listOf("p")), other)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("does not match"))
        assertEquals(emptyList<String>(), root.list().orEmpty().toList())
    }

    @Test
    fun `a member escaping the folder is refused`() {
        val evil = zip("p/../../outside.py" to "")
        val result = installer.installCode(entry("p", evil, listOf("p")), evil)
        assertTrue(result.isFailure)
        assertFalse(File(root.parentFile, "outside.py").exists())
    }

    @Test
    fun `removing one plugin leaves the other, and an unfinished install is not reported`() {
        val a = zip("a/__init__.py" to ""); val b = zip("b/__init__.py" to "")
        val first = entry("a", a, listOf("a")); val second = entry("b", b, listOf("b"))
        val _ = installer.installCode(first, a).getOrThrow(); installer.markInstalled(first)
        val _ = installer.installCode(second, b).getOrThrow()

        assertEquals(setOf("a"), installer.installed().keys, "b's packages never finished, so b is not installed")
        installer.remove("a")
        assertFalse(File(root, "a").exists())
        assertTrue(File(root, "b").exists())
    }

    private fun versioned(id: String, archive: ByteArray, version: String, paths: List<String>) =
        entry(id, archive, paths).let { it.copy(install = it.install!!.copy(version = version)) }

    @Test
    fun `an update keeps the version it replaces, and rollback brings it back`() {
        val v1 = zip("p/__init__.py" to "VERSION = 1"); val v2 = zip("p/__init__.py" to "VERSION = 2")
        val one = versioned("p", v1, "v1", listOf("p")); val two = versioned("p", v2, "v2", listOf("p"))
        val _ = installer.installCode(one, v1).getOrThrow(); installer.markInstalled(one)

        val _ = installer.upgradeCode(two, v2).getOrThrow(); installer.markInstalled(two); installer.proven("p")

        assertEquals("VERSION = 2", File(installer.siteFor("p"), "p/__init__.py").readText())
        assertEquals(mapOf("p" to "v2"), installer.installed())
        assertTrue(installer.hasPrevious("p"))
        assertEquals("v1", installer.previousVersion("p"))

        installer.rollback("p").getOrThrow()

        assertEquals("VERSION = 1", File(installer.siteFor("p"), "p/__init__.py").readText())
        assertEquals(mapOf("p" to "v1"), installer.installed())
        assertFalse(installer.hasPrevious("p"), "the version that was rolled back is dropped")
    }

    @Test
    fun `an update killed while it is still being tried is undone at the next start`() {
        val v1 = zip("p/__init__.py" to "VERSION = 1"); val v2 = zip("p/__init__.py" to "VERSION = 2")
        val one = versioned("p", v1, "v1", listOf("p")); val two = versioned("p", v2, "v2", listOf("p"))
        val _ = installer.installCode(one, v1).getOrThrow(); installer.markInstalled(one)
        val _ = installer.upgradeCode(two, v2).getOrThrow(); installer.markInstalled(two)
        // The process ends here: the update is installed in full but was never shown to load.

        val restarted = CatalogueInstaller(root)

        assertEquals(listOf("p"), restarted.recover())
        assertEquals("VERSION = 1", File(restarted.siteFor("p"), "p/__init__.py").readText())
        assertEquals(mapOf("p" to "v1"), restarted.installed())
    }

    @Test
    fun `an update shown to work is kept across a restart and keeps its earlier version`() {
        val v1 = zip("p/__init__.py" to "VERSION = 1"); val v2 = zip("p/__init__.py" to "VERSION = 2")
        val one = versioned("p", v1, "v1", listOf("p")); val two = versioned("p", v2, "v2", listOf("p"))
        val _ = installer.installCode(one, v1).getOrThrow(); installer.markInstalled(one)
        val _ = installer.upgradeCode(two, v2).getOrThrow(); installer.markInstalled(two); installer.proven("p")

        val restarted = CatalogueInstaller(root)

        assertEquals(emptyList(), restarted.recover())
        assertEquals(mapOf("p" to "v2"), restarted.installed())
        assertTrue(restarted.hasPrevious("p"))
    }

    @Test
    fun `an update that fails the checks leaves the installed version exactly as it was`() {
        val v1 = zip("p/__init__.py" to "VERSION = 1"); val bad = zip("p/__init__.py" to "evil")
        val one = versioned("p", v1, "v1", listOf("p"))
        val _ = installer.installCode(one, v1).getOrThrow(); installer.markInstalled(one)
        // The catalogue pins v2's hash; what arrives is something else.
        val two = versioned("p", zip("p/__init__.py" to "VERSION = 2"), "v2", listOf("p"))

        val result = installer.upgradeCode(two, bad)

        assertTrue(result.isFailure)
        assertEquals("VERSION = 1", File(installer.siteFor("p"), "p/__init__.py").readText())
        assertEquals(mapOf("p" to "v1"), installer.installed())
        assertFalse(installer.hasPrevious("p"))
        assertEquals(listOf("p"), root.list().orEmpty().toList())
    }

    @Test
    fun `a second update replaces the version kept, so only one is held`() {
        val v1 = zip("p/__init__.py" to "1"); val v2 = zip("p/__init__.py" to "2"); val v3 = zip("p/__init__.py" to "3")
        val e1 = versioned("p", v1, "v1", listOf("p")); val e2 = versioned("p", v2, "v2", listOf("p"))
        val e3 = versioned("p", v3, "v3", listOf("p"))
        val _ = installer.installCode(e1, v1).getOrThrow(); installer.markInstalled(e1)
        val _ = installer.upgradeCode(e2, v2).getOrThrow(); installer.markInstalled(e2)
        val _ = installer.upgradeCode(e3, v3).getOrThrow(); installer.markInstalled(e3); installer.proven("p")

        assertEquals("v2", installer.previousVersion("p"))
    }

    @Test
    fun `the version kept is not installed, not on the path, and goes when the plugin is removed`() {
        val v1 = zip("p/__init__.py" to "1"); val v2 = zip("p/__init__.py" to "2")
        val e1 = versioned("p", v1, "v1", listOf("p")); val e2 = versioned("p", v2, "v2", listOf("p"))
        val _ = installer.installCode(e1, v1).getOrThrow(); installer.markInstalled(e1)
        val _ = installer.upgradeCode(e2, v2).getOrThrow(); installer.markInstalled(e2); installer.proven("p")

        assertEquals(setOf("p"), installer.installed().keys, "the dot folder is not a plugin")
        assertTrue(File(root, ".p-previous").isDirectory)

        installer.remove("p")

        assertEquals(emptyList<String>(), root.list().orEmpty().toList())
    }

    @Test
    fun `rollback with nothing kept is refused and changes nothing`() {
        val v1 = zip("p/__init__.py" to "1")
        val e1 = versioned("p", v1, "v1", listOf("p"))
        val _ = installer.installCode(e1, v1).getOrThrow(); installer.markInstalled(e1)

        assertTrue(installer.rollback("p").isFailure)
        assertEquals(mapOf("p" to "v1"), installer.installed())
    }

    @Test
    fun `an update of a plugin that is not installed is refused`() {
        val v2 = zip("p/__init__.py" to "2")
        assertTrue(installer.upgradeCode(versioned("p", v2, "v2", listOf("p")), v2).isFailure)
        assertEquals(emptyList<String>(), root.list().orEmpty().toList())
    }

    @Test
    fun `an update is offered when the shipped version differs from the installed one`() {
        val a = zip("p/__init__.py" to "")
        val shipped = versioned("p", a, "v2", listOf("p"))
        assertTrue(shipped.updatesFrom("v1"))
        assertFalse(shipped.updatesFrom("v2"))
        assertFalse(shipped.copy(install = null).updatesFrom("v1"))
    }

    @Test
    fun `the shipped catalogue parses, and every entry it pins is installable in principle`() {
        val catalogue = PluginCatalogue.parse(File("../catalog/plugins.json").readText())
        assertTrue(catalogue.entries.size >= 36, "expected every awesome-beancount plugin plus beancount-interpolate")
        catalogue.entries.forEach { item ->
            val install = item.install
            assertTrue(install != null, "${item.id} has no install pin")
            assertTrue(install.paths.isNotEmpty(), "${item.id} names no code")
            // An importer is run by an import workflow, not named in a ledger.
            if (item.kind != "beancount-importer") {
                assertTrue(install.modules.isNotEmpty(), "${item.id} names nothing a ledger could use")
            }
        }
    }

    private fun folderWith(name: String, version: String?) {
        File(root, "$name/site").mkdirs()
        File(root, "$name/site/code.py").writeText(name)
        if (version != null) File(root, "$name/installed-version").writeText(version)
    }

    @Test
    fun `an update killed before it was recorded puts the working version back`() {
        // upgradeCode ran (new folder in place, no version file yet), then the process died.
        folderWith(".lazy-previous", "v1")
        folderWith("lazy", null)

        assertEquals(listOf("lazy"), installer.recover())

        assertEquals(mapOf("lazy" to "v1"), installer.installed())
        assertFalse(File(root, ".lazy-previous").exists())
    }

    @Test
    fun `an update killed between the two moves puts the working version back`() {
        // The installed folder was set aside and the new one was not yet moved in.
        folderWith(".lazy-previous", "v1")

        assertEquals(listOf("lazy"), installer.recover())

        assertEquals(mapOf("lazy" to "v1"), installer.installed())
    }

    @Test
    fun `a rollback killed between its moves ends on the earlier version`() {
        // The current folder was set aside as failed; the earlier one was not yet moved in.
        folderWith(".lazy-failed", "v2")
        folderWith(".lazy-previous", "v1")

        installer.recover()

        assertEquals(mapOf("lazy" to "v1"), installer.installed())
        assertFalse(File(root, ".lazy-failed").exists())
    }

    @Test
    fun `a finished update keeps its earlier version to go back to`() {
        folderWith("lazy", "v2")
        folderWith(".lazy-previous", "v1")

        assertEquals(emptyList(), installer.recover())

        assertEquals(mapOf("lazy" to "v2"), installer.installed())
        assertEquals("v1", installer.previousVersion("lazy"))
    }

    @Test
    fun `an earlier version without a version file is not put back over nothing`() {
        folderWith(".lazy-previous", null)

        assertEquals(emptyList(), installer.recover())

        assertEquals(emptyMap(), installer.installed())
    }

    @Test
    fun `staging leftovers are deleted and a half installed plugin is not listed`() {
        folderWith(".lazy-staging", null)
        folderWith("fresh", null)

        installer.recover()

        assertFalse(File(root, ".lazy-staging").exists())
        assertEquals(emptyMap(), installer.installed())
    }

    @Test
    fun `the first look at the installed plugins in a process recovers them`() {
        folderWith(".lazy-previous", "v1")
        folderWith("lazy", null)

        assertEquals(mapOf("lazy" to "v1"), CatalogueInstaller(root).installed())
    }

    @Test
    fun `marking a plugin installed leaves no temporary file`() {
        val archive = zip("src/lazy/__init__.py" to "")
        val lazy = entry("lazy.valuation", archive, listOf("src/lazy"))
        val _ = installer.installCode(lazy, archive).getOrThrow()

        installer.markInstalled(lazy)

        assertEquals(mapOf("lazy.valuation" to "abc123"), installer.installed())
        assertFalse(File(root, "lazy.valuation/installed-version.tmp").exists())
    }
}
