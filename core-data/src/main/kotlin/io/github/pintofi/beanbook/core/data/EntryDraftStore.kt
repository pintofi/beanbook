package io.github.pintofi.beanbook.core.data

import java.io.File

/**
 * What the entry form holds, as the person typed it: the text of each box, not a parsed entry.
 *
 * Kept as text so that half-typed input (an amount of `12.`, an account that is not finished) comes back as it
 * was. Comments and notes of an entry being edited are not here: only a new entry is kept.
 */
data class EntryDraft(
    val date: String,
    val flag: String,
    val payee: String,
    val narration: String,
    val commodity: String,
    val tags: List<String>,
    val links: List<String>,
    val metadata: List<Pair<String, String>>,
    val postings: List<Posting>,
) {
    data class Posting(val account: String, val amount: String, val commodity: String, val details: String)

    /** Whether anything was typed beyond what the form fills in itself (the date, the flag, the commodity). */
    val hasContent: Boolean
        get() = payee.isNotBlank() || narration.isNotBlank() || tags.any { it.isNotBlank() } ||
            links.any { it.isNotBlank() } || metadata.any { it.first.isNotBlank() || it.second.isNotBlank() } ||
            postings.any { it.account.isNotBlank() || it.amount.isNotBlank() || it.details.isNotBlank() }
}

/**
 * The entry being typed, one small file per project, so that the app being killed in the background does not
 * lose it. It holds amounts, so it lives in the app's private storage, outside the project folder (an export and
 * the mirror carry nothing of it), is not part of a backup (app data is chosen item by item and this is not one
 * of them), and is deleted with the project and when the entry is saved or discarded.
 *
 * A file this version cannot read is treated as no draft.
 */
class EntryDraftStore(private val workspace: ProjectWorkspace) {

    private fun fileFor(projectId: String) = workspace.entryDraftsDir.resolve(workspace.projectDir(projectId).name)

    fun load(projectId: String): EntryDraft? =
        fileFor(projectId).takeIf { it.isFile }?.let { runCatching { decode(it.readText()) }.getOrNull() }

    /** Writes [draft], or with one that has no content removes the file. Written whole and renamed into place. */
    @Synchronized
    fun save(projectId: String, draft: EntryDraft) {
        if (!draft.hasContent) return clear(projectId)
        val file = fileFor(projectId)
        workspace.entryDraftsDir.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        Durable.writeText(tmp, encode(draft))
        check(tmp.renameTo(file)) { "could not keep the entry being typed" }
    }

    @Synchronized
    fun clear(projectId: String) {
        fileFor(projectId).delete()
    }

    fun encode(draft: EntryDraft): String = buildString {
        fun line(vararg fields: String) = append(fields.joinToString("\t") { escape(it) }).append('\n')
        line("v1")
        line("date", draft.date)
        line("flag", draft.flag)
        line("payee", draft.payee)
        line("narration", draft.narration)
        line("commodity", draft.commodity)
        draft.tags.forEach { line("tag", it) }
        draft.links.forEach { line("link", it) }
        draft.metadata.forEach { line("meta", it.first, it.second) }
        draft.postings.forEach { line("posting", it.account, it.amount, it.commodity, it.details) }
    }

    fun decode(text: String): EntryDraft? {
        val lines = text.lines().filter { it.isNotEmpty() }.map { l -> l.split('\t').map { unescape(it) } }
        if (lines.firstOrNull() != listOf("v1")) return null
        fun first(key: String) = lines.firstOrNull { it[0] == key }?.getOrNull(1).orEmpty()
        return EntryDraft(
            date = first("date"),
            flag = first("flag").ifEmpty { "*" },
            payee = first("payee"),
            narration = first("narration"),
            commodity = first("commodity"),
            tags = lines.filter { it[0] == "tag" }.map { it.getOrElse(1) { "" } },
            links = lines.filter { it[0] == "link" }.map { it.getOrElse(1) { "" } },
            metadata = lines.filter { it[0] == "meta" }.map { it.getOrElse(1) { "" } to it.getOrElse(2) { "" } },
            postings = lines.filter { it[0] == "posting" }.map {
                EntryDraft.Posting(
                    it.getOrElse(1) { "" }, it.getOrElse(2) { "" }, it.getOrElse(3) { "" }, it.getOrElse(4) { "" },
                )
            },
        )
    }

    private fun escape(text: String) =
        text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

    private fun unescape(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                out.append(
                    when (val next = text[i + 1]) {
                        't' -> '\t'
                        'n' -> '\n'
                        'r' -> '\r'
                        else -> next
                    },
                )
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }
}
