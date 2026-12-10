package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.NewLedgerFile
import java.io.File

/**
 * Which file each kind of entry is saved to by default, per project.
 *
 * Kept outside the project, like the main file's record and the entry templates, because the project folder
 * holds the person's files and nothing of the app's: an export and the mirror carry no record. A backup
 * carries it as app data. A path is relative to the main file's folder, the way an `include` names a file, and
 * nothing is assumed about what it is called. A kind with no line has no default and the app's own choice
 * applies.
 *
 * The file is one `KIND<TAB>path` line per kind. A line that is not a known kind or not a usable path is
 * skipped on reading, so a damaged file never stops the entry form.
 */
class EntryFileDefaults(private val workspace: ProjectWorkspace) {

    private fun fileFor(projectId: String): File =
        workspace.entryFilesDir.resolve(workspace.projectDir(projectId).name)

    fun load(projectId: String): Map<String, String> =
        fileFor(projectId).takeIf { it.isFile }?.let { decode(it.readText()) }.orEmpty()

    /** Sets or, with a null [path], clears the default of [kind]. */
    fun set(projectId: String, kind: String, path: String?) {
        require(kind in KINDS) { "not a kind of entry: $kind" }
        val map = load(projectId).toMutableMap()
        if (path == null) map.remove(kind) else map[kind] = requireNotNull(valid(path)) { "not a usable path: $path" }
        write(projectId, map)
    }

    /** Replaces every default of the project with [map]; entries that are not usable are left out. */
    fun replace(projectId: String, map: Map<String, String>) = write(projectId, decode(encode(map)))

    private fun write(projectId: String, map: Map<String, String>) {
        val file = fileFor(projectId)
        if (map.isEmpty()) {
            file.delete()
            return
        }
        workspace.entryFilesDir.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        Durable.writeText(tmp, encode(map))
        check(tmp.renameTo(file)) { "could not save where entries go for $projectId" }
        Durable.syncDirectory(workspace.entryFilesDir)
    }

    fun encode(map: Map<String, String>): String =
        KINDS.filter { it in map }.joinToString("") { "$it\t${map.getValue(it)}\n" }

    fun decode(text: String): Map<String, String> = buildMap {
        text.lines().forEach { line ->
            val kind = line.substringBefore('\t')
            val path = valid(line.substringAfter('\t', ""))
            if (kind in KINDS && path != null) put(kind, path)
        }
    }

    private fun valid(path: String): String? =
        (NewLedgerFile.check(path, emptyList()) as? NewLedgerFile.Result.Ok)?.path

    companion object {
        /** The kinds of entry, in the order the settings list them: a transaction, the nine other directives, and
         * ACCOUNT for `open` and `close`. */
        val KINDS = listOf(
            "TRANSACTION", "BALANCE", "PAD", "NOTE", "PRICE", "DOCUMENT", "EVENT", "COMMODITY", "QUERY", "CUSTOM",
            "ACCOUNT",
        )
    }
}
