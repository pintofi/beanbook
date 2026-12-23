package io.github.pintofi.beanbook.core.data

import java.io.File

/**
 * Files deleted in Files, kept for [TRASH_DAYS] days so a delete can be taken back after the Undo history
 * has moved on. Outside the ledger's folder, like the document trash, so a backup, a mirror or an export
 * never carries it.
 */
class FileTrash(private val workspace: ProjectWorkspace) {
    data class Item(
        val projectId: String,
        val relativePath: String,
        val stamp: String,
        val trashedAt: Long,
        val bytes: Long,
    )

    /** Keeps [bytes] as they were at [relativePath]. */
    fun keep(projectId: String, relativePath: String, bytes: ByteArray): Item {
        val stamp = "${System.currentTimeMillis()}-${System.nanoTime() % 100_000}"
        val held = held(projectId, stamp, relativePath)
        held.parentFile?.mkdirs()
        held.writeBytes(bytes)
        purgeOld()
        return Item(projectId, relativePath, stamp, stamp.substringBefore('-').toLong(), bytes.size.toLong())
    }

    /** What is in the trash for [projectId], newest first, after anything past [TRASH_DAYS] days is dropped. */
    fun items(projectId: String): List<Item> {
        purgeOld()
        val stamps = File(workspace.fileTrashDir, projectId).listFiles().orEmpty().filter { it.isDirectory }
        return stamps.mapNotNull { stamp ->
            val file = stamp.walkTopDown().firstOrNull { it.isFile } ?: return@mapNotNull null
            val at = stamp.name.substringBefore('-').toLongOrNull() ?: return@mapNotNull null
            Item(projectId, file.relativeTo(stamp).path.replace(File.separatorChar, '/'), stamp.name, at, file.length())
        }.sortedByDescending { it.trashedAt }
    }

    fun read(item: Item): ByteArray? =
        held(item.projectId, item.stamp, item.relativePath).takeIf { it.isFile }?.readBytes()

    fun forget(item: Item) {
        File(workspace.fileTrashDir, "${item.projectId}/${item.stamp}").deleteRecursively()
    }

    fun empty(projectId: String) {
        File(workspace.fileTrashDir, projectId).deleteRecursively()
    }

    private fun held(projectId: String, stamp: String, relative: String) =
        File(workspace.fileTrashDir, "$projectId/$stamp/$relative")

    private fun purgeOld() {
        val cutoff = System.currentTimeMillis() - TRASH_DAYS * 24L * 60 * 60 * 1000
        workspace.fileTrashDir.listFiles().orEmpty().filter { it.isDirectory }.forEach { project ->
            project.listFiles().orEmpty().forEach { stamp ->
                val made = stamp.name.substringBefore('-').toLongOrNull()
                if (made != null && made < cutoff) stamp.deleteRecursively()
            }
            if (project.list().isNullOrEmpty()) project.delete()
        }
    }

    companion object {
        const val TRASH_DAYS = 30
    }
}
