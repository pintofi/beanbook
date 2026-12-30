package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.PluginPolicy
import java.io.File
import java.time.Duration
import java.time.Instant

/**
 * What restoring an archive would change, file by file.
 *
 * Shown before anything is touched. A restore is the one operation where a mistake costs
 * work that cannot be typed again, so the user sees what will be added, what will be
 * replaced and — the one that matters most — **what exists now and is not in the backup**.
 */
data class RestoreDiff(
    val added: List<String>,
    val changed: List<String>,
    val removed: List<String>,
    val identical: List<String>,
) {
    val isEmpty: Boolean get() = added.isEmpty() && changed.isEmpty() && removed.isEmpty()

    /** A sentence for the confirmation, in plain terms and never rounded up to "no changes". */
    fun describe(): String = when {
        isEmpty -> "This backup matches your ledger exactly. Restoring would change nothing."
        else -> buildList {
            if (added.isNotEmpty()) add("${added.size} file(s) would be added")
            if (changed.isNotEmpty()) add("${changed.size} file(s) would be replaced")
            if (removed.isNotEmpty()) {
                add("${removed.size} file(s) in your ledger are not in this backup")
            }
        }.joinToString(", ") + "."
    }
}

/** The outcome of staging a restore. Nothing live has been touched in any of these cases. */
sealed interface RestoreStaged {
    data class Ready(
        val staging: File,
        val manifest: BackupManifest,
        val diff: RestoreDiff,
        /**
         * The backup's app data, extracted and verified in a folder of its own outside the projects, or null
         * when the backup has none. Nothing in it is applied until the person has said which of it to apply.
         */
        val appDataStaging: File? = null,
    ) : RestoreStaged

    data class Refused(val problems: List<ArchiveProblem>) : RestoreStaged
}

/** The outcome of restoring a backup as a project of its own. */
sealed interface RestoredNew {
    data class Restored(
        val projectId: String,
        val manifest: BackupManifest,
        /** The plugins that came with it, all turned off. */
        val plugins: RestoredPlugins.Held = RestoredPlugins.Held(emptyList(), emptyList()),
        /** The backup's app data, staged and verified; the caller applies it, or discards it. Null when none. */
        val appDataStaging: File? = null,
    ) : RestoredNew

    data class Refused(val problems: List<ArchiveProblem>) : RestoredNew
}

/**
 * Restores in two deliberate steps: **stage, then activate** (docs/dev/storage-and-backup.md §7).
 *
 * Staging verifies the archive and extracts it beside the project. Activation is a pair of
 * renames, and the project that was there is *kept* as a rollback point rather than deleted.
 * Nothing overwrites the only good copy, ever.
 */
class RestorePlan(
    private val workspace: ProjectWorkspace,
    /** The edition's rules for plugins, so a restored plugin it does not allow is said so. */
    private val pluginPolicy: PluginPolicy? = null,
) {

    /** What the last [activate] did about plugins that came with the project. */
    var lastHeld: RestoredPlugins.Held = RestoredPlugins.Held(emptyList(), emptyList())
        private set


    private val archives = BackupArchive(workspace)

    /** The directory a restore is staged in. Beside the projects, never inside one. */
    fun stagingDir(projectId: String): File =
        workspace.projectsDir.resolve("$projectId$STAGING_SUFFIX")

    /** Where a backup's app data is staged: the app's cache, so it is never taken for a project. */
    fun appDataStagingDir(projectId: String): File =
        workspace.cacheDir.resolve("restoring-appdata-$projectId")

    /**
     * Verifies [archive] and extracts it to a staging directory, then reports what applying
     * it would change. Live data is untouched whatever the outcome.
     */
    fun stage(
        projectId: String,
        archive: File,
        passphrase: CharArray? = null,
        derivation: KeyDerivation? = null,
    ): RestoreStaged {
        val staging = stagingDir(projectId)
        staging.deleteRecursively()
        val appDataDir = appDataStagingDir(projectId)
        appDataDir.deleteRecursively()

        val manifest = archives.peek(archive)
            ?: return RestoreStaged.Refused(listOf(ArchiveProblem.NotAnArchive))
        val withAppData = manifest.appData.isNotEmpty()
        val problems = archives.extract(archive, staging, passphrase, derivation, if (withAppData) appDataDir else null)
        if (problems.isNotEmpty()) {
            staging.deleteRecursively()
            appDataDir.deleteRecursively()
            return RestoreStaged.Refused(problems)
        }

        return RestoreStaged.Ready(staging, manifest, diff(projectId, staging), appDataDir.takeIf { withAppData })
    }

    /**
     * Restores [archive] as a new project, for somebody with no project to restore over: the first
     * run, or a backup of a project that is no longer here. It is named from the backup's title,
     * made unique among the projects that exist, and goes through the same checks as any restore.
     */
    fun restoreAsNew(
        archive: File,
        passphrase: CharArray? = null,
        derivation: KeyDerivation? = null,
    ): RestoredNew {
        val manifest = archives.peek(archive) ?: return RestoredNew.Refused(listOf(ArchiveProblem.NotAnArchive))
        val id = ProjectRegistry.idFor(manifest.projectTitle, workspace.takenIds())
        return when (val staged = stage(id, archive, passphrase, derivation)) {
            is RestoreStaged.Refused -> RestoredNew.Refused(staged.problems)
            is RestoreStaged.Ready -> {
                activate(id, staged.staging, manifest = manifest)
                RestoredNew.Restored(id, manifest, lastHeld, staged.appDataStaging)
            }
        }
    }

    /** Compares a staged restore against the project as it stands. */
    fun diff(projectId: String, staging: File): RestoreDiff {
        val current = workspace.projectDir(projectId)
        val currentFiles = relativeFiles(current)
        val stagedFiles = relativeFiles(staging)

        val added = stagedFiles.keys - currentFiles.keys
        val removed = currentFiles.keys - stagedFiles.keys
        val common = stagedFiles.keys intersect currentFiles.keys
        val (identical, changed) = common.partition { path ->
            currentFiles.getValue(path) == stagedFiles.getValue(path)
        }

        return RestoreDiff(
            added = added.sorted(),
            changed = changed.sorted(),
            removed = removed.sorted(),
            identical = identical.sorted(),
        )
    }

    /**
     * Puts a staged restore in place and keeps what was there.
     *
     * The previous project is renamed aside, not deleted — the user prunes it when they are
     * satisfied. If the second rename fails, the first is undone, so the project is never
     * left missing. The undo history is cleared, because it describes the project that was
     * set aside.
     *
     * @return the directory holding the previous version.
     */
    fun activate(
        projectId: String,
        staging: File,
        now: Instant = Instant.now(),
        /** The backup the files came from: its main file becomes the project's, whatever the project had. */
        manifest: BackupManifest? = null,
    ): File {
        require(staging.isDirectory) { "nothing staged to activate" }
        // Before anything is moved: no plugin arrives turned on, and a failure here changes nothing.
        lastHeld = RestoredPlugins.hold(staging, pluginPolicy)
        val live = workspace.projectDir(projectId)
        val keptAside = workspace.projectsDir.resolve(
            "$projectId$PREVIOUS_SUFFIX${now.toEpochMilli()}",
        )

        if (live.exists()) {
            check(live.renameTo(keptAside)) { "could not set the current ledger aside" }
        }
        if (!staging.renameTo(live)) {
            // Put it back exactly as it was rather than leaving no project at all.
            keptAside.renameTo(live)
            error("could not put the restored ledger in place")
        }
        // The restored files are not the ones the saved copies were taken from. Undo would
        // put an older copy back over them, so the history belongs to the project that was
        // set aside, and the restored one starts with none.
        WriteJournal(workspace).forget(projectId)
        if (manifest != null) {
            // Set only once the files are in place: a record for a file that is not there is refused.
            val root = manifest.rootFile
            if (root != null) workspace.setRoot(projectId, root) else workspace.clearRoot(projectId)
        }
        return keptAside
    }

    /** Rollback points left by previous restores, newest first. */
    fun rollbackPoints(projectId: String): List<File> =
        workspace.projectsDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("$projectId$PREVIOUS_SUFFIX") }
            ?.sortedByDescending { it.name }
            .orEmpty()

    fun discardStaging(projectId: String) {
        stagingDir(projectId).deleteRecursively()
        appDataStagingDir(projectId).deleteRecursively()
    }

    private fun relativeFiles(root: File): Map<String, String> =
        if (!root.isDirectory) {
            emptyMap()
        } else {
            root.walkTopDown()
                .filter { it.isFile }
                .map { it.relativeTo(root).path.replace(File.separatorChar, '/') }
                .filterNot { BackupArchive.isExcluded(it) }
                .associateWith { BackupArchive.sha256(File(root, it)) }
        }

    internal companion object {
        private const val STAGING_SUFFIX = ".restoring"
        const val PREVIOUS_SUFFIX = ".previous-"
    }
}

/**
 * Which backups to keep (docs/dev/storage-and-backup.md §7).
 *
 * Retention deletes someone's backups, so the rules are conservative and explicit: the
 * newest [keepCount] are always kept whatever their age, and age only ever removes archives
 * beyond that. A configuration that would delete everything keeps the newest one anyway —
 * "no backups at all" is never the right answer to a retention setting.
 */
data class BackupRetention(
    val keepCount: Int = 10,
    val keepFor: Duration = Duration.ofDays(365),
) {
    data class Archive(val name: String, val createdAt: Instant)

    fun expired(archives: List<Archive>, now: Instant): List<Archive> {
        if (archives.isEmpty()) return emptyList()
        val newestFirst = archives.sortedByDescending { it.createdAt }
        // The newest few are always kept, however old; age only removes what is beyond them.
        val rest = newestFirst.drop(maxOf(keepCount, 1))
        return rest.filter { Duration.between(it.createdAt, now) > keepFor }
    }

    fun keep(archives: List<Archive>, now: Instant): List<Archive> =
        archives - expired(archives, now).toSet()
}
