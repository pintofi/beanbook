package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.bestEffort
import java.io.File
import java.util.Locale

/**
 * What the project picker shows. Deliberately cheap to produce: no engine, no parse.
 *
 * Opening the picker must never wait on Python — a cold engine start costs seconds
 *, and a list of projects is a filesystem question.
 */
data class ProjectSummary(
    val id: String,
    val title: String,
    val mainFile: File,
    val fileCount: Int,
    val totalBytes: Long,
    val lastModified: Long,
) {
    /** "3 files · 12 KB" — enough to recognise a project without opening it. */
    fun describe(): String {
        val size = when {
            totalBytes >= 1_000_000 -> "%.1f MB".format(totalBytes / 1e6)
            totalBytes >= 1_000 -> "${totalBytes / 1000} KB"
            else -> "$totalBytes B"
        }
        return "$fileCount file${if (fileCount == 1) "" else "s"} · $size"
    }
}

/**
 * A deleted project waiting in the trash. [folder] is its name there, which is all the
 * trash operations take: it is `<project id>-<time deleted>`.
 */
data class TrashedProject(
    val folder: String,
    val projectId: String,
    val title: String,
    val fileCount: Int,
    val totalBytes: Long,
    val trashedAt: Long,
) {
    fun describe(): String = ProjectSummary(
        id = projectId, title = title, mainFile = File(folder), fileCount = fileCount,
        totalBytes = totalBytes, lastModified = trashedAt,
    ).describe()
}

/**
 * Tracks which project is open and lists the others.
 *
 * The active project id is stored outside the project tree, like every other piece of
 * runtime state, so it is never exported or backed up with a ledger.
 */
class ProjectRegistry(
    private val workspace: ProjectWorkspace,
    private val stateDir: File,
) {

    private val activeFile: File get() = File(stateDir, "active-project")

    // Once per process, before anything can create a ledger: see forgetOrphanedMirrors.
    init {
        forgetOrphanedMirrors()
    }

    /**
     * Takes the mirror state away from ids that have no project folder, which the trash used to leave behind, so
     * that a ledger created or imported under such an id does not send its files to the old one's folder. The
     * settings go to the newest trashed ledger of that id, or are deleted when there is none or they cannot be
     * moved. Only the app's own records are touched, nothing in any folder.
     */
    private fun forgetOrphanedMirrors() {
        // Unreadable is not empty: with no listing, nothing is known to be an orphan. A restore cut off half way
        // leaves only the set-aside copy, which still owns its mirror.
        val owners = workspace.projectsDir.list()?.map { it.substringBefore(RestorePlan.PREVIOUS_SUFFIX) }
            ?: return
        stateDir.list().orEmpty().forEach { name ->
            val kind = MIRROR_FILES.firstOrNull { name.startsWith("$it-") } ?: return@forEach
            val id = name.removePrefix("$kind-")
            if (id in owners) return@forEach
            // One file that cannot be moved must not stop the app starting.
            bestEffort {
                val live = File(stateDir, name)
                val kept = trashed().firstOrNull { it.name.substringBeforeLast('-') == id }
                    ?.let { File(it.parentFile, "${it.name}.$kind") }
                // Both go even when the move fails: left live, the next ledger with this id would overwrite and
                // delete files in the old one's folder. The trashed ledger then has to choose its folder again.
                MirrorState(workspace).clear(id)
                try {
                    if (kept != null && !kept.exists()) moveFile(live, kept)
                } finally {
                    live.delete()
                }
            }
        }
    }

    /**
     * The open project, or null. A file that is empty (a write the device lost power in the middle of)
     * or names a project that is gone means no project is open; it never stops the app starting.
     */
    fun activeProjectId(): String? =
        activeFile.takeIf { it.isFile }?.readText()?.trim()
            ?.takeIf { it.isNotEmpty() && runCatching { workspace.exists(it) }.getOrDefault(false) }

    /**
     * Opens the most recently changed ledger when there are ledgers but none is recorded as open, which is
     * what closing the app on setup's last page leaves. Without it the welcome shows and lists none of them.
     */
    fun openNewestIfNoneOpen() {
        if (activeProjectId() == null) summaries().firstOrNull()?.let { setActive(it.id) }
    }

    fun setActive(projectId: String) {
        require(workspace.exists(projectId)) { "no such project: $projectId" }
        stateDir.mkdirs()
        // Flushed before it is named, like the ledger itself: an unflushed write killed with the
        // device leaves an empty file where the choice was.
        val tmp = File(stateDir, "active-project.tmp")
        Durable.writeText(tmp, projectId)
        tmp.renameTo(activeFile)
        Durable.syncDirectory(stateDir)
    }

    fun summaries(): List<ProjectSummary> =
        workspace.listProjects().map { summarise(it) }.sortedByDescending { it.lastModified }

    fun summarise(projectId: String): ProjectSummary {
        val dir = workspace.projectDir(projectId)
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        return ProjectSummary(
            id = projectId,
            title = readTitle(workspace.mainFile(projectId)) ?: projectId,
            mainFile = workspace.mainFile(projectId),
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() },
            lastModified = files.maxOfOrNull { it.lastModified() } ?: 0L,
        )
    }

    /**
     * Reads `option "title"` without parsing the ledger — the picker needs a name, not a
     * balance sheet. Only the head of the file is read, so a 7.7 MB ledger costs nothing.
     */
    private fun readTitle(main: File): String? {
        if (!main.isFile) return null
        return main.useLines { lines ->
            lines.take(TITLE_SCAN_LINES)
                .mapNotNull { TITLE_OPTION.find(it)?.groupValues?.get(1) }
                .firstOrNull()
                // The two escapes Beancount's strings have (a quote and a backslash), in one pass.
                ?.let { ESCAPE.replace(it) { match -> match.groupValues[1] } }
                ?.takeIf { it.isNotBlank() }
        }
    }

    /**
     * Moves a project to the trash rather than deleting it.
     *
     * Invariant 7: a destructive action must be confirmable *or* undoable. Deleting a
     * ledger is the most destructive thing in the app, so it is both — the UI confirms by
     * name, and this keeps the files so the decision can be reversed.
     */
    fun moveToTrash(projectId: String): File {
        require(workspace.exists(projectId)) { "no such project: $projectId" }
        val wasActive = activeProjectId() == projectId
        BackupRecord(stateDir).forget(projectId)
        val trash = File(stateDir, "trash").apply { mkdirs() }
        val target = File(trash, "$projectId-${System.currentTimeMillis()}")
        val source = workspace.projectDir(projectId)
        if (!source.renameTo(target)) {
            source.copyRecursively(target, overwrite = true)
            source.deleteRecursively()
        }
        // The record of a main file that is not main.beancount goes with the project, beside it.
        workspace.rootRecord(projectId).takeIf { it.isFile }?.let { record ->
            if (!record.renameTo(rootBeside(target))) {
                record.copyTo(rootBeside(target), overwrite = true)
                record.delete()
            }
        }
        // Its entry templates go with it. Left where they were they outlived the project, and a new project
        // that took the same id started with somebody else's templates.
        moveFile(workspace.templatesDir.resolve("$projectId.templates"), templatesBeside(target))
        moveFile(workspace.entryFilesDir.resolve(projectId), entryFilesBeside(target))
        moveFile(workspace.shareRulesDir.resolve(projectId), shareRulesBeside(target))
        moveFile(workspace.messageLayoutsDir.resolve(projectId), layoutsBeside(target))
        // An entry half typed is not carried to the trash: nobody is looking at it any more.
        workspace.entryDraftsDir.resolve(projectId).delete()
        // The mirror's folder goes too, or a new project with this id would send its files over the old one's.
        mirrorSettings(projectId, target).forEach { (live, kept) -> moveFile(live, kept) }
        // What was last synced is dropped, not kept: the folder may change while the project is in the trash,
        // and with no record a file that differs is a conflict to choose on.
        MirrorState(workspace).clear(projectId)
        // Deleting the project that is open leaves another one open, the most recently changed, when
        // there is one: the person is not sent to the first-run screen with projects still there.
        // Deleting any other project leaves the open one alone.
        if (wasActive) {
            val next = summaries().firstOrNull()?.id
            if (next != null) setActive(next) else activeFile.delete()
        } else if (activeProjectId() == null) {
            activeFile.delete()
        }
        return target
    }

    /**
     * Puts a trashed project back and returns the id it now has. The id it had is reused when
     * it is free. When a newer project has taken it, the restored one gets the next free id
     * (`my-ledger-2`) rather than being refused: the trash is the only copy, and a name clash
     * is no reason to leave it there.
     */
    fun restoreFromTrash(trashed: File): String {
        val wanted = trashed.name.substringBeforeLast('-')
        val projectId = if (wanted in workspace.takenIds()) idFor(wanted, workspace.takenIds()) else wanted
        val target = workspace.projectDir(projectId)
        require(!target.exists()) { "a project with that id already exists: $projectId" }
        check(trashed.renameTo(target)) { "could not restore ${trashed.name}" }
        // The record follows the project to whatever id it comes back under.
        rootBeside(trashed).takeIf { it.isFile }?.let { record ->
            workspace.rootsDir.mkdirs()
            val destination = workspace.rootRecord(projectId)
            if (!record.renameTo(destination)) {
                record.copyTo(destination, overwrite = true)
                record.delete()
            }
        }
        // The templates follow it too, under whatever id it comes back as.
        val templates = templatesBeside(trashed)
        if (templates.isFile && !workspace.templatesDir.resolve("$projectId.templates").exists()) {
            moveFile(templates, workspace.templatesDir.resolve("$projectId.templates"))
        }
        val entryFiles = entryFilesBeside(trashed)
        if (entryFiles.isFile && !workspace.entryFilesDir.resolve(projectId).exists()) {
            moveFile(entryFiles, workspace.entryFilesDir.resolve(projectId))
        }
        val shareRules = shareRulesBeside(trashed)
        if (shareRules.isFile && !workspace.shareRulesDir.resolve(projectId).exists()) {
            moveFile(shareRules, workspace.shareRulesDir.resolve(projectId))
        }
        val layouts = layoutsBeside(trashed)
        if (layouts.isFile && !workspace.messageLayoutsDir.resolve(projectId).exists()) {
            moveFile(layouts, workspace.messageLayoutsDir.resolve(projectId))
        }
        // Its own settings replace any left under this id, and a record written since it was trashed goes.
        mirrorSettings(projectId, trashed).forEach { (live, kept) -> moveFile(kept, live) }
        MirrorState(workspace).clear(projectId)
        return projectId
    }

    /** What is in the trash: names, sizes and when each went in, newest first. */
    fun trashSummaries(): List<TrashedProject> = trashed().map { folder ->
        val files = folder.walkTopDown().filter { it.isFile }.toList()
        TrashedProject(
            folder = folder.name,
            projectId = folder.name.substringBeforeLast('-'),
            title = readTitle(File(folder, ProjectWorkspace.readRoot(rootBeside(folder))))
                ?: folder.name.substringBeforeLast('-'),
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() },
            trashedAt = folder.name.substringAfterLast('-').toLongOrNull() ?: folder.lastModified(),
        )
    }

    /** Puts a trashed project back; returns its id, which differs from the old one if that was taken. */
    fun restoreFromTrash(folderName: String): String = restoreFromTrash(trashFolder(folderName))

    /** Deletes one trashed project for good. Returns whether it was there. */
    fun deleteFromTrash(folderName: String): Boolean {
        val folder = trashFolder(folderName)
        rootBeside(folder).delete()
        templatesBeside(folder).delete()
        entryFilesBeside(folder).delete()
        shareRulesBeside(folder).delete()
        layoutsBeside(folder).delete()
        mirrorSettings(folder.name, folder).forEach { (_, kept) -> kept.delete() }
        return folder.deleteRecursively()
    }

    /** Deletes everything in the trash for good. Returns how many projects went. */
    fun emptyTrash(): Int = trashed().count {
        rootBeside(it).delete()
        templatesBeside(it).delete()
        entryFilesBeside(it).delete()
        shareRulesBeside(it).delete()
        layoutsBeside(it).delete()
        mirrorSettings(it.name, it).forEach { (_, kept) -> kept.delete() }
        it.deleteRecursively()
    }

    /** A trashed project's entry templates: `<folder>.templates`, a file beside the trashed folder. */
    private fun entryFilesBeside(folder: File) = File(folder.parentFile, folder.name + ".entryfiles")

    /** A trashed project's share rules: `<folder>.sharerules`, beside the trashed folder. */
    private fun shareRulesBeside(folder: File) = File(folder.parentFile, folder.name + ".sharerules")

    /** A trashed project's message layouts: `<folder>.layouts`, beside the trashed folder. */
    private fun layoutsBeside(folder: File) = File(folder.parentFile, folder.name + ".layouts")

    private fun templatesBeside(folder: File) = File(folder.parentFile, folder.name + ".templates")

    /**
     * The app's mirror files for [projectId], each with where it waits beside the trashed [folder]. The names are
     * the app's `MirrorSettings` and `MirrorHistory` ones.
     */
    private fun mirrorSettings(projectId: String, folder: File) =
        MIRROR_FILES.map {
            File(stateDir, "$it-$projectId") to File(folder.parentFile, "${folder.name}.$it")
        }

    /** Moves [from] to [to] when it exists, copying if a rename is not possible. */
    private fun moveFile(from: File, to: File) {
        if (!from.isFile) return
        to.parentFile?.mkdirs()
        if (!from.renameTo(to)) {
            from.copyTo(to, overwrite = true)
            from.delete()
        }
    }

    /** The record of a trashed project's main file: `<folder>.root`, a file beside the trashed folder. */
    private fun rootBeside(folder: File) = File(folder.parentFile, folder.name + ".root")

    /** [name] as a folder directly inside the trash, and nothing else: a name cannot reach out of it. */
    private fun trashFolder(name: String): File {
        val trash = File(stateDir, "trash").canonicalFile
        val folder = File(trash, name).canonicalFile
        require(folder.parentFile == trash && folder.isDirectory) { "not in the trash: $name" }
        return folder
    }

    fun trashed(): List<File> =
        File(stateDir, "trash").listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.name }
            .orEmpty()

    companion object {
        private const val TITLE_SCAN_LINES = 50

        private val MIRROR_FILES = listOf("mirror-folder", "mirror-enabled", "mirror-last-pass", "mirror-history")

        /** `option "title" "..."`, with whatever follows it (a comment, trailing spaces) ignored. */
        private val ESCAPE = Regex("""\\(.)""")
        private val TITLE_OPTION = Regex("""^\s*option\s+"title"\s+"((?:[^"\\]|\\.)*)"""")

        /**
         * Turns a user's title into a directory name. Project ids are validated strictly by
         * [ProjectWorkspace], so this must produce something that passes: letters, digits,
         * hyphen and underscore only.
         */
        fun idFor(title: String, taken: Set<String>): String {
            val base = title.lowercase(Locale.ROOT)
                .map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '-' }
                .joinToString("")
                .trim('-')
                .replace(Regex("-+"), "-")
                .take(48)
                .ifBlank { "ledger" }

            // "plugins" is a ledger's own folder name: as an id, a file beside the ledgers would mark them all.
            if (base !in taken && base != "plugins") return base
            var suffix = 2
            while ("$base-$suffix" in taken) suffix++
            return "$base-$suffix"
        }
    }
}
