package io.github.pintofi.beanbook.core.data

import java.io.File
import java.time.Instant

/**
 * The scheduled backups this install wrote, per ledger, in the order written (docs/dev/storage-and-backup.md §7).
 *
 * Only a file listed here may be removed to keep a ledger within its limit. So another phone's backups,
 * backups made by hand and anything else in the folder are never candidates, and a lost record means that
 * nothing old is deleted.
 */
class BackupRecord(stateDir: File) {
    data class Entry(
        /** False from the moment the document exists until it has been read back and verified. */
        val done: Boolean,
        val createdAt: Instant,
        val name: String,
        val folder: String,
        val document: String,
        /** What went in, so an unchanged ledger is not written again. */
        val content: String = "",
    )

    private val dir = File(stateDir, "scheduled-backups")

    fun load(projectId: String): List<Entry> {
        val file = File(dir, projectId).takeIf { it.isFile } ?: return emptyList()
        return file.readLines().mapNotNull { line ->
            val parts = line.split('\t')
            // Five fields is a line from before the content mark.
            if (parts.size !in 5..6) return@mapNotNull null
            val at = runCatching { Instant.parse(parts[1]) }.getOrNull() ?: return@mapNotNull null
            Entry(parts[0] == "done", at, parts[2], parts[3], parts[4], parts.getOrElse(5) { "" })
        }
    }

    fun save(projectId: String, entries: List<Entry>) {
        dir.mkdirs()
        val tmp = File(dir, "$projectId.tmp")
        Durable.writeText(
            tmp,
            entries.joinToString("") {
                val state = if (it.done) "done" else "writing"
                listOf(state, it.createdAt, it.name, it.folder, it.document, it.content).joinToString("\t") + "\n"
            },
        )
        check(tmp.renameTo(File(dir, projectId))) { "could not save the list of backups of $projectId" }
    }

    /** For a ledger that is deleted: a later ledger may take its id, and must not inherit its backups. */
    fun forget(projectId: String) {
        File(dir, projectId).delete()
    }

    /** The finished backups in [folder] older than the newest [keep], by the order written and not by the clock. */
    fun beyond(projectId: String, folder: String, keep: Int): List<Entry> =
        load(projectId).filter { it.done && it.folder == folder }.dropLast(maxOf(keep, 1))

    /** What the backup folder can be asked to do with one recorded document. */
    interface Files {
        /** Its manifest, or null when it is gone or cannot be read. */
        fun manifest(document: String): BackupManifest?

        fun delete(document: String): Boolean
    }

    data class Pruned(val deleted: Int = 0, val refused: Int = 0)

    /**
     * Removes this ledger's recorded backups beyond the newest [keep]. A file goes only if its manifest still
     * names this ledger and the moment recorded; otherwise it is left alone and dropped from the record. One
     * that cannot be deleted stays recorded, to be tried again.
     */
    fun prune(projectId: String, folder: String, keep: Int, files: Files): Pruned {
        val dropped = mutableListOf<Entry>()
        var deleted = 0
        var refused = 0
        beyond(projectId, folder, keep).forEach { entry ->
            val manifest = files.manifest(entry.document)
            when {
                manifest?.projectId != projectId || manifest.createdAt != entry.createdAt -> dropped += entry
                files.delete(entry.document) -> {
                    dropped += entry
                    deleted++
                }
                else -> refused++
            }
        }
        if (dropped.isNotEmpty()) save(projectId, load(projectId) - dropped.toSet())
        return Pruned(deleted, refused)
    }
}
