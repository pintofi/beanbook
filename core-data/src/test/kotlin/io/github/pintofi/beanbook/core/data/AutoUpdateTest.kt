package io.github.pintofi.beanbook.core.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AutoUpdateTest {

    private val wheel = "https://files.pythonhosted.org/packages/26/ad/x/Auto_Bean-0.2.3-py3-none-any.whl"

    private fun install(source: String = "pypi", archive: String = wheel, requires: List<String> = listOf("numpy>=1")) =
        PluginCatalogue.Install(
            source = source, archive = archive, sha256 = "a".repeat(64), version = "0.2.3", strip = "",
            paths = listOf("pkg"), importName = null, requires = requires, modules = listOf("pkg.mod"),
        )

    private fun entry(install: PluginCatalogue.Install? = install()) = PluginCatalogue.Entry(
        id = "auto", name = "auto", kind = "beancount-plugin", description = "", repo = "", licence = "MIT",
        licenceNote = null, status = "supported", statusReason = null, install = install,
    )

    private fun record(source: String = "pypi", upstream: String? = "auto-bean") = InstallRecord(
        name = "auto", version = "0.2.3", source = source, upstream = upstream, archive = wheel,
        sha256 = "a".repeat(64), verified = "published-digest", installedAtEpochMs = 1L,
    )

    private fun release(
        source: String = "pypi",
        archive: String = "https://files.pythonhosted.org/packages/aa/bb/Auto_Bean-0.3.0-py3-none-any.whl",
        verified: String = "published-digest",
        sha256: String? = "b".repeat(64),
        requires: List<String>? = listOf("numpy"),
    ) = UpstreamRelease("0.3.0", archive, sha256, verified, requires, source)

    private fun decide(
        release: UpstreamRelease = release(),
        entry: PluginCatalogue.Entry? = entry(),
        record: InstallRecord? = record(),
        failed: Set<String> = emptySet(),
        provided: Set<String> = emptySet(),
    ) = AutoUpdate.decide("auto", entry, record, release, failed) { it in provided }

    private fun refused(verdict: AutoUpdate.Verdict, reason: String) {
        assertTrue(verdict is AutoUpdate.Verdict.Announce, "expected a refusal, got $verdict")
        assertTrue(reason in verdict.reason, "'${verdict.reason}' does not mention '$reason'")
    }

    @Test
    fun `a release from the same project with a published digest and no new packages installs`() {
        assertEquals(AutoUpdate.Verdict.Install, decide())
    }

    @Test
    fun `a plugin that is not in the catalogue is only announced`() {
        refused(decide(entry = null), "catalogue")
    }

    @Test
    fun `an install whose source is not recorded is only announced`() {
        refused(decide(record = null), "not recorded")
        refused(decide(record = record(upstream = null)), "not recorded")
    }

    @Test
    fun `a version that failed unattended before is not tried again`() {
        refused(decide(failed = setOf("auto@0.3.0")), "failed")
        assertEquals(AutoUpdate.Verdict.Install, decide(failed = setOf("auto@0.2.9", "other@0.3.0")))
    }

    @Test
    fun `a source that changed from PyPI to GitHub is only announced`() {
        refused(decide(release = release(source = "github")), "source changed")
    }

    @Test
    fun `a catalogue that moved the plugin to another project is only announced`() {
        val moved = entry(install(archive = "https://files.pythonhosted.org/p/Other_Bean-1.0-py3-none-any.whl"))
        refused(decide(entry = moved), "moved")
    }

    @Test
    fun `a file from another host is only announced`() {
        refused(decide(release = release(archive = "https://example.invalid/Auto_Bean-0.3.0-py3-none-any.whl")), "host")
    }

    @Test
    fun `a GitHub release has no published digest and is only announced`() {
        val github = "https://codeload.github.com/someone/repo/zip/abc"
        val e = entry(install("github", github))
        val r = record(source = "github", upstream = "someone/repo")
        val rel = release(source = "github", archive = github, verified = "received-only", sha256 = null)
        refused(decide(rel, e, r), "digest")
    }

    @Test
    fun `a release with no published digest is only announced`() {
        refused(decide(release = release(verified = "received-only", sha256 = null)), "digest")
    }

    @Test
    fun `a release that adds a required package is only announced`() {
        refused(decide(release = release(requires = listOf("numpy", "pandas"))), "more packages")
    }

    @Test
    fun `a requirement the app already carries is not a new package`() {
        val rel = release(requires = listOf("numpy", "beancount"))
        refused(decide(release = rel), "more packages")
        assertEquals(AutoUpdate.Verdict.Install, decide(release = rel, provided = setOf("beancount")))
    }

    @Test
    fun `a release that did not name its requirements is only announced`() {
        refused(decide(release = release(requires = null)), "requirements")
    }

    @Test
    fun `a release that needs fewer or the same packages installs, however they are written`() {
        assertEquals(AutoUpdate.Verdict.Install, decide(release = release(requires = emptyList())))
        assertEquals(AutoUpdate.Verdict.Install, decide(release = release(requires = listOf("NumPy"))))
    }

    @Test
    fun `sameOrigin follows the normalised project name and the repository`() {
        assertTrue(AutoUpdate.sameOrigin(record(upstream = "Auto_Bean"), UpstreamRef.PyPI("auto-bean")))
        assertEquals(false, AutoUpdate.sameOrigin(record(upstream = "auto-bean"), UpstreamRef.PyPI("other")))
        assertEquals(false, AutoUpdate.sameOrigin(record(upstream = "auto-bean"), null))
    }
}
