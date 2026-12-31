package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.SmsSenderRules
import io.github.pintofi.beanbook.core.domain.SmsSenders
import java.io.File

/**
 * The senders whose texts are read, and the switch for reading them, for the whole app: a first line `on` or `off`,
 * then one sender per line, after `off` and a tab when it is switched off. It holds only the names the person typed.
 * A line that is not a usable sender is skipped on reading, so a damaged file never stops the app; no file means off
 * with no senders.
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

    fun encode(senders: SmsSenders): String {
        val lines = senders.senders.map { if (it in senders.off) OFF + it else it }
        return (listOf(if (senders.enabled) "on" else "off") + lines).joinToString("\n", postfix = "\n")
    }

    fun decode(text: String): SmsSenders {
        val lines = text.lines()
        // A sender holds no tab, so the mark cannot be part of a name, and a version without it skips the line.
        val read = lines.drop(1)
            .mapNotNull { line -> SmsSenderRules.clean(line.removePrefix(OFF))?.let { it to line.startsWith(OFF) } }
            .distinctBy { it.first.lowercase() }
            .take(SmsSenderRules.MAX_SENDERS)
        return SmsSenders(
            lines.firstOrNull()?.trim() == "on",
            read.map { it.first },
            read.filter { it.second }.map { it.first }.toSet(),
        )
    }

    private companion object {
        const val OFF = "off\t"
    }
}
