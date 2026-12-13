package io.github.pintofi.beanbook.app.plugins

/**
 * When an update may install on its own. Each answer is a reason not to, or null when the phone is quiet.
 * Pure, so every refusal is tested; the worker reads the facts from the app and asks here.
 */
internal object UpdateGates {
    fun reasonNotToInstall(
        appInFront: Boolean,
        keepingWork: Boolean,
        unfinishedSave: Boolean,
        scriptRunning: Boolean,
        sharingOn: Boolean,
    ): String? = when {
        appInFront -> "Beanbook is open"
        keepingWork -> "an install or a save is running"
        unfinishedSave -> "a save has not finished"
        scriptRunning -> "a script is running"
        sharingOn -> "Share on Wi-Fi is on"
        else -> null
    }

    /** A job that could not run yet is tried again this many times, then left to the next check. */
    const val MAX_ATTEMPTS = 5
}
