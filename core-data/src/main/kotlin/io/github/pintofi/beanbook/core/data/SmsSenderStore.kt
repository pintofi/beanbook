package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.SmsSenderRules
import io.github.pintofi.beanbook.core.domain.SmsSenders
import java.io.File

/**
 * The senders whose texts are read, and the switch for reading them, for the whole app: a first line `on` or `off`,
 * then one sender per line. It holds only the names the person typed. A line that is not a usable sender is skipped
 * on reading, so a damaged file never stops the app; no file means off with no senders.
 */
class SmsSenderStore(private val workspace: ProjectWorkspace) {

    private val file: File get() = workspace.smsSendersFile

    fun load(): SmsSenders = file.takeIf { it.isFile }?.let { decode(it.readText()) } ?: SmsSenders()

    fun save(senders: SmsSenders) {
        val clean = decode(encode(senders))
        if (!clean.enabled && clean.senders.isEmpty()) {
            file.delete()
            return
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        Durable.writeText(tmp, encode(clean))
        check(tmp.renameTo(file)) { "could not save the text senders" }
        file.parentFile?.let(Durable::syncDirectory)
    }

    fun encode(senders: SmsSenders): String =
        (listOf(if (senders.enabled) "on" else "off") + senders.senders).joinToString("\n", postfix = "\n")

    fun decode(text: String): SmsSenders {
        val lines = text.lines()
        val names = lines.drop(1).mapNotNull { SmsSenderRules.clean(it) }.distinctBy { it.lowercase() }
        return SmsSenders(lines.firstOrNull()?.trim() == "on", names.take(SmsSenderRules.MAX_SENDERS))
    }
}
