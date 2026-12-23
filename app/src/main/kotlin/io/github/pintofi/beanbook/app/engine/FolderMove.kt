package io.github.pintofi.beanbook.app.engine

import io.github.pintofi.beanbook.core.data.ProjectWriter
import io.github.pintofi.beanbook.core.data.WriteJournal
import io.github.pintofi.beanbook.core.data.WriteResult
import java.io.File
import java.nio.file.Files

/**
 * Moves a folder as one action made of journalled writes: every file is written at its new place, then removed from
 * the old one. If any step is refused, what was done is taken back, so a failed move leaves the folder as it was.
 */
internal class FolderMove(private val writer: ProjectWriter) {
    /** One file of the folder, with what it held. */
    class Item(val relative: String, val bytes: ByteArray) {
        val sha: String = WriteJournal.sha256(bytes)
    }

    /** What is in [source]: its files and its folders, or null when there are too many or a link is in the way. */
    fun read(source: File): Contents? {
        val files = mutableListOf<Item>()
        val folders = mutableListOf<String>()
        var total = 0L
        for (entry in source.walkTopDown()) {
            if (Files.isSymbolicLink(entry.toPath())) return null
            val relative = entry.relativeTo(source).invariantSeparatorsPath
            if (entry.isDirectory) {
                if (relative.isNotEmpty()) folders += relative
            } else {
                total += entry.length()
                if (files.size >= MAX_FILES || total > MAX_BYTES) return null
                files += Item(relative, entry.readBytes())
            }
        }
        return Contents(files, folders)
    }

    class Contents(val files: List<Item>, val folders: List<String>)

    /** Moves [contents] from [source] to [target]. Returns the way back, or the refusal that stopped it. */
    suspend fun move(
        projectId: String,
        source: File,
        target: File,
        contents: Contents,
    ): Result {
        target.mkdirs()
        contents.folders.forEach { File(target, it).mkdirs() }
        val copied = mutableListOf<Item>()
        for (item in contents.files) {
            val to = File(target, item.relative)
            to.parentFile?.mkdirs()
            val made = writer.replaceBytes(projectId, to, "", item.bytes, operation = OPERATION)
            if (made !is WriteResult.Committed) return abandon(projectId, source, target, copied, emptyList(), made)
            copied += item
        }
        val removed = mutableListOf<Item>()
        for (item in contents.files) {
            val gone = writer.delete(projectId, File(source, item.relative), item.sha, operation = OPERATION)
            if (gone !is WriteResult.Committed) return abandon(projectId, source, target, copied, removed, gone)
            removed += item
        }
        pruneEmpty(source, contents.folders)
        return Result.Moved { back(projectId, source, target, contents) }
    }

    private suspend fun abandon(
        projectId: String,
        source: File,
        target: File,
        copied: List<Item>,
        removed: List<Item>,
        why: WriteResult,
    ): Result {
        removed.forEach { writer.replaceBytes(projectId, File(source, it.relative), "", it.bytes, operation = UNDO) }
        copied.forEach { writer.delete(projectId, File(target, it.relative), it.sha, operation = UNDO) }
        pruneEmpty(target, copied.map { it.relative.substringBeforeLast('/', "") }.filter { it.isNotEmpty() })
        return Result.Refused(why)
    }

    /** Only while every file is where the move left it and nothing is at the old place. */
    private suspend fun back(projectId: String, source: File, target: File, contents: Contents): Boolean {
        source.mkdirs()
        contents.folders.forEach { File(source, it).mkdirs() }
        var ok = true
        for (item in contents.files) {
            val from = File(source, item.relative)
            from.parentFile?.mkdirs()
            val put = writer.replaceBytes(projectId, from, "", item.bytes, operation = UNDO)
            val gone = writer.delete(projectId, File(target, item.relative), item.sha, operation = UNDO)
            ok = ok && put is WriteResult.Committed && gone is WriteResult.Committed
        }
        pruneEmpty(target, contents.folders)
        return ok
    }

    /** Removes [root] and the folders under it that have nothing left in them, deepest first. */
    private fun pruneEmpty(root: File, folders: List<String>) {
        folders.sortedByDescending { it.length }.forEach { File(root, it).takeIf { d -> d.isDirectory }?.delete() }
        root.takeIf { it.isDirectory }?.delete()
    }

    sealed interface Result {
        class Moved(val undo: suspend () -> Boolean) : Result
        class Refused(val why: WriteResult) : Result
    }

    companion object {
        const val MAX_FILES = 50
        const val MAX_BYTES = 20L * 1024 * 1024
        private const val OPERATION = "files-move"
        private const val UNDO = "files-move-undo"
    }
}
