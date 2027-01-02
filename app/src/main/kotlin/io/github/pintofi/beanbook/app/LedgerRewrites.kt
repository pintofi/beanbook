package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.core.data.ProjectWriter
import io.github.pintofi.beanbook.core.data.SourceText
import io.github.pintofi.beanbook.core.data.WriteJournal
import io.github.pintofi.beanbook.core.data.WriteResult
import io.github.pintofi.beanbook.core.domain.EntrySlices
import java.io.File

/** [file] with its new [text], computed from [source]. */
internal class Rewrite(val file: File, val text: String, val source: SourceText)

/** Saves [rewrite] if the file still holds what its text was made from, and never re-encodes what was not UTF-8. */
internal suspend fun ProjectWriter.save(projectId: String, rewrite: Rewrite, operation: String): WriteResult =
    if (!rewrite.source.rewritable) {
        WriteResult.Refused(SourceText.NOT_UTF8)
    } else {
        replace(projectId, rewrite.file, rewrite.source.sha256, rewrite.text, operation)
    }

/** [file] without [entries], each found again in the very text being rewritten: a save since the search moves lines. */
internal fun withoutEntries(file: File, entries: List<EntrySlices.Slice>): Rewrite {
    val source = SourceText.of(file)
    val text = checkNotNull(EntrySlices.without(source.text, entries)) {
        "the file changed since those entries were found"
    }
    return Rewrite(file, text, source)
}

/** Hashes [file] before [read] reads it, so a change made after is refused rather than written over. */
internal suspend fun <T> hashedThenRead(file: File, read: suspend () -> T): Pair<String, T> =
    runCatching { WriteJournal.sha256(file) }.getOrDefault("") to read()
