package io.github.pintofi.beanbook.app.plugins

/** How an update ended, for a caller that waits for it. */
sealed interface UpdateOutcome {
    /** Installed, and it loaded. */
    data class Kept(val name: String) : UpdateOutcome

    /** Installed, did not load, and the earlier version is back. */
    data class NotKept(val reason: String) : UpdateOutcome

    /** The download or the checks failed; nothing changed. */
    data class Failed(val reason: String) : UpdateOutcome

    /** Not tried: nothing to update, or another change holds the turn. */
    data class Skipped(val reason: String) : UpdateOutcome
}
