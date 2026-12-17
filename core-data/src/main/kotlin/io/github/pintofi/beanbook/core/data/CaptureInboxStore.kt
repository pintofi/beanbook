package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.CaptureInbox
import io.github.pintofi.beanbook.core.domain.CapturedEntry
import io.github.pintofi.beanbook.core.domain.Direction
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import io.github.pintofi.beanbook.core.domain.ShareRules
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate

/**
 * The bank messages that a layout read and that wait for the person, kept in the app's files, outside every project
 * and out of backups. Only parsed fields are written: the amount, payee, date and the layout's settings. The
 * message itself, the sender and any other words from it are never stored. One tab-separated line per entry.
 * A line that is not a usable entry is skipped on reading, so a damaged file never stops the app.
 */
class CaptureInboxStore(private val workspace: ProjectWorkspace) {

    private val file: File get() = workspace.captureInboxFile

    fun load(): List<CapturedEntry> = file.takeIf { it.isFile }?.let { decode(it.readText()) } ?: emptyList()

    /** Replaces the waiting entries with [items]; an empty list removes the file. */
    fun save(items: List<CapturedEntry>) {
        val clean = decode(encode(items))
        if (clean.isEmpty()) {
            file.delete()
            return
        }
        val tmp = File(file.parentFile, "${file.name}.tmp")
        file.parentFile?.mkdirs()
        Durable.writeText(tmp, encode(clean))
        check(tmp.renameTo(file)) { "could not save the waiting bank messages" }
        file.parentFile?.let(Durable::syncDirectory)
    }

    fun encode(items: List<CapturedEntry>): String = items.joinToString("") {
        listOf(
            it.id, it.projectId, it.receivedAt.toString(), it.layoutName, it.direction.name, it.currency,
            it.bankAccount, it.amount.toPlainString(), it.payee.orEmpty(), it.date?.toString().orEmpty(),
        ).joinToString("\t") { field -> field.replace('\t', ' ').replace('\n', ' ') } + "\n"
    }

    fun decode(text: String): List<CapturedEntry> =
        text.lines().mapNotNull(::parse).take(CaptureInbox.MAX_ITEMS)

    private fun parse(line: String): CapturedEntry? {
        val p = line.split('\t')
        if (p.size != FIELDS || p[0].isBlank() || p[1].isBlank()) return null
        val name = MessageLayouts.cleanName(p[3]) ?: return null
        val currency = MessageLayouts.cleanCurrency(p[5]) ?: return null
        val bank = (if (p[6].isBlank()) "" else ShareRules.cleanAccount(p[6])) ?: return null
        val direction = Direction.entries.firstOrNull { it.name == p[4] } ?: return null
        val amount = runCatching { BigDecimal(p[7]) }.getOrNull()?.takeIf { it.signum() > 0 } ?: return null
        val date = if (p[9].isBlank()) null else runCatching { LocalDate.parse(p[9]) }.getOrNull() ?: return null
        val received = p[2].toLongOrNull() ?: return null
        return CapturedEntry(p[0], p[1], received, name, direction, currency, bank, amount, p[8].ifBlank { null }, date)
    }

    private companion object {
        const val FIELDS = 10
    }
}
