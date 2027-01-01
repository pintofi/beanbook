package io.github.pintofi.beanbook.app.mirror

import io.github.pintofi.beanbook.app.plainReason
import android.content.Context
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.diagnostics.Diagnostics
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.ConflictCopies
import io.github.pintofi.beanbook.core.data.MirrorAction
import io.github.pintofi.beanbook.core.data.MirrorChoice
import io.github.pintofi.beanbook.core.data.MirrorPlan
import io.github.pintofi.beanbook.core.data.MirrorPlanResult
import io.github.pintofi.beanbook.core.data.MirrorResolution
import io.github.pintofi.beanbook.core.data.MirrorState
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.data.ProjectWriter
import io.github.pintofi.beanbook.core.data.WriteJournal
import io.github.pintofi.beanbook.engine.local.ControlCheck
import io.github.pintofi.beanbook.core.data.WriteResult
import io.github.pintofi.beanbook.app.mirror.MirrorHistoryEntry.Kind
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Auto-mirror: the project, copied out to a folder the user chose
 * (docs/dev/storage-and-backup.md §6).
 *
 * The private workspace stays canonical. This is a copy *out*, plus the ability to take
 * changes back in — not a second source of truth, and never a merge. Every case the app
 * cannot decide by itself becomes a conflict the user resolves, with both versions kept.
 *
 * Three rules hold this together:
 *
 *  * **Never while a write is in flight.** A pass is skipped if the journal has an open
 *    transaction: mirroring a file mid-rename would copy out something that is about to be
 *    rolled back.
 *  * **Content, not clocks.** `DocumentFile.lastModified()` is unreliable across providers,
 *    so every comparison is a SHA-256 of the bytes.
 *  * **One pass at a time.** Passes are serialised, because two overlapping ones would race
 *    on the same files and could resolve a conflict by accident.
 */
class MirrorController(
    private val context: Context,
    private val workspace: ProjectWorkspace,
    private val journal: WriteJournal,
    private val writer: ProjectWriter,
    private val scope: CoroutineScope,
    private val settings: MirrorSettings,
    /** Whether bringing in the second bytes over the first would add or alter lines that point at files or code. */
    private val changesControl: suspend (ByteArray?, ByteArray, File) -> Boolean = ControlCheck(context)::changes,
    /** The folder behind the chosen address. A test hands in a plain directory, which no picker can give it. */
    private val openFolder: (Uri) -> DocumentFile? = { DocumentFile.fromTreeUri(context, it) },
) {
    private val state = MirrorState(workspace)
    private val pass = Mutex()

    /** True while a pass runs: the commits the pass itself makes (pulling a file in) must not start another. */
    internal val running = java.util.concurrent.atomic.AtomicBoolean(false)

    private val _conflicts = MutableStateFlow<List<MirrorAction.Conflict>>(emptyList())
    val conflicts: StateFlow<List<MirrorAction.Conflict>> = _conflicts.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val historyStore = MirrorHistory(context.filesDir.resolve("state"))

    /** The last ten things the mirror did for the open project, newest first. */
    val history: StateFlow<List<MirrorHistoryEntry>> = historyStore.entries

    private val _status = MutableStateFlow<MirrorStatus>(MirrorStatus.Off)
    /** What mirroring is doing right now, for a screen that says so at all times. */
    val status: StateFlow<MirrorStatus> = _status.asStateFlow()

    init {
        _status.value = restingStatus()
    }

    val folderUri: String? get() = settings.folderUri()

    /**
     * Points the mirror at [projectId]'s own folder and forgets the previous project's
     * conflicts, which belong to files that are no longer open.
     */
    fun useProject(projectId: String) {
        settings.use(projectId)
        historyStore.use(projectId)
        _conflicts.value = emptyList()
        _message.value = null
        _status.value = restingStatus()
    }

    val enabled: Boolean get() = settings.enabled() && folderUri != null

    fun setFolder(uri: String?) {
        val changed = uri != settings.folderUri()
        settings.setFolder(uri)
        if (changed) {
            // What was synced with the old folder says nothing about the new one: kept, every file there would
            // look deleted or changed. Forgotten, the next pass treats both sides as new, and a file that
            // differs becomes a conflict to choose on rather than something overwritten.
            settings.project?.let { id ->
                state.clear(id)
                hashCaches.remove(id)
            }
            _conflicts.value = emptyList()
            _message.value = null
        }
        _status.value = restingStatus()
    }

    fun setEnabled(value: Boolean) {
        settings.setEnabled(value)
        _status.value = restingStatus()
    }

    /**
     * What to show when no pass is running: off, waiting for a decision, or in step.
     *
     * A conflict outranks everything else. A folder chosen with the switch off is still
     * mirrored by hand, so that is "manual" rather than "off" -- the difference decides
     * whether the user should expect their folder to be current.
     */
    private fun restingStatus(): MirrorStatus = when {
        _conflicts.value.isNotEmpty() -> MirrorStatus.NeedsDecision(_conflicts.value.size)
        folderUri == null -> MirrorStatus.Off
        !settings.enabled() -> MirrorStatus.Manual(settings.lastPassAt())
        else -> MirrorStatus.Watching(settings.lastPassAt())
    }

    /** Runs a pass if mirroring is on. Called after every successful commit, and by hand. */
    fun syncAfterCommit(projectId: String) {
        if (!enabled || running.get()) return
        sync(projectId, announce = false, automatic = true)
    }

    /**
     * A pass for a moment a pass cannot have caused itself: a script ended, or the app came back. Unlike
     * [syncAfterCommit] it is never dropped for a pass already running; it waits its turn, because a script that
     * ends during the pass that started on resume would otherwise never be sent.
     */
    fun syncWhenIdle(projectId: String) {
        if (enabled) sync(projectId, announce = false, automatic = true)
    }

    /**
     * Runs [swap], which replaces [projectId]'s files with other ones (a restore), with no pass running.
     *
     * Mirroring that ledger is turned off and the record of what was synced forgotten first. With the record
     * kept, every file the new ones lack would read as deleted here and be removed from the person's folder.
     */
    suspend fun <T> replacing(projectId: String, swap: suspend () -> T): T = pass.withLock {
        settings.turnOff(projectId)
        state.clear(projectId)
        hashCaches.remove(projectId)
        if (settings.project == projectId) {
            _conflicts.value = emptyList()
            _message.value = null
            _status.value = restingStatus()
        }
        swap()
    }

    fun sync(projectId: String, announce: Boolean = true, automatic: Boolean = false) {
        // A pass for a project the settings are not answering for would copy it into
        // another project's folder.
        if (settings.project != projectId) {
            if (announce) _message.value = context.getString(R.string.mirror_other_ledger)
            return
        }
        val folder = folderUri ?: run {
            if (announce) _message.value = "Choose a folder to mirror into first."
            return
        }

        scope.launch {
            pass.withLock {
                // Asked again now the wait is over: a restore may have turned mirroring off meanwhile.
                if (automatic && !(enabled && settings.project == projectId)) return@withLock
                if (journal.pending(projectId).isNotEmpty()) {
                    // A write is in flight; the next commit will trigger another pass.
                    Diagnostics.i(TAG, "mirror skipped: a write is in progress")
                    if (announce) _message.value = context.getString(R.string.mirror_skipped_saving)
                    return@withLock
                }

                _status.value = MirrorStatus.Comparing
                running.set(true)
                val outcome = try {
                    withContext(Dispatchers.IO) { runCatching { runPass(projectId, Uri.parse(folder)) } }
                } finally {
                    running.set(false)
                }
                outcome
                    .onSuccess { result ->
                        recordHistory(result)
                        _conflicts.value = result.plan.conflicts
                        _message.value = describe(result)
                        settings.recordPass(System.currentTimeMillis())
                        _status.value = restingStatus()
                    }
                    .onFailure { failure ->
                        historyStore.record(
                            listOf(
                                MirrorHistoryEntry(
                                    System.currentTimeMillis(),
                                    MirrorHistoryEntry.Kind.FAILED,
                                    failure.plainReason(),
                                ),
                            ),
                        )
                        Diagnostics.w(TAG, "mirror pass failed: $failure", failure)
                        val lost = failure is SecurityException ||
                            failure.message?.contains("no longer reachable") == true
                        _message.value = if (lost) {
                            context.getString(R.string.mirror_folder_lost)
                        } else {
                            "Mirroring failed: ${failure.plainReason()}. Files already copied stay as they are."
                        }
                        _status.value = MirrorStatus.Failed(failure.plainReason())
                    }
            }
        }
    }

    /** File names and what happened to them, for the Mirror page's recent activity. */
    private fun recordHistory(result: MirrorPassOutcome) {
        val now = System.currentTimeMillis()
        val added = buildList {
            result.plan.pushes.forEach { add(MirrorHistoryEntry(now, Kind.SENT, it.path)) }
            result.committed.forEach { add(MirrorHistoryEntry(now, Kind.BROUGHT_IN, it)) }
            result.plan.actions.filterIsInstance<MirrorAction.DeleteThere>()
                .forEach { add(MirrorHistoryEntry(now, Kind.REMOVED, it.path)) }
            result.plan.conflicts.forEach { add(MirrorHistoryEntry(now, Kind.CONFLICT, it.path)) }
            result.refused.forEach { add(MirrorHistoryEntry(now, Kind.FAILED, it)) }
        }
        historyStore.record(added)
    }

    /**
     * What happened, counted from what committed rather than from what was planned.
     *
     * A pass used to report `plan.automatic.size` files synced whatever the writes did. A
     * file the write protocol refused or rolled back was still counted, so "3 file(s) synced"
     * could mean none of them were.
     */
    private fun describe(result: MirrorPassOutcome): String {
        val plan = result.plan
        val landed = plan.pushes.size + result.committed.size
        val refusedNote = if (result.refused.isEmpty()) {
            ""
        } else {
            " ${result.refused.size} could not be applied and your ledger is unchanged " +
                "for those: ${result.refused.first()}"
        }
        return when {
            plan.isClean && result.refused.isEmpty() -> "Everything is already in sync."
            plan.conflicts.isNotEmpty() ->
                context.resources.getQuantityString(R.plurals.mirror_synced, landed, landed) + " " +
                    context.resources.getQuantityString(
                        R.plurals.mirror_need_decision,
                        plan.conflicts.size,
                        plan.conflicts.size,
                    ) + refusedNote
            else -> context.resources.getQuantityString(R.plurals.mirror_synced, landed, landed) + refusedNote
        }
    }

    private suspend fun runPass(projectId: String, folderUri: Uri): MirrorPassOutcome {
        val root = openFolder(folderUri)
            ?: error("that folder is no longer reachable")
        val projectDir = workspace.projectDir(projectId)

        // Before anything is read or written: a folder that is the main file's own folder would get the
        // whole project again under a second copy of its subfolder.
        val mainPath = workspace.rootPath(projectId)
        if ('/' in mainPath) {
            val atRecordedPath = externals.findOne(root, mainPath) != null
            val atTop = !atRecordedPath && externals.findOne(root, mainPath.substringAfterLast('/')) != null
            MirrorPlan.misplacedRoot(mainPath, atRecordedPath, atTop)?.let { error(it) }
        }

        val cache = hashCaches.getOrPut(projectId) { FileHashCache() }
        val local = hashLocal(projectDir, cache)
        val lastSynced = state.read(projectId)
        // The project's files and the ones recorded as synced (a file deleted here is still in the folder), looked
        // up by path. The folder's links are walked only when something known there changed: that is the only
        // way a new link appears, and the walk reads every ledger file over the provider.
        val externalFiles = externals.known(root, MirrorPlan.knownPaths(local, lastSynced))
        // A file in the folder that cannot be read is left out of this pass on both sides. Leaving it out of the
        // folder's side alone would look like "deleted there" and remove the copy here.
        val unreadable = mutableMapOf<String, String>()
        val external = mutableMapOf<String, String>()
        @Suppress("TooGenericExceptionCaught") // a provider can fail a read in any way
        fun hashed(path: String, document: DocumentFile) {
            try {
                external[path] = hash(path, document, cache)
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                unreadable[path] = e.message ?: "it could not be read"
            }
        }
        externalFiles.forEach { (path, document) -> hashed(path, document) }
        if (MirrorPlan.linksMayHaveChanged(external, lastSynced) || state.walkAgain(projectId)) {
            val unopened = mutableSetOf<String>()
            for ((path, document) in externals.linked(root, workspace.rootPath(projectId), unopened)) {
                if (path !in externalFiles) {
                    externalFiles[path] = document
                    hashed(path, document)
                }
            }
            state.setWalkAgain(projectId, unopened.isNotEmpty())
        }
        cache.retain(local.keys.map { "$LOCAL$it" }.toSet() + externalFiles.keys.map { "$EXTERNAL$it" })
        val skipped = unreadable.keys
        val planLocal = local - skipped
        val planned = MirrorPlan.plan(planLocal, external, state.read(projectId) - skipped)
        // Code and control lines are not brought in without the person: such a pull becomes a choice.
        // A file the check cannot open is refused on its own, and is not pulled in unchecked.
        val actions = mutableListOf<MirrorAction>()
        val refused = MirrorApply.each(planned.actions, { it.path }) { action ->
            actions += checked(action, File(projectDir, action.path), externalFiles, external)
        }.toMutableList()
        val plan = MirrorPlanResult(actions)
        Diagnostics.i(TAG, describePlan(plan, local.size, external.size))

        val synced = state.read(projectId).toMutableMap()
        val committed = mutableListOf<String>()
        // Files that already match on both sides are recorded, so a lost state file heals
        // itself on the next pass instead of re-copying everything for ever; a record for a
        // file gone from both sides is dropped.
        val agreed = MirrorPlan.agreed(planLocal, external, synced)
        synced.clear()
        synced.putAll(agreed)
        // What was recorded for a file left out of this pass stays as it was.
        synced.putAll(state.read(projectId).filterKeys { it in skipped })
        unreadable.forEach { (path, why) -> refused += "$path: the folder's app could not read it ($why)" }

        var done = 0
        val total = plan.actions.size
        _status.value = if (total == 0) MirrorStatus.Comparing else MirrorStatus.Copying(0, total)
        refused += MirrorApply.each(plan.actions, { it.path }) { action ->
            when (action) {
                is MirrorAction.PushOut -> {
                    checkUnchangedThere(root, action.path, external[action.path])
                    write(root, action.path, File(projectDir, action.path).readBytes())
                    synced[action.path] = local.getValue(action.path)
                }

                is MirrorAction.PullIn -> {
                    // Through ProjectWriter, not a local helper: a file arriving from a folder
                    // this app does not control is a write to the user's project like any
                    // other, and needs the journal, the snapshot, the re-parse and the undo
                    // entry that go with one. Writing it directly and then reporting the pass
                    // as synced was invariants 2, 3 and 8 at once.
                    //
                    // Containment is ProjectWriter's own first check, so the explicit one that
                    // stood here is no longer needed.
                    val bytes = readCompared(projectId, externalFiles.getValue(action.path), external[action.path])
                    val target = File(projectDir, action.path)
                    val result = MirrorApply.pullIn(writer, projectId, target, local[action.path], bytes)
                    // Only what actually committed is recorded as agreed. Recording a refused
                    // or rolled-back file would tell the next pass the two sides match.
                    if (result is WriteResult.Committed) {
                        synced[action.path] = BackupArchive.sha256(bytes)
                        committed += action.path
                    } else {
                        refused += "${action.path}: ${describeFailure(result)}"
                    }
                }

                is MirrorAction.DeleteThere -> {
                    // The record goes only when the file really did: a provider that refuses the delete
                    // leaves it there, and a record saying it is settled would hide that.
                    checkUnchangedThere(root, action.path, external[action.path])
                    if (externalFiles[action.path]?.delete() != false) {
                        synced.remove(action.path)
                    } else {
                        refused += "${action.path}: the folder's app refused to delete it"
                    }
                }

                is MirrorAction.Conflict -> preserveBothVersions(
                    projectId,
                    action,
                    projectDir,
                    externalFiles[action.path],
                )
            }
            done += 1
            _status.value = MirrorStatus.Copying(done, total)
        }

        state.write(projectId, synced)
        if (refused.isNotEmpty()) {
            Log.w(TAG, "mirror: ${refused.size} file(s) not pulled in: $refused")
        }
        return MirrorPassOutcome(plan, committed, refused)
    }

    /** Only the copy that was compared, and checked for code and control lines, comes in. */
    private fun readCompared(projectId: String, document: DocumentFile, compared: String?): ByteArray {
        val bytes = read(document)
        if (BackupArchive.sha256(bytes) != compared) {
            hashCaches.remove(projectId)
            error("it changed in your folder during the sync, so it was left as it is")
        }
        return bytes
    }

    /** [action] as the person should get it: code and control lines in the folder's copy are looked for first. */
    private suspend fun checked(
        action: MirrorAction,
        mine: File,
        externalFiles: Map<String, DocumentFile>,
        external: Map<String, String>,
    ): MirrorAction = when {
        action is MirrorAction.PullIn ->
            held(mine, externalFiles.getValue(action.path), action.path, external) ?: action
        action is MirrorAction.Conflict && action.kind in OFFERS_THE_FOLDERS -> {
            val points = held(mine, externalFiles.getValue(action.path), action.path, external) != null
            action.copy(shown = external.getValue(action.path), points = points)
        }
        else -> action
    }

    private suspend fun held(
        mine: File,
        theirs: DocumentFile,
        path: String,
        external: Map<String, String>,
    ): MirrorAction.Conflict? {
        val current = mine.takeIf { it.isFile }?.readBytes()
        val code = path.substringAfterLast('.').lowercase() in CODE_EXTENSIONS
        // What is judged must be what was compared: a copy that differs by now is not let through on this one.
        val incoming = read(theirs)
        val compared = BackupArchive.sha256(incoming) == external[path]
        if (!code && compared && !changesControl(current, incoming, mine)) return null
        val kind = if (current == null) {
            MirrorAction.Conflict.Kind.HELD_NEW
        } else {
            MirrorAction.Conflict.Kind.HELD_CHANGE
        }
        return MirrorAction.Conflict(path, kind, shown = external.getValue(path))
    }

    /** One line for the log: how many files each side has and what the pass decided, by path. */
    private fun describePlan(plan: MirrorPlanResult, here: Int, there: Int): String {
        val decided = plan.actions.joinToString("; ") { action ->
            val verb = when (action) {
                is MirrorAction.PushOut -> "send"
                is MirrorAction.PullIn -> "bring in"
                is MirrorAction.DeleteThere -> "remove there"
                is MirrorAction.Conflict -> "conflict"
            }
            "$verb ${action.path}"
        }.ifEmpty { "nothing to do" }
        return "mirror pass: $here here, $there there; $decided"
    }

    /** What a pass planned, and what of it actually landed. */
    private data class MirrorPassOutcome(
        val plan: MirrorPlanResult,
        val committed: List<String>,
        val refused: List<String>,
    )

    private fun describeFailure(result: WriteResult): String = when (result) {
        is WriteResult.Refused -> result.reason
        is WriteResult.RolledBack -> result.reason
        is WriteResult.Committed -> "committed"
    }

    /**
     * Keeps the other side's version beside ours, so a conflict costs nothing while it waits.
     *
     * The copy is named `<file>.conflict-<timestamp>`, which is not a Beancount extension, so
     * it sits in the project visibly without being parsed or included.
     */
    private suspend fun preserveBothVersions(
        projectId: String,
        conflict: MirrorAction.Conflict,
        projectDir: File,
        external: DocumentFile?,
    ) {
        // A held file is code or points at files: not one byte of it goes into the project until chosen.
        val held = conflict.kind == MirrorAction.Conflict.Kind.HELD_CHANGE ||
            conflict.kind == MirrorAction.Conflict.Kind.HELD_NEW
        if (external == null || held) return
        val theirs = read(external)
        // The same copy is already kept while the conflict stands: keeping another on every pass fills the folder
        // and pushes the person's own saves out of Undo.
        if (ConflictCopies.alreadyKept(projectDir, conflict.path, theirs)) return
        val copy = File(projectDir, "${conflict.path}${ConflictCopies.MARK}${Instant.now().epochSecond}")
        if (copy.exists()) return
        // A conflict copy is a new file inside the user's project, so it goes through the
        // same protocol as any other. Its name is not a Beancount extension, so it is not
        // parsed or included, but it is still theirs and still has to be recoverable.
        val result = writer.replaceBytes(
            projectId = projectId,
            file = copy,
            expectedSha = "",
            newContent = theirs,
            operation = "mirror-conflict-copy",
        )
        // The history says "both versions kept", so it has to be true. Nothing is overwritten
        // while the conflict stands, but a copy that was refused is worth a line in the log.
        if (result !is WriteResult.Committed) {
            Log.w(TAG, "conflict copy of ${conflict.path} not kept: ${describeFailure(result)}")
        }
    }

    /**
     * Resolves one conflict by keeping this device's version: it is copied out, or, when this device
     * deleted the file, deleted from the folder too.
     */
    fun keepMine(projectId: String, path: String) = resolve(projectId, path, MirrorChoice.KEEP_MINE)

    /**
     * Resolves one conflict by taking the folder's version: it is brought in, or, when the folder
     * deleted the file, the file is deleted here too (through the write protocol, so Undo and the
     * snapshot can put it back).
     */
    fun keepTheirs(projectId: String, path: String) = resolve(projectId, path, MirrorChoice.KEEP_THEIRS)

    private fun resolve(projectId: String, path: String, choice: MirrorChoice) {
        val folder = folderUri ?: run {
            _message.value = "Choose the mirror folder again, then resolve \"$path\"."
            return
        }
        val seen = _conflicts.value.firstOrNull { it.path == path } ?: run {
            _message.value = "\"$path\" is no longer in conflict."
            return
        }
        // Said at once: the choice waits for any sync pass already running, and a button
        // that answers only when that pass ends looked as if it had not been pressed.
        _message.value = "Resolving \"$path\"…"
        scope.launch {
            pass.withLock {
                val outcome = withContext(Dispatchers.IO) {
                    runCatching {
                        val root = openFolder(Uri.parse(folder))
                            ?: error("that folder is no longer reachable")
                        apply(projectId, root, path, seen, choice)
                    }
                }
                outcome
                    .onSuccess {
                        _conflicts.value = _conflicts.value.filterNot { it.path == path }
                        _message.value = "\"$path\" resolved."
                        _status.value = restingStatus()
                    }
                    .onFailure { _message.value = "Could not resolve \"$path\": ${it.plainReason()}" }
            }
            // A fresh pass records the new agreement and picks up anything else.
            sync(projectId, announce = false)
        }
    }

    /** Set by tests, to change the folder's copy between its check and its read. */
    internal var betweenHashingAndReading: (() -> Unit)? = null

    /**
     * Carries out [choice] on the files as they are now. The two sides are hashed again, and a conflict
     * that changed since it was shown is refused rather than resolved on stale information.
     */
    private suspend fun apply(
        projectId: String,
        root: DocumentFile,
        path: String,
        seen: MirrorAction.Conflict,
        choice: MirrorChoice,
    ) {
        val projectDir = workspace.projectDir(projectId)
        val mine = File(projectDir, path)
        val theirs = externals.findOne(root, path)
        val here = mine.takeIf { it.isFile }?.let { BackupArchive.sha256(it) }
        val there = theirs?.let { hash(it) }
        when (MirrorPlan.resolve(here, there, state.read(projectId)[path], seen.kind, choice, seen.shown)) {
            MirrorResolution.PushOut -> write(root, path, mine.readBytes())
            MirrorResolution.PullIn -> {
                betweenHashingAndReading?.invoke()
                val result = writer.replaceBytes(
                    projectId = projectId,
                    file = mine,
                    expectedSha = here.orEmpty(),
                    newContent = read(requireNotNull(theirs)).also {
                        check(seen.shown == null || BackupArchive.sha256(it) == seen.shown) { CHANGED_AGAIN }
                    },
                    operation = "mirror-keep-theirs",
                )
                check(result is WriteResult.Committed) { describeFailure(result) }
            }
            MirrorResolution.DeleteHere -> {
                val result = writer.delete(
                    projectId = projectId,
                    file = mine,
                    expectedSha = here.orEmpty(),
                    operation = "mirror-accept-delete",
                )
                check(result is WriteResult.Committed) { describeFailure(result) }
            }
            MirrorResolution.DeleteThere ->
                check(requireNotNull(theirs).delete()) { "your folder's app refused to delete it" }
            MirrorResolution.AlreadyAgreed -> Unit
            MirrorResolution.Stale ->
                error(CHANGED_AGAIN)
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    /** A file's hash is read again only when its size or modified time changed (#66); one cache per project. */
    private val hashCaches = HashMap<String, FileHashCache>()

    /** Which files of the folder belong to a project: looked up, never listed. */
    private val externals = ExternalFiles(context.contentResolver)

    private fun hashLocal(projectDir: File, cache: FileHashCache): Map<String, String> =
        MirrorApply.projectFiles(projectDir).associateWith { path ->
            val file = File(projectDir, path)
            cache.hashOf("$LOCAL$path", file.length(), file.lastModified()) { BackupArchive.sha256(file) }
        }

    /** Streamed, so a large PDF is hashed without being held in memory whole. */
    private fun hash(path: String, document: DocumentFile, cache: FileHashCache): String =
        cache.hashOf("$EXTERNAL$path", document.length(), document.lastModified()) { hash(document) }

    private fun hash(document: DocumentFile): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(document.uri)?.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        } ?: error("could not read ${document.name}")
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun read(document: DocumentFile): ByteArray =
        context.contentResolver.openInputStream(document.uri)?.use { it.readBytes() }
            ?: error("could not read ${document.name}")

    /**
     * The folder's copy is read again just before it is sent over or removed: one changed since the pass compared
     * it is left alone, and the next pass offers both versions.
     */
    private fun checkUnchangedThere(root: DocumentFile, path: String, compared: String?) {
        val now = externals.findOne(root, path)?.let { hash(it) }
        check(now == null || now == compared) { "it changed in your folder during the sync, so it was left as it is" }
    }

    private fun write(root: DocumentFile, path: String, bytes: ByteArray) {
        val segments = path.split('/')
        var directory = root
        segments.dropLast(1).forEach { name ->
            directory = directory.findFile(name)?.takeIf { it.isDirectory }
                ?: directory.createDirectory(name)
                ?: error("could not create \"$name\" in your folder")
        }
        val name = segments.last()
        val existing = directory.findFile(name)
        val target = existing ?: directory.createFile("application/octet-stream", name)
            ?: error("could not create \"$path\" in your folder")
        // A folder provider that renames a new file would make it look deleted on the next pass.
        if (target.name != name) error("your folder saved \"$path\" as \"${target.name}\"")
        context.contentResolver.openOutputStream(target.uri, "wt")?.use { it.write(bytes) }
            ?: error("Android would not let Beanbook write \"$path\"")
    }

    private companion object {
        const val TAG = "MirrorController"
        const val LOCAL = "local:"
        const val CHANGED_AGAIN = "it changed again since it was shown. Sync, then choose again"

        /** The conflicts whose second choice brings the folder's copy in. */
        val OFFERS_THE_FOLDERS = setOf(
            MirrorAction.Conflict.Kind.BOTH_CHANGED,
            MirrorAction.Conflict.Kind.DELETED_HERE_CHANGED_THERE,
        )

        /** Files Python or the app would run if a ledger pointed at their folder. */
        val CODE_EXTENSIONS = setOf("py", "pyc", "so")

        const val EXTERNAL = "external:"
    }
}

/**
 * Whether mirroring is on, and where it points, **for one project**.
 *
 * It used to be one folder for the whole app, so opening or creating a second project made
 * the mirror reconcile that project against the first one's folder: a new project pulled in
 * hundreds of the other ledger's files and wrote `.conflict-*` copies of them every pass.
 * Each project now has its own folder, switch and last-pass time. App state, outside any
 * project.
 */
class MirrorSettings(private val stateDir: File) {

    /** The project the settings answer for; null until one is opened. */
    @Volatile
    var project: String? = null
        private set

    /**
     * Makes [id] the project the settings answer for.
     *
     * A folder chosen before settings were per project is handed to the first project opened
     * afterwards, once: it was set up for the project in use at the time, and nothing else
     * can say which that was. Every other project starts with no folder.
     */
    fun use(id: String) {
        project = id
        val legacy = File(stateDir, "mirror-folder")
        if (legacy.isFile && !File(stateDir, "mirror-migrated").exists()) {
            stateDir.mkdirs()
            File(stateDir, "mirror-folder-$id").writeText(legacy.readText())
            File(stateDir, "mirror-enabled").takeIf { it.isFile }
                ?.let { File(stateDir, "mirror-enabled-$id").writeText(it.readText()) }
            File(stateDir, "mirror-last-pass").takeIf { it.isFile }
                ?.let { File(stateDir, "mirror-last-pass-$id").writeText(it.readText()) }
            File(stateDir, "mirror-migrated").writeText(id)
        }
    }

    private fun file(name: String): File? = project?.let { File(stateDir, "$name-$it") }

    fun folderUri(): String? =
        file("mirror-folder")?.takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }

    fun setFolder(uri: String?) {
        val target = file("mirror-folder") ?: return
        stateDir.mkdirs()
        if (uri == null) target.delete() else target.writeText(uri)
    }

    fun enabled(): Boolean =
        file("mirror-enabled")?.takeIf { it.isFile }?.readText()?.trim() == "true"

    fun setEnabled(value: Boolean) {
        val target = file("mirror-enabled") ?: return
        stateDir.mkdirs()
        target.writeText(value.toString())
    }

    /** Whether [id] has a mirror folder, whichever project the settings answer for. */
    fun hasFolder(id: String): Boolean = File(stateDir, "mirror-folder-$id").isFile

    /** Turns automatic passes off for [id], whichever project the settings answer for. */
    fun turnOff(id: String) {
        if (hasFolder(id)) File(stateDir, "mirror-enabled-$id").writeText("false")
    }

    /** When the last pass finished, so a resting screen can say how current the folder is. */
    fun lastPassAt(): Long? =
        file("mirror-last-pass")?.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull()

    fun recordPass(atEpochMs: Long) {
        val target = file("mirror-last-pass") ?: return
        stateDir.mkdirs()
        target.writeText(atEpochMs.toString())
    }
}

/**
 * What mirroring is doing, at every moment.
 *
 * The screen used to say nothing at all between passes: a message appeared after one and
 * stayed until something replaced it, so "3 file(s) synced" was on screen for a folder that
 * had since gone unreachable, and a pass in flight looked identical to one that had never
 * run.
 */
sealed interface MirrorStatus {

    /** No folder chosen. Nothing is being copied anywhere. */
    data object Off : MirrorStatus

    /** A folder is chosen but passes are not automatic: the user mirrors by hand. */
    data class Manual(val lastPassAtEpochMs: Long?) : MirrorStatus

    /** On, and passing after every change. */
    data class Watching(val lastPassAtEpochMs: Long?) : MirrorStatus

    /** Reading both sides. There is no count to show yet. */
    data object Comparing : MirrorStatus

    /** Applying the plan: [done] of [total] files. */
    data class Copying(val done: Int, val total: Int) : MirrorStatus

    /** Files changed in both places. Nothing is overwritten until the user chooses. */
    data class NeedsDecision(val count: Int) : MirrorStatus

    /** The last pass could not finish; what it had already copied stays. */
    data class Failed(val reason: String) : MirrorStatus

    val isRunning: Boolean get() = this is Comparing || this is Copying
}
