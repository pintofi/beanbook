package io.github.pintofi.beanbook.core.data

/**
 * Whether a newer plugin may be installed without anyone looking at it first.
 *
 * An unattended install runs upstream code nobody has read, so the rule is strict and every refusal says
 * why: the update is then only announced, and the person installs it on the Plugins screen as before. All of
 * these must hold:
 *
 *  - the plugin was installed from the catalogue, and its record says where it came from;
 *  - it has not failed to install unattended at this version before;
 *  - the release comes from the same source and the same project or repository as the install, and the
 *    catalogue has not moved the plugin elsewhere since;
 *  - the file is on the source's own file host, and the source published its digest, which was checked.
 *    A GitHub archive has no published digest, so those are always announced only;
 *  - the release names its requirements and adds no package the installed version did not need, other than
 *    ones the app already carries;
 *
 * Pure, so each refusal is tested without a network.
 */
object AutoUpdate {

    sealed interface Verdict {
        /** Safe to install without asking. */
        data object Install : Verdict

        /** Tell the person, and leave the install to them. [reason] is for Diagnostics, never for display. */
        data class Announce(val reason: String) : Verdict
    }

    private val FILE_HOST = mapOf("pypi" to "https://files.pythonhosted.org/")

    fun decide(
        id: String,
        entry: PluginCatalogue.Entry?,
        record: InstallRecord?,
        release: UpstreamRelease,
        failed: Set<String>,
        /** Whether the app already carries a package, so a requirement on it needs nothing fetched. */
        isProvided: (String) -> Boolean = { false },
    ): Verdict {
        if (entry == null) return Verdict.Announce("not a catalogue plugin")
        if (record == null || record.source.isBlank() || record.upstream == null) {
            return Verdict.Announce("its source is not recorded")
        }
        if ("$id@${release.version}" in failed) return Verdict.Announce("this version failed to install before")
        if (release.source != record.source) return Verdict.Announce("the source changed")
        if (!sameOrigin(record, entry.upstream)) return Verdict.Announce("the catalogue moved the plugin")
        val host = FILE_HOST[release.source] ?: return Verdict.Announce("no published digest from ${release.source}")
        if (!release.archive.startsWith(host)) return Verdict.Announce("the file is not on the source's file host")
        if (release.verified != "published-digest" || release.sha256 == null) {
            return Verdict.Announce("the source published no digest")
        }
        val offered = release.requires ?: return Verdict.Announce("the release did not name its requirements")
        val had = entry.install?.requires.orEmpty().map(::requirementName).toSet()
        val added = offered.map(::requirementName).filterNot { it in had || isProvided(it) }
        if (added.isNotEmpty()) return Verdict.Announce("it needs more packages")
        return Verdict.Install
    }

    /** Whether the install [record] and what the catalogue lists now point at the same project or repository. */
    fun sameOrigin(record: InstallRecord, upstream: UpstreamRef?): Boolean {
        val recorded = record.upstream ?: return false
        return when (upstream) {
            is UpstreamRef.PyPI -> record.source == "pypi" && UpstreamRef.normalise(recorded) == upstream.project
            is UpstreamRef.GitHub -> record.source == "github" && recorded.equals(upstream.repo, ignoreCase = true)
            is UpstreamRef.Chaquopy, null -> false
        }
    }

    private fun requirementName(line: String): String =
        UpstreamRef.normalise(line.trim().split(Regex("""[\s<>=!~;\[(]"""), limit = 2)[0])
}
