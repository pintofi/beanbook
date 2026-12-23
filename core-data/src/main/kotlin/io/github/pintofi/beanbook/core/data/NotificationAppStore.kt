package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.NotificationAppRules
import io.github.pintofi.beanbook.core.domain.NotificationApps
import java.io.File

/**
 * The apps whose notifications are read, and the switch for reading them: a first line `on` or `off`, then one package
 * name per line. A line that is not a package name is skipped on reading; no file means off with no apps.
 */
class NotificationAppStore(private val workspace: ProjectWorkspace) {

    private val file: File get() = workspace.notificationAppsFile

    fun load(): NotificationApps = file.takeIf { it.isFile }?.let { decode(it.readText()) } ?: NotificationApps()

    fun save(apps: NotificationApps) {
        val clean = decode(encode(apps))
        if (!clean.enabled && clean.packages.isEmpty()) {
            file.delete()
            return
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        Durable.writeText(tmp, encode(clean))
        check(tmp.renameTo(file)) { "could not save the notification apps" }
        file.parentFile?.let(Durable::syncDirectory)
    }

    fun encode(apps: NotificationApps): String =
        (listOf(if (apps.enabled) "on" else "off") + apps.packages).joinToString("\n", postfix = "\n")

    fun decode(text: String): NotificationApps {
        val lines = text.lines()
        val names = lines.drop(1).mapNotNull { NotificationAppRules.clean(it) }.distinct()
        return NotificationApps(lines.firstOrNull()?.trim() == "on", names.take(NotificationAppRules.MAX_APPS))
    }
}
