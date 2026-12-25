package io.github.pintofi.beanbook.app.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pintofi.beanbook.app.diagnostics.orLog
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
 * The background update settings, on this phone only: one line for the interval and whether plugins and
 * packages install by themselves (`weekly auto-plugins auto-packages`), one file for what has been
 * announced already, and one for the versions that failed to install on their own. None is in a backup,
 * so a restore never turns checking or installing on.
 */
class UpdateSettings(private val stateDir: File) {
    private val intervalFile get() = File(stateDir, "plugin-updates")
    private val notifiedFile get() = File(stateDir, "plugin-updates-notified")
    private val failedFile get() = File(stateDir, "plugin-updates-failed")

    /** Observable, so the Plugins screen follows a change. An unreadable file reads as off. */
    var interval: UpdateInterval by mutableStateOf(read().interval)
        private set

    /** Whether found plugin updates install by themselves. Only ever on with an interval chosen. */
    var autoPlugins: Boolean by mutableStateOf(read().plugins)
        private set

    /** Whether found package updates install by themselves. Only ever on with an interval chosen. */
    var autoPackages: Boolean by mutableStateOf(read().packages)
        private set

    private class Words(val interval: UpdateInterval, val plugins: Boolean, val packages: Boolean)

    private fun read(): Words {
        val words = runCatching { intervalFile.takeIf { it.isFile }?.readText() }.getOrNull()
            ?.trim()?.split(Regex("\\s+")).orEmpty()
        val interval = UpdateInterval.of(words.firstOrNull())
        val on = interval != UpdateInterval.OFF
        return Words(interval, on && "auto-plugins" in words.drop(1), on && "auto-packages" in words.drop(1))
    }

    private fun write(value: UpdateInterval, plugins: Boolean, packages: Boolean) {
        val on = value != UpdateInterval.OFF
        val keepPlugins = on && plugins
        val keepPackages = on && packages
        stateDir.mkdirs()
        val tmp = File(stateDir, "plugin-updates.tmp")
        val flags = listOfNotNull("auto-plugins".takeIf { keepPlugins }, "auto-packages".takeIf { keepPackages })
        tmp.writeText((listOf(value.key) + flags).joinToString(" ") + "\n")
        check(tmp.renameTo(intervalFile)) { "could not record the update setting" }
        interval = value
        autoPlugins = keepPlugins
        autoPackages = keepPackages
    }

    /** Choosing off also turns installing by themselves off: it has nothing to run on. */
    fun saveInterval(value: UpdateInterval) = write(value, autoPlugins, autoPackages)

    fun saveAutoPlugins(value: Boolean) = write(interval, value, autoPackages)

    fun saveAutoPackages(value: Boolean) = write(interval, autoPlugins, value)

    /** The `id@version` keys that failed to install on their own; they are never tried that way again. */
    fun failed(): Set<String> =
        runCatching { failedFile.takeIf { it.isFile }?.readLines().orEmpty().filter { it.isNotBlank() }.toSet() }
            .getOrDefault(emptySet())

    fun recordFailed(key: String) {
        stateDir.mkdirs()
        orLog("record a failed update") { failedFile.writeText((failed() + key).sorted().joinToString("\n")) }
    }

    /** The updates already announced, as `id@version` keys. */
    fun notified(): Set<String> =
        runCatching { notifiedFile.takeIf { it.isFile }?.readLines().orEmpty().filter { it.isNotBlank() }.toSet() }
            .getOrDefault(emptySet())

    /** Replaces what is announced with [keys], so an update that has gone is forgotten and a newer one is news. */
    fun recordNotified(keys: Set<String>) {
        stateDir.mkdirs()
        orLog("record a notified update") { notifiedFile.writeText(keys.sorted().joinToString("\n")) }
    }
}
