package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.file.Files

/** One line that holds the search text, by file and 1-based line number, with the line trimmed for a list. */
data class SearchHit(val relativePath: String, val line: Int, val snippet: String)

/** What a search found, and whether it stopped early at a limit. */
data class SearchResult(val hits: List<SearchHit>, val truncated: Boolean)

/**
 * Finds text in the ledger's folder, as a person looks through a project: every text file, one read each, with
 * limits so a huge folder cannot hold the phone up.
 *
 * Files that are not UTF-8 text (a PDF, a picture) are skipped, as are links, the app's own state folders and
 * conflict copies. A file the ledger reads has no size limit, because the main file is the one most likely to be
 * large; any other file over [MAX_OTHER_BYTES] is skipped, as the editor would not open it.
 */
object FolderSearch {
    const val MAX_FILES = 2_000
    const val MAX_HITS = 500
    const val MAX_OTHER_BYTES = 1_000_000L
    private const val SNIPPET = 120

    /** [ledgerFiles] are canonical paths of the files Beancount read. The match ignores case. */
    fun search(projectDir: File, query: String, ledgerFiles: Set<String>): SearchResult {
        val needle = query.trim()
        if (needle.isEmpty() || !projectDir.isDirectory) return SearchResult(emptyList(), false)
        val hits = mutableListOf<SearchHit>()
        var seen = 0
        val walk = projectDir.walkTopDown().onEnter { dir ->
            dir == projectDir ||
                (!Files.isSymbolicLink(dir.toPath()) && !BackupArchive.isExcluded(relative(projectDir, dir)))
        }
        for (file in walk) {
            if (!file.isFile || Files.isSymbolicLink(file.toPath())) continue
            val path = relative(projectDir, file)
            if (BackupArchive.isExcluded(path) || path.contains(".conflict-")) continue
            if (++seen > MAX_FILES) return SearchResult(hits, true)
            val ledger = runCatching { file.canonicalPath }.getOrDefault(file.path) in ledgerFiles
            if (!ledger && file.length() > MAX_OTHER_BYTES) continue
            val text = textOf(file) ?: continue
            var number = 0
            for (line in text.lineSequence()) {
                number += 1
                if (!line.contains(needle, ignoreCase = true)) continue
                if (hits.size == MAX_HITS) return SearchResult(hits, true)
                hits += SearchHit(path, number, snippet(line, needle))
            }
        }
        return SearchResult(hits, false)
    }

    private fun relative(root: File, file: File) = file.relativeTo(root).path.replace(File.separatorChar, '/')

    private fun textOf(file: File): String? {
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (bytes.any { it == 0.toByte() }) return null
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }

    /** The line without its indent, cut to [SNIPPET] characters around the first match. */
    private fun snippet(line: String, needle: String): String {
        val trimmed = line.trim()
        if (trimmed.length <= SNIPPET) return trimmed
        val at = trimmed.indexOf(needle, ignoreCase = true).coerceAtLeast(0)
        val from = (at - SNIPPET / 4).coerceAtLeast(0)
        return trimmed.substring(from, minOf(trimmed.length, from + SNIPPET))
    }
}
