package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.bestEffort
import java.io.File

/** How the Files list is ordered: by what, which way, and whether folders stay above the files. */
data class FileSort(
    val key: Key = Key.NAME,
    val reverse: Boolean = false,
    val foldersFirst: Boolean = true,
) {
    enum class Key { NAME, DATE, SIZE }

    /** [entries] in this order. A tie falls back to the name, so the order never jumps about. */
    fun apply(entries: List<FolderEntry>): List<FolderEntry> {
        val byName = compareBy<FolderEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        val byKey: Comparator<FolderEntry> = when (key) {
            Key.NAME -> byName
            Key.DATE -> compareBy<FolderEntry> { it.modifiedEpochMs }.then(byName)
            Key.SIZE -> compareBy<FolderEntry> { it.sizeBytes }.then(byName)
        }
        val ordered = if (reverse) byKey.reversed() else byKey
        val full = if (foldersFirst) compareBy<FolderEntry> { !it.isFolder }.then(ordered) else ordered
        return entries.sortedWith(full)
    }

    /** Kept in a small text file on the device; a file that does not parse gives the default order. */
    class Store(private val file: File) {
        fun read(): FileSort = runCatching {
            val lines = file.readText().lines().associate { it.substringBefore('=') to it.substringAfter('=', "") }
            FileSort(
                key = Key.entries.firstOrNull { it.name == lines["key"] } ?: Key.NAME,
                reverse = lines["reverse"] == "true",
                foldersFirst = lines["foldersFirst"] != "false",
            )
        }.getOrDefault(FileSort())

        fun write(sort: FileSort) {
            bestEffort {
                file.parentFile?.mkdirs()
                file.writeText("key=${sort.key.name}\nreverse=${sort.reverse}\nfoldersFirst=${sort.foldersFirst}\n")
            }
        }
    }
}
