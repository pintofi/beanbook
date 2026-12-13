package io.github.pintofi.beanbook.app.packages

import io.github.pintofi.beanbook.core.data.AutoUpdate

/**
 * Whether a set of package updates may install without anyone looking at it first. Stricter than one
 * plugin because packages are shared: a bad one breaks every plugin that imports it, and the engine restarts.
 *
 * All of the updates must be newer versions of packages already fetched (never a new one a newer package now
 * needs), come from PyPI's file host, where the digest was published and checked, and none may have failed to
 * install on its own before. One update that fails any of this makes the whole set announce-only, because
 * installing part of a set can leave packages that no longer fit together.
 */
object AutoPackages {
    private const val PYPI_FILES = "https://files.pythonhosted.org/"

    fun key(update: PackageUpdate): String = "pkg:${update.name}@${update.to}"

    fun decide(updates: List<PackageUpdate>, failed: Set<String>): AutoUpdate.Verdict {
        if (updates.isEmpty()) return AutoUpdate.Verdict.Announce("nothing to update")
        updates.forEach { update ->
            when {
                update.from == null -> return AutoUpdate.Verdict.Announce("it needs a package not fetched before")
                key(update) in failed -> return AutoUpdate.Verdict.Announce("this version failed to install before")
                !update.wheel.url.startsWith(PYPI_FILES) ->
                    return AutoUpdate.Verdict.Announce("${update.name} has no published digest")
            }
        }
        return AutoUpdate.Verdict.Install
    }
}
