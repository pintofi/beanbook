package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.DateStyle
import io.github.pintofi.beanbook.core.domain.Direction
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import io.github.pintofi.beanbook.core.domain.NumberStyle
import io.github.pintofi.beanbook.core.domain.ShareRules
import java.io.File

/**
 * The layouts that read a bank message, per project: each ledger has its own bank accounts.
 *
 * Kept outside the project like the share rules, so an export and the mirror carry no record, and it holds only
 * what the person wrote about the shape of a message (its fixed words and blanks), never a message itself. One
 * `on|off<TAB>name<TAB>OUT|IN<TAB>currency<TAB>numbers<TAB>dates<TAB>bank account<TAB>template` line per layout.
 * A line that is not a usable layout is skipped on reading, so a damaged file never stops the entry form.
 * A line reading [ALL_OFF] switches every layout off at once; a version that does not know it skips it.
 */
class MessageLayoutStore(private val workspace: ProjectWorkspace) {

    private fun fileFor(projectId: String): File =
        workspace.messageLayoutsDir.resolve(workspace.projectDir(projectId).name)

    fun load(projectId: String): List<MessageLayout> =
        fileFor(projectId).takeIf { it.isFile }?.let { decode(it.readText()) } ?: emptyList()

    /** The switch for all of the project's layouts. */
    fun isEnabled(projectId: String): Boolean =
        fileFor(projectId).takeIf { it.isFile }?.let { decodeEnabled(it.readText()) } ?: true

    /** The layouts that may read a message: none while they are all switched off. */
    fun active(projectId: String): List<MessageLayout> =
        if (isEnabled(projectId)) load(projectId) else emptyList()

    fun decodeEnabled(text: String): Boolean = text.lineSequence().none { it.trim() == ALL_OFF }

    /** Replaces the project's layouts with [layouts]; unusable ones are left out, and the list is capped. */
    fun save(projectId: String, layouts: List<MessageLayout>, enabled: Boolean = isEnabled(projectId)) {
        val clean = decode(encode(layouts))
        val file = fileFor(projectId)
        // A switch left off is kept, so it is still off after a restart.
        if (clean.isEmpty() && enabled) {
            file.delete()
            return
        }
        workspace.messageLayoutsDir.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        Durable.writeText(tmp, encode(clean, enabled))
        check(tmp.renameTo(file)) { "could not save the message layouts of $projectId" }
        Durable.syncDirectory(workspace.messageLayoutsDir)
    }

    fun encode(layouts: List<MessageLayout>, enabled: Boolean = true): String =
        (if (enabled) "" else "$ALL_OFF\n") + layouts.joinToString("") {
        listOf(
            if (it.enabled) "on" else "off", it.name, it.direction.name, it.currency, it.numbers.name, it.dates.name,
            it.bankAccount, it.template,
        ).joinToString("\t") { field -> field.replace('\t', ' ').replace('\n', ' ') } + "\n"
    }

    fun decode(text: String): List<MessageLayout> {
        val out = mutableListOf<MessageLayout>()
        for (line in text.lines()) {
            if (out.size >= MessageLayouts.MAX_LAYOUTS) break
            val p = line.split('\t')
            if (p.size != 8 || (p[0] != "on" && p[0] != "off")) continue
            val name = MessageLayouts.cleanName(p[1])
            val currency = MessageLayouts.cleanCurrency(p[3])
            val template = MessageLayouts.cleanTemplate(p[7])
            val bank = if (p[6].isBlank()) "" else ShareRules.cleanAccount(p[6])
            val direction = Direction.entries.firstOrNull { it.name == p[2] }
            val numbers = NumberStyle.entries.firstOrNull { it.name == p[4] }
            val dates = DateStyle.entries.firstOrNull { it.name == p[5] }
            if (name == null || currency == null || template == null || bank == null) continue
            if (direction == null || numbers == null || dates == null) continue
            out += MessageLayout(name, template, direction, currency, numbers, dates, bank, p[0] == "on")
        }
        return out
    }

    private companion object {
        const val ALL_OFF = "all-off"
    }
}
