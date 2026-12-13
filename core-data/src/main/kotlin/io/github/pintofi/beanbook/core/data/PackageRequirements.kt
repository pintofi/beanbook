package io.github.pintofi.beanbook.core.data

import java.io.File

/**
 * What the fetched packages in a folder say they need from each other, and which of those needs are not met.
 *
 * Read from each package's own `METADATA`. Only plain lines count: one with an environment marker or an extra
 * (`; python_version < "3.9"`, `; extra == "test"`) is skipped, as the resolver skips it, and so is a specifier
 * that is not understood or a package that is not in the folder (it may be one the app carries). So this finds a
 * conflict only when the metadata states it, which is all that can be checked without importing.
 */
object PackageRequirements {

    /** [dependant] at [dependantVersion] needs [needs] to satisfy [spec], and [installed] is what is there. */
    data class Unmet(
        val dependant: String,
        val dependantVersion: String,
        val needs: String,
        val spec: String,
        val installed: String,
    )

    /** A need: [name] normalised, and the specifier text as written. */
    data class Need(val name: String, val spec: String)

    private val LINE = Regex("""^([A-Za-z0-9][A-Za-z0-9._-]*)\s*(.*)$""")

    /** The plain needs of the package whose `*.dist-info` folder is [dist]. */
    fun needsOf(dist: File): List<Need> = runCatching {
        File(dist, "METADATA").readLines().takeWhile { it.isNotBlank() }
            .filter { it.startsWith("Requires-Dist:") }
            .map { it.removePrefix("Requires-Dist:").trim() }
            .filterNot { ';' in it }
            .mapNotNull { text ->
                val m = LINE.matchEntire(text.replace(Regex("""\[[^\]]*]"""), "")) ?: return@mapNotNull null
                Need(UpstreamRef.normalise(m.groupValues[1]), m.groupValues[2].trim())
            }
    }.getOrDefault(emptyList())

    /** Every need in [root] that the installed packages do not meet. */
    fun unmet(root: File): List<Unmet> {
        val versions = PackageRecords.Legacy.read(root).associate { it.name to it.version }
        val dists = root.listFiles().orEmpty().filter { it.isDirectory && it.name.endsWith(".dist-info") }
        return dists.flatMap { dist ->
            val (name, version) = identity(dist) ?: return@flatMap emptyList()
            needsOf(dist).mapNotNull { need ->
                val have = versions[need.name] ?: return@mapNotNull null
                val specifiers = PySpecifiers.parseOrNull(need.spec) ?: return@mapNotNull null
                val parsed = Pep440.parseOrNull(have) ?: return@mapNotNull null
                if (specifiers.matches(parsed)) null else Unmet(name, version, need.name, need.spec, have)
            }
        }.sortedWith(compareBy({ it.dependant }, { it.needs }))
    }

    /** Needs that [after] has and [before] did not: the breakage a change would add, not what was already there. */
    fun added(before: List<Unmet>, after: List<Unmet>): List<Unmet> {
        val known = before.map { Triple(it.dependant, it.needs, it.spec) }.toSet()
        return after.filterNot { Triple(it.dependant, it.needs, it.spec) in known }
    }

    /** Packages in [root] whose metadata names any of [changed]: what an import check should cover as well. */
    fun dependantsOf(root: File, changed: Set<String>): Set<String> {
        val wanted = changed.map(UpstreamRef::normalise).toSet()
        val dists = root.listFiles().orEmpty().filter { it.isDirectory && it.name.endsWith(".dist-info") }
        return dists.mapNotNull { dist ->
            val (name, _) = identity(dist) ?: return@mapNotNull null
            name.takeIf { needsOf(dist).any { it.name in wanted } }
        }.toSet()
    }

    private val DIST = Regex("""^(.+?)-([0-9][^-]*)\.dist-info$""")

    private fun identity(dist: File): Pair<String, String>? =
        DIST.matchEntire(dist.name)?.destructured?.let { (n, v) -> UpstreamRef.normalise(n) to v }
}
