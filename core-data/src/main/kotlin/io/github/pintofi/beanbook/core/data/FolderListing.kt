package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** One row of a folder listing: a file or a folder, by its path from the ledger's folder. */
data class FolderEntry(
    val name: String,
    val relativePath: String,
    val isFolder: Boolean,
    val sizeBytes: Long,
    val modifiedEpochMs: Long,
)

/**
 * What is in one folder of a ledger, as a file explorer shows it: folders first, then files, by name.
 *
 * Only that folder is listed, so a ledger with thousands of files is read one folder at a time, and a link that
 * loops back cannot trap the walk. Every path stays inside the ledger's folder; anything that would leave it, by
 * `..` or by a link, is left out.
 */
object FolderListing {

    /**
     * The entries of [folder] (a path from [projectDir], empty for the top), or null when that folder is not there,
     * is not a folder, or is not inside the ledger. The app's own working folders are not shown.
     */
    fun list(projectDir: File, folder: String): List<FolderEntry>? {
        if (!isPlainRelative(folder)) return null
        val directory = if (folder.isEmpty()) projectDir else File(projectDir, folder)
        if (!directory.isDirectory || !isInsideOrSame(projectDir, directory)) return null
        return directory.listFiles().orEmpty()
            .filter { it.name !in HIDDEN_NAMES && it.name !in BackupArchive.EXCLUDED_DIRECTORIES }
            .filter { it.isFile || it.isDirectory }
            .filter { isInside(projectDir, it) }
            .map {
                FolderEntry(
                    name = it.name,
                    relativePath = it.relativeTo(projectDir).path.replace(File.separatorChar, '/'),
                    isFolder = it.isDirectory,
                    sizeBytes = if (it.isFile) it.length() else 0L,
                    modifiedEpochMs = it.lastModified(),
                )
            }
            .sortedWith(compareBy<FolderEntry>({ !it.isFolder }, { it.name.lowercase() }, { it.name }))
    }

    /** Every folder as a path from the top, the top itself ("") first: the places a file can be put. */
    fun folders(projectDir: File, limit: Int = 1_000): List<String> {
        val found = mutableListOf("")
        val queue = ArrayDeque(listOf(""))
        while (queue.isNotEmpty() && found.size < limit) {
            val here = queue.removeFirst()
            list(projectDir, here).orEmpty().filter { it.isFolder }.forEach {
                found += it.relativePath
                queue += it.relativePath
            }
        }
        return found.sorted()
    }

    /** Whether [file] is inside [projectDir] once links are followed; the trailing separator keeps "p-other" out. */
    fun isInside(projectDir: File, file: File): Boolean =
        runCatching { file.canonicalPath.startsWith(projectDir.canonicalPath + File.separator) }.getOrDefault(false)

    private fun isInsideOrSame(projectDir: File, file: File): Boolean =
        runCatching { file.canonicalPath == projectDir.canonicalPath }.getOrDefault(false) ||
            isInside(projectDir, file)

    /** A path from the ledger's folder: not absolute, and no `..` or empty step that could leave it. */
    private fun isPlainRelative(path: String): Boolean =
        path.isEmpty() || (
            !path.startsWith("/") && !path.startsWith("\\") &&
                path.split('/').none { it == ".." || it == "." || it.isEmpty() } && !path.contains('\\')
            )

    /**
     * Whether [file] is text that can be edited without damaging it: not above [maxBytes], no NUL byte, and valid
     * UTF-8 all the way through. Reading it as anything else and saving would change the bytes.
     */
    fun isText(file: File, maxBytes: Long): Boolean {
        if (!file.isFile || file.length() > maxBytes) return false
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return false
        if (bytes.any { it == 0.toByte() }) return false
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
            true
        } catch (_: CharacterCodingException) {
            false
        }
    }

    /** Names the app keeps for itself, whatever folder they are in. */
    private val HIDDEN_NAMES = BackupArchive.EXCLUDED_NAMES
}
