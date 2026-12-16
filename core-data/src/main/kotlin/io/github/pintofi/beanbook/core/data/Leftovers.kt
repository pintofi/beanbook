package io.github.pintofi.beanbook.core.data

import java.io.File

/**
 * Files in a ledger's folder that the app or the engine left behind and that carry nothing the person wrote:
 * halves of interrupted writes, Beancount's load cache, Python's bytecode, and conflict copies that are the same
 * as the file they were kept beside. [find] only reports; the person decides what [remove] takes away.
 * Nothing else is ever listed, so no other file can be removed through here.
 */
object Leftovers {
    enum class Kind { INTERRUPTED_WRITE, LOAD_CACHE, BYTECODE, SAME_CONFLICT_COPY }

    data class Item(val relativePath: String, val kind: Kind, val bytes: Long)

    /** A write that began this long ago and is still a `.tmp` is not in progress. */
    private const val STALE_MS = 60 * 60 * 1000L
    private const val SCAN_LIMIT = 50_000
    private val temporary = listOf(".tmp", ".part", ".restore")

    fun find(projectDir: File, now: Long = System.currentTimeMillis()): List<Item> {
        val root = projectDir.canonicalFile
        val found = mutableListOf<Item>()
        var seen = 0
        root.walkTopDown()
            .onEnter { it == root || (it.name !in BackupArchive.EXCLUDED_DIRECTORIES && !isLink(it)) }
            .forEach { file ->
                if (++seen > SCAN_LIMIT) return@forEach
                val path = file.relativeTo(root).path.replace(File.separatorChar, '/')
                when {
                    file.isDirectory && file.name == "__pycache__" ->
                        found += Item(path, Kind.BYTECODE, sizeOf(file))
                    file.isFile && !isLink(file) && inside(path) -> kindOf(file, now)?.let {
                        found += Item(path, it, file.length())
                    }
                }
            }
        val caches = found.filter { it.kind == Kind.BYTECODE }.map { it.relativePath + "/" }
        return found.filterNot { item -> caches.any { item.relativePath.startsWith(it) } }
            .sortedBy { it.relativePath }
    }

    /** Removes the listed items that are still what [find] said they were. Returns how many were removed. */
    fun remove(projectDir: File, items: List<Item>, now: Long = System.currentTimeMillis()): Int {
        val still = find(projectDir, now).associateBy { it.relativePath }
        var removed = 0
        for (item in items) {
            if (still[item.relativePath]?.kind != item.kind) continue
            val file = File(projectDir, item.relativePath)
            val gone = if (item.kind == Kind.BYTECODE) file.deleteRecursively() else file.delete()
            if (gone) removed++
        }
        return removed
    }

    private fun sizeOf(folder: File) = folder.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun inside(path: String) = path.split('/').none { it == "__pycache__" }

    private fun isLink(file: File) = java.nio.file.Files.isSymbolicLink(file.toPath())

    private fun kindOf(file: File, now: Long): Kind? = when {
        file.name.endsWith(".picklecache") -> Kind.LOAD_CACHE
        temporary.any { file.name.endsWith(it) } && now - file.lastModified() > STALE_MS -> Kind.INTERRUPTED_WRITE
        sameConflictCopy(file) -> Kind.SAME_CONFLICT_COPY
        else -> null
    }

    /** `name.conflict-<digits>` beside a `name` with exactly the same bytes: it says nothing the file does not. */
    private fun sameConflictCopy(file: File): Boolean {
        val at = file.name.lastIndexOf(ConflictCopies.MARK)
        if (at <= 0 || !file.name.substring(at + ConflictCopies.MARK.length).all { it.isDigit() }) return false
        val original = File(file.parentFile, file.name.substring(0, at))
        return original.isFile && original.length() == file.length() &&
            original.readBytes().contentEquals(file.readBytes())
    }
}
