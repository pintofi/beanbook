package io.github.pintofi.beanbook.app.diagnostics

import io.github.pintofi.beanbook.core.domain.bestEffort

/** Runs [block]; a failure the person could notice goes to Diagnostics as [what] instead of vanishing. */
internal inline fun orLog(what: String, block: () -> Unit) {
    val _ = runCatching(block).onFailure { bestEffort { Diagnostics.w("app", "could not $what", it) } }
}
