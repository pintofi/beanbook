package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.diagnostics.Diagnostics
import io.github.pintofi.beanbook.core.domain.bestEffort

private const val GENERIC = "something went wrong. Details are in Diagnostics"
private const val LONGEST = 160
private val systemNoise =
    Regex("""ENOENT|EACCES|EPERM|errno|Exception|Error\b|\bjava\.|\bandroid\.|\bkotlin\.|\bat \w+\.""")

/**
 * The reason to show a person for a failure. Our own checks say it in plain words, so those messages
 * pass; anything that looks like system text (an errno, a class name) becomes one generic line. The
 * original goes to Diagnostics either way.
 */
internal fun Throwable.plainReason(): String {
    bestEffort { Diagnostics.w("failure", "shown to the user: $this", this) }
    val text = message?.trim()?.removeSuffix(".").orEmpty()
    val ours = this is IllegalArgumentException || this is IllegalStateException ||
        this::class.java.name.startsWith("io.github.pintofi.beanbook")
    return if (ours && text.isNotEmpty() && text.length <= LONGEST && !systemNoise.containsMatchIn(text)) {
        text
    } else {
        GENERIC
    }
}
