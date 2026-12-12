package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.Cost
import io.github.pintofi.beanbook.core.domain.EntryTemplate
import io.github.pintofi.beanbook.core.domain.Reminders
import io.github.pintofi.beanbook.core.domain.Repeat
import io.github.pintofi.beanbook.core.domain.TemplatePosting
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate

/** A template with occurrences of its reminder that are due and not yet handled, oldest first. */
data class DueReminder(val projectId: String, val template: EntryTemplate, val dates: List<LocalDate>)

/**
 * Named entry templates, per project, on disk.
 *
 * The format is a small versioned text file rather than a serialization library: it is
 * readable in the diagnostics bundle, it adds no dependency to a GPL-2.0-only app, and a
 * file that cannot be understood can be reported rather than guessed at.
 *
 * ```
 * v2
 * template<TAB>Rent
 * meta<TAB>EUR<TAB>*<TAB>Landlord<TAB>Monthly rent
 * tags<TAB>home
 * links<TAB>lease-2026
 * posting<TAB>Expenses:Rent<TAB>750.00<TAB><TAB><TAB><TAB><TAB><TAB><TAB><TAB>
 * posting<TAB>Assets:Bank:Giro<TAB><TAB><TAB><TAB><TAB><TAB><TAB><TAB><TAB>
 * ```
 *
 * A posting is: account, amount, currency (empty when it is the template's), cost amount, cost
 * currency, cost date, cost label, price, price currency, details, comment. A `pmeta<TAB>key<TAB>value`
 * line after it adds metadata to that posting. An optional `repeat<TAB>unit<TAB>number<TAB>first date<TAB>handled date`
 * line after `meta` is the template's reminder; an older version skips it as an unknown record, and a line
 * this version cannot use drops the reminder and keeps the template. Version 1, which had only account and
 * amount, is still read, and is written again as version 2 the next time a template is saved.
 *
 * Amounts are stored as the text the user typed and read back with [BigDecimal], so a
 * template never launders a number through a binary float.
 */
class TemplateStore(private val workspace: ProjectWorkspace) {

    /**
     * Every template for a project, in the order they were saved.
     *
     * A file this class cannot understand yields an empty list rather than an exception:
     * the entry screen must still open. [save] refuses to overwrite such a file, so an
     * unreadable one is never silently replaced.
     */
    fun load(projectId: String): List<EntryTemplate> {
        val file = fileFor(projectId)
        if (!file.isFile) return emptyList()
        return decode(file.readText()) ?: emptyList()
    }

    /**
     * The templates in [text], which is what [encode] writes, or null when the first line says a version this
     * app cannot read. Used by [load] and to read the templates inside a backup.
     */
    fun decode(text: String): List<EntryTemplate>? {
        val lines = text.lines()
        if (lines.firstOrNull() !in READABLE) return null

        val templates = mutableListOf<EntryTemplate>()
        var current: Builder? = null

        lines.drop(1).forEach { line ->
            if (line.isBlank()) return@forEach
            val fields = line.split(FIELD).map { unescape(it) }
            when (fields.first()) {
                "template" -> {
                    current?.let { templates += it.build() }
                    current = Builder(name = fields.getOrElse(1) { "" })
                }
                "meta" -> current?.apply {
                    currency = fields.getOrElse(1) { "" }
                    flag = fields.getOrElse(2) { "*" }
                    payee = fields.getOrNull(3)?.takeIf { it.isNotEmpty() }
                    narration = fields.getOrNull(4)?.takeIf { it.isNotEmpty() }
                }
                "repeat" -> current?.apply { repeat = Reminders.read(fields) }
                "tags" -> current?.apply { tags = fields.drop(1).filter { it.isNotEmpty() } }
                "links" -> current?.apply { links = fields.drop(1).filter { it.isNotEmpty() } }
                "posting" -> current?.apply { postings += readPosting(fields) }
                "pmeta" -> current?.apply {
                    val last = postings.lastOrNull() ?: return@apply
                    postings[postings.lastIndex] =
                        last.copy(metadata = last.metadata + (fields.getOrElse(1) { "" } to fields.getOrElse(2) { "" }))
                }
                // An unknown record from a future version: skipped, not fatal. The version
                // line above is what decides whether the file is ours to read at all.
                else -> Unit
            }
        }
        current?.let { templates += it.build() }
        return templates
    }

    /** Adds or replaces [template] by name. Names are the handle the user sees, so they are unique. */
    fun save(projectId: String, template: EntryTemplate) {
        val kept = load(projectId).filterNot { it.name.equals(template.name, ignoreCase = true) }
        write(projectId, kept + template)
    }

    /**
     * What is due in [projectId] on [today]: every template with a reminder and at least one occurrence not yet
     * handled. Only the first template of a name counts, so a damaged file with two of one name cannot remind twice.
     */
    fun due(projectId: String, today: LocalDate): List<DueReminder> =
        load(projectId).distinctBy { it.name.lowercase() }.mapNotNull { template ->
            val dates = template.repeat?.let { Reminders.pending(it, today) }.orEmpty()
            if (dates.isEmpty()) null else DueReminder(projectId, template, dates)
        }

    fun delete(projectId: String, name: String) {
        write(projectId, load(projectId).filterNot { it.name.equals(name, ignoreCase = true) })
    }

    /** The text a templates file holds for [templates]: a version line, then each template. */
    fun encode(templates: List<EntryTemplate>): String = buildString {
        append(VERSION).append('\n')
        templates.forEach { template ->
            record("template", template.name)
            record("meta", template.currency, template.flag, template.payee.orEmpty(), template.narration.orEmpty())
            template.repeat?.let {
                val handled = it.handledThrough?.toString().orEmpty()
                record("repeat", it.unit.wire, it.every.toString(), it.first.toString(), handled)
            }
            if (template.tags.isNotEmpty()) record("tags", *template.tags.toTypedArray())
            if (template.links.isNotEmpty()) record("links", *template.links.toTypedArray())
            template.postings.forEach { posting ->
                record(
                    "posting",
                    posting.account,
                    posting.amount?.toPlainString().orEmpty(),
                    posting.currency.orEmpty(),
                    posting.cost?.amount?.number?.toPlainString().orEmpty(),
                    posting.cost?.amount?.currency.orEmpty(),
                    posting.cost?.date.orEmpty(),
                    posting.cost?.label.orEmpty(),
                    posting.price?.number?.toPlainString().orEmpty(),
                    posting.price?.currency.orEmpty(),
                    posting.details.orEmpty(),
                    posting.comment.orEmpty(),
                )
                posting.metadata.forEach { (key, value) -> record("pmeta", key, value) }
            }
        }
    }

    private fun write(projectId: String, templates: List<EntryTemplate>) {
        val file = fileFor(projectId)
        check(file.isFile.not() || file.readLines().firstOrNull() in READABLE) {
            "refusing to overwrite a templates file this version cannot read: $file"
        }
        file.parentFile?.mkdirs()

        val text = encode(templates)

        // Written whole and renamed into place: a process death mid-save leaves the previous
        // set intact rather than half a file.
        val tmp = File(file.parentFile, "${file.name}.tmp")
        Durable.writeText(tmp, text)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        Durable.syncDirectory(file.parentFile)
    }

    /** A posting record of version 1 (account, amount) or 2 (see the class comment). */
    private fun readPosting(fields: List<String>): TemplatePosting {
        fun field(index: Int) = fields.getOrNull(index)?.takeIf { it.isNotEmpty() }
        fun number(index: Int) = field(index)?.let { runCatching { BigDecimal(it) }.getOrNull() }
        fun amount(number: Int, currency: Int): Amount? {
            val value = number(number) ?: return null
            return runCatching { Amount(value, field(currency) ?: return null) }.getOrNull()
        }
        return TemplatePosting(
            account = fields.getOrElse(1) { "" },
            amount = number(2),
            currency = field(3),
            cost = amount(4, 5)?.let { Cost(it, field(6), field(7)) },
            price = amount(8, 9),
            details = field(10),
            comment = field(11),
        )
    }

    private fun StringBuilder.record(kind: String, vararg fields: String) {
        append(kind)
        fields.forEach { append(FIELD).append(escape(it)) }
        append('\n')
    }

    private fun fileFor(projectId: String): File =
        workspace.templatesDir.resolve("${workspace.projectDir(projectId).name}.templates")

    private class Builder(val name: String) {
        var currency: String = ""
        var flag: String = "*"
        var payee: String? = null
        var narration: String? = null
        var repeat: Repeat? = null
        var tags: List<String> = emptyList()
        var links: List<String> = emptyList()
        val postings = mutableListOf<TemplatePosting>()

        fun build() = EntryTemplate(
            name = name,
            currency = currency,
            postings = postings.toList(),
            payee = payee,
            narration = narration,
            flag = flag,
            tags = tags,
            links = links,
            repeat = repeat,
        )
    }

    private companion object {
        const val VERSION = "v2"
        val READABLE = setOf("v1", VERSION)
        const val FIELD = "\t"

        // A payee may legitimately contain a tab, a newline or a backslash; the record
        // separator must survive all three, or one odd payee would corrupt the file.
        fun escape(value: String): String = value
            .replace("\\", "\\\\")
            .replace("\t", "\\t")
            .replace("\n", "\\n")
            .replace("\r", "\\r")

        fun unescape(value: String): String {
            val out = StringBuilder(value.length)
            var index = 0
            while (index < value.length) {
                val char = value[index]
                if (char == '\\' && index + 1 < value.length) {
                    when (val next = value[index + 1]) {
                        't' -> out.append('\t')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        '\\' -> out.append('\\')
                        else -> out.append(char).append(next)
                    }
                    index += 2
                } else {
                    out.append(char)
                    index++
                }
            }
            return out.toString()
        }
    }
}
