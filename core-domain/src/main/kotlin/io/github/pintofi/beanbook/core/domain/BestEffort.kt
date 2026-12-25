package io.github.pintofi.beanbook.core.domain

/** Runs [block] where a failure changes nothing: cleanup, or a step that has a safe fallback. */
fun bestEffort(block: () -> Unit) {
    val _ = runCatching(block)
}
