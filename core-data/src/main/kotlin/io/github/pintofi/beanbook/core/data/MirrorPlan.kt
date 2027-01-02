package io.github.pintofi.beanbook.core.data

import java.io.File

/**
 * What to do about one file that exists here, there, or both
 * (docs/dev/storage-and-backup.md §6).
 *
 * The rule the whole design turns on: **never silently pick a winner.** Anything the app can
 * work out for itself, it does; anything that needs a human decision waits for one, with
 * both versions kept until it is made.
 */
sealed interface MirrorAction {
    val path: String

    /** Changed here since the last sync, untouched there: copy it out. */
    data class PushOut(override val path: String) : MirrorAction

    /** Changed there since the last sync, untouched here: offer to bring it in. */
    data class PullIn(override val path: String) : MirrorAction

    /** Deleted here, untouched there: remove it there too. */
    data class DeleteThere(override val path: String) : MirrorAction

    /**
     * Changed in both places, or deleted in one and changed in the other.
     *
     * Nothing is overwritten. Both versions are kept — the external one alongside as
     * `<file>.conflict-<timestamp>` — and the user chooses per file.
     */
    data class Conflict(
        override val path: String,
        val kind: Kind,
        /** The hash of the folder's copy the card speaks of, which is all that choosing the folder's covers. */
        val shown: String? = null,
        /** For a conflict: the folder's copy is code, or changes lines that point at files or code. */
        val points: Boolean = false,
    ) : MirrorAction {
        enum class Kind {
            BOTH_CHANGED,

            /** Deleted here, changed there: deleting their edit is not ours to decide. */
            DELETED_HERE_CHANGED_THERE,

            /** Deleted there, changed here: re-creating or accepting the delete is a choice. */
            CHANGED_HERE_DELETED_THERE,

            /**
             * Gone there, unchanged here since the last sync. Deleting a ledger file because
             * a sync provider dropped it — or because a folder was moved — is exactly the
             * kind of "obvious" inference that loses someone their books.
             */
            DELETED_THERE,

            /** The folder's change to a file here is code, or points at files or code: brought in only if chosen. */
            HELD_CHANGE,

            /** As [HELD_CHANGE], for a file that is only in the folder. */
            HELD_NEW,
        }

        fun describe(): String = if (points) {
            "${summary()} The folder's version is code, or changes lines that point at files or code."
        } else {
            summary()
        }

        private fun summary(): String = when (kind) {
            Kind.HELD_CHANGE, Kind.HELD_NEW ->
                "\"$path\" in your folder is code, or changes lines that point at files or code. " +
                    "It has not been brought in."
            Kind.BOTH_CHANGED ->
                "\"$path\" changed both on this device and in your folder. Both versions are " +
                    "kept; choose which one to keep."
            Kind.DELETED_HERE_CHANGED_THERE ->
                "\"$path\" was deleted on this device but changed in your folder. Nothing has " +
                    "been removed there."
            Kind.CHANGED_HERE_DELETED_THERE ->
                "\"$path\" changed on this device but is gone from your folder."
            Kind.DELETED_THERE ->
                "\"$path\" is gone from your folder but is unchanged on this device. Nothing " +
                    "has been deleted here."
        }
    }
}

/** Which side of a conflict the user chose to keep. */
enum class MirrorChoice { KEEP_MINE, KEEP_THEIRS }

/** What to do for one conflict, decided from the files as they are *now*. */
sealed interface MirrorResolution {
    /** Copy this device's file out to the folder. */
    data object PushOut : MirrorResolution

    /** Bring the folder's file in. */
    data object PullIn : MirrorResolution

    /** The folder deleted it and that choice is accepted: remove the file here. */
    data object DeleteHere : MirrorResolution

    /** This device deleted it and that choice is kept: remove the file from the folder. */
    data object DeleteThere : MirrorResolution

    /** The two sides already agree: only the record needs to be settled. */
    data object AlreadyAgreed : MirrorResolution

    /** The files changed again since the conflict was shown, so the choice no longer means what it did. */
    data object Stale : MirrorResolution
}

/** Everything the next mirror pass would do. */
data class MirrorPlanResult(
    val actions: List<MirrorAction>,
) {
    val pushes: List<MirrorAction.PushOut> get() = actions.filterIsInstance<MirrorAction.PushOut>()
    val pulls: List<MirrorAction.PullIn> get() = actions.filterIsInstance<MirrorAction.PullIn>()
    val deletions: List<MirrorAction.DeleteThere>
        get() = actions.filterIsInstance<MirrorAction.DeleteThere>()
    val conflicts: List<MirrorAction.Conflict>
        get() = actions.filterIsInstance<MirrorAction.Conflict>()

    val isClean: Boolean get() = actions.isEmpty()

    /** Actions the app may apply on its own: everything that is not a conflict. */
    val automatic: List<MirrorAction> get() = actions.filterNot { it is MirrorAction.Conflict }
}

/**
 * Decides what a mirror pass should do, from three sets of hashes.
 *
 * Pure, and separated from SAF entirely, because this is where a sync loses data: every
 * combination of "changed here", "changed there" and "last known synced" is a case with a
 * right answer, and they are all enumerated in the tests rather than reasoned about at the
 * call site.
 *
 * Content hashes, not timestamps: `DocumentFile` last-modified is unreliable across
 * providers (docs/dev/storage-and-backup.md §6), and a file whose contents did not change is not
 * a change however its clock reads.
 */
object MirrorPlan {

    /**
     * Whether [path] is the mirror's to compare at all. Never the app's working files or conflict copies, and
     * never the plugins: code the app runs does not come in from, or get removed by, a folder others can write to.
     */
    fun isMirrored(path: String): Boolean =
        !BackupArchive.isExcluded(path) && ".conflict-" !in path &&
            !path.split('/').firstOrNull { it.isNotEmpty() && it != "." }.equals("plugins", ignoreCase = true)

    /** What is approved for a held file is the copy that was shown, not whatever the folder holds by now. */
    private fun resolveHeld(
        here: String?,
        there: String?,
        seen: MirrorAction.Conflict.Kind,
        choice: MirrorChoice,
        shown: String?,
    ): MirrorResolution = when {
        there == null || there != shown || (here == null) != (seen == MirrorAction.Conflict.Kind.HELD_NEW) ->
            MirrorResolution.Stale
        choice == MirrorChoice.KEEP_THEIRS -> MirrorResolution.PullIn
        here != null -> MirrorResolution.PushOut
        else -> MirrorResolution.DeleteThere
    }

    /**
     * What a conflict's [choice] does, judged on the files as they are now.
     *
     * The conflict is worked out again from the current hashes. If it is no longer the same
     * conflict the user was shown ([seen]), the answer is [MirrorResolution.Stale]: a card left on
     * screen must not delete a file that has changed since.
     */
    fun resolve(
        here: String?,
        there: String?,
        synced: String?,
        seen: MirrorAction.Conflict.Kind,
        choice: MirrorChoice,
        shown: String? = null,
    ): MirrorResolution {
        if (here == null && there == null) return MirrorResolution.AlreadyAgreed
        if (here != null && here == there) return MirrorResolution.AlreadyAgreed
        if (seen == MirrorAction.Conflict.Kind.HELD_CHANGE || seen == MirrorAction.Conflict.Kind.HELD_NEW) {
            return resolveHeld(here, there, seen, choice, shown)
        }
        if (choice == MirrorChoice.KEEP_THEIRS && shown != null && there != shown) return MirrorResolution.Stale
        val now = plan(
            local = listOfNotNull(here?.let { "f" to it }).toMap(),
            external = listOfNotNull(there?.let { "f" to it }).toMap(),
            lastSynced = listOfNotNull(synced?.let { "f" to it }).toMap(),
        ).actions.singleOrNull()
        if (now !is MirrorAction.Conflict || now.kind != seen) return MirrorResolution.Stale
        return when (choice) {
            MirrorChoice.KEEP_MINE -> if (here != null) MirrorResolution.PushOut else MirrorResolution.DeleteThere
            MirrorChoice.KEEP_THEIRS -> if (there != null) MirrorResolution.PullIn else MirrorResolution.DeleteHere
        }
    }

    /**
     * The sync record after a pass: what matched is recorded, and a record for a file that is gone
     * from both sides is dropped. A record left behind made a file of the same content that
     * arrived in the folder later look like one this device had deleted, and it was removed.
     */
    fun agreed(
        local: Map<String, String>,
        external: Map<String, String>,
        lastSynced: Map<String, String>,
    ): Map<String, String> {
        val kept = lastSynced.filterKeys { it in local || it in external }.toMutableMap()
        local.forEach { (path, hash) -> if (external[path] == hash) kept[path] = hash }
        return kept
    }

    /**
     * The paths to look up in the folder: the project's own files **and** those recorded as synced. A file
     * synced earlier and deleted here is no longer in the project, but it is still in the folder, and the
     * plan can only offer to delete it there (or notice it changed) if the folder side is asked about it.
     * Looking up the project's files alone made such a file vanish from the plan, left it in the folder
     * untracked, and, if a ledger there still named it, brought it back as if it were new.
     */
    fun knownPaths(local: Map<String, String>, lastSynced: Map<String, String>): Set<String> =
        (local.keys + lastSynced.keys).filter { isMirrored(it) }.toSet()

    /**
     * What to tell the person when the chosen folder is the one that holds the project's main file rather than
     * the one the project's paths start from, or null when the folder is fine.
     *
     * A project imported from a file in a subfolder keeps that folder in its paths (`books/main.beancount`).
     * If the folder chosen for the mirror is `books` itself, none of the project's paths exist there, so a
     * pass would send every file again under a second `books` and leave two copies of the ledger. That is
     * recognised by the main file's name sitting at the folder's top while the recorded path is absent. An
     * empty folder, or one where the recorded path exists, is fine.
     */
    fun misplacedRoot(mainPath: String, atRecordedPath: Boolean, atTop: Boolean): String? {
        if ('/' !in mainPath || atRecordedPath || !atTop) return null
        val folder = mainPath.substringBeforeLast('/')
        val name = mainPath.substringAfterLast('/')
        return "your main file is $mainPath in the ledger, but this folder has $name at its top. " +
            "Choose the folder that contains \"${folder.substringBefore('/')}\", so the files line up. " +
            "Nothing was copied"
    }

    /**
     * Whether the links in the folder's ledger files may have changed since the last pass, so that the walk
     * that follows them is worth its reads: on the first pass, or when any known file differs from what was
     * last synced. A new link can only come from a ledger file that changed, and every pass walks nothing
     * otherwise.
     */
    fun linksMayHaveChanged(external: Map<String, String>, lastSynced: Map<String, String>): Boolean =
        lastSynced.isEmpty() || external.any { (path, hash) -> lastSynced[path] != hash }

    fun plan(
        local: Map<String, String>,
        external: Map<String, String>,
        lastSynced: Map<String, String>,
    ): MirrorPlanResult {
        val paths = (local.keys + external.keys + lastSynced.keys).filter { isMirrored(it) }.sorted()

        val actions = paths.mapNotNull { path ->
            val here = local[path]
            val there = external[path]
            val synced = lastSynced[path]

            when {
                // Identical on both sides: nothing to do, whatever the state says.
                here != null && here == there -> null

                here != null && there != null -> {
                    val changedHere = here != synced
                    val changedThere = there != synced
                    when {
                        changedHere && changedThere ->
                            MirrorAction.Conflict(path, MirrorAction.Conflict.Kind.BOTH_CHANGED)
                        changedHere -> MirrorAction.PushOut(path)
                        changedThere -> MirrorAction.PullIn(path)
                        // Neither matches the recorded sync but both match each other: the
                        // earlier branch caught that, so this is unreachable in practice.
                        else -> null
                    }
                }

                // Only here: new locally, or deleted there.
                here != null && there == null ->
                    when {
                        synced == null -> MirrorAction.PushOut(path)
                        here != synced ->
                            MirrorAction.Conflict(
                                path,
                                MirrorAction.Conflict.Kind.CHANGED_HERE_DELETED_THERE,
                            )
                        else ->
                            MirrorAction.Conflict(path, MirrorAction.Conflict.Kind.DELETED_THERE)
                    }

                // Only there: new externally, or deleted here.
                here == null && there != null ->
                    when {
                        synced == null -> MirrorAction.PullIn(path)
                        there != synced ->
                            MirrorAction.Conflict(
                                path,
                                MirrorAction.Conflict.Kind.DELETED_HERE_CHANGED_THERE,
                            )
                        else -> MirrorAction.DeleteThere(path)
                    }

                // Gone from both sides; only the record remains, and it is stale.
                else -> null
            }
        }

        return MirrorPlanResult(actions)
    }
}

/**
 * What was last known to be identical on both sides, per file.
 *
 * Lives in the **cache** directory: it describes this device's view of a folder that may not
 * exist anywhere else, it is not part of the ledger, and losing it is harmless — a missing
 * record simply makes the next pass treat everything as new, which is conservative in the
 * right direction (nothing is deleted without a record saying it was synced).
 */
class MirrorState(private val workspace: ProjectWorkspace) {

    private fun stateFile(projectId: String): File =
        workspace.cacheDir.resolve(projectId).resolve("mirror-state")

    fun read(projectId: String): Map<String, String> {
        val file = stateFile(projectId)
        if (!file.isFile) return emptyMap()
        return file.readLines()
            .mapNotNull { line ->
                val separator = line.indexOf(' ')
                if (separator <= 0) return@mapNotNull null
                line.substring(separator + 1) to line.substring(0, separator)
            }
            .toMap()
    }

    fun write(projectId: String, hashes: Map<String, String>) {
        val file = stateFile(projectId)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(hashes.entries.sortedBy { it.key }.joinToString("\n") { "${it.value} ${it.key}" })
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    fun clear(projectId: String) {
        stateFile(projectId).delete()
        walkMarker(projectId).delete()
    }

    /**
     * Whether the last walk over the folder's links could not open a file. A new link behind it would otherwise be
     * lost: once the file that names it is recorded as synced, nothing differs and no walk runs.
     */
    fun walkAgain(projectId: String): Boolean = walkMarker(projectId).isFile

    fun setWalkAgain(projectId: String, again: Boolean) {
        val marker = walkMarker(projectId)
        if (again) {
            marker.parentFile?.mkdirs()
            marker.createNewFile()
        } else {
            marker.delete()
        }
    }

    private fun walkMarker(projectId: String): File = stateFile(projectId).resolveSibling("mirror-walk-again")
}
