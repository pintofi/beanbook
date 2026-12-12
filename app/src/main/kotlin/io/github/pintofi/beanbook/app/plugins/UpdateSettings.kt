package io.github.pintofi.beanbook.app.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** How often the app may look for newer plugins and packages on its own. Off until the person picks one. */
enum class UpdateInterval(val key: String, val days: Long) {
    OFF("off", 0),
    DAILY("daily", 1),
    WEEKLY("weekly", 7),
    MONTHLY("monthly", 30),
    ;

    companion object {
        fun of(key: String?): UpdateInterval = entries.firstOrNull { it.key == key?.trim() } ?: OFF
    }
}

/**
 * The background update check's settings, on this phone only: one line for the interval and one file for
 * what has been announced already. Neither is in a backup, so a restore never turns checking on.
 */
class UpdateSettings(private val stateDir: File) {
    private val intervalFile get() = File(stateDir, "plugin-updates")
    private val notifiedFile get() = File(stateDir, "plugin-updates-notified")

    /** Observable, so the Plugins screen follows a change. An unreadable file reads as off. */
    var interval: UpdateInterval by mutableStateOf(readInterval())
        private set

    private fun readInterval(): UpdateInterval =
        UpdateInterval.of(runCatching { intervalFile.takeIf { it.isFile }?.readText() }.getOrNull())

    fun saveInterval(value: UpdateInterval) {
        stateDir.mkdirs()
        val tmp = File(stateDir, "plugin-updates.tmp")
        tmp.writeText("${value.key}\n")
        check(tmp.renameTo(intervalFile)) { "could not record the update setting" }
        interval = value
    }

    /** The updates already announced, as `id@version` keys. */
    fun notified(): Set<String> =
        runCatching { notifiedFile.takeIf { it.isFile }?.readLines().orEmpty().filter { it.isNotBlank() }.toSet() }
            .getOrDefault(emptySet())

    /** Replaces what is announced with [keys], so an update that has gone is forgotten and a newer one is news. */
    fun recordNotified(keys: Set<String>) {
        stateDir.mkdirs()
        runCatching { notifiedFile.writeText(keys.sorted().joinToString("\n")) }
    }
}
