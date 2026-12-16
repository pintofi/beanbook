package io.github.pintofi.beanbook.app.engine

import android.util.Log
import io.github.pintofi.beanbook.app.ui.DetailsReason
import io.github.pintofi.beanbook.app.ui.EditableFile
import io.github.pintofi.beanbook.app.ui.EditorState
import io.github.pintofi.beanbook.app.ui.FolderRow
import io.github.pintofi.beanbook.app.ui.FolderView
import io.github.pintofi.beanbook.app.ui.MirrorBadge
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.DraftStore
import io.github.pintofi.beanbook.core.data.ErrorPolicy
import io.github.pintofi.beanbook.core.data.FolderEntry
import io.github.pintofi.beanbook.core.data.FolderListing
import io.github.pintofi.beanbook.core.data.LineEndings
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.data.ProjectWriter
import io.github.pintofi.beanbook.core.data.WriteJournal
import io.github.pintofi.beanbook.core.data.WriteResult
import java.io.File
import io.github.pintofi.beanbook.core.domain.LedgerError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The syntax check of the open text: its [problems], and how many lines with an error the file had at [atOpen]. */
data class EditorChecks(val problems: List<LedgerError> = emptyList(), val atOpen: Int = 0) {
    /** How many lines have an error; one bad line often gives several errors. */
    val lines: Int get() = problems.mapNotNull { it.line }.distinct().size
}

/**
 * Drives the raw editor: opening a file, keeping drafts, and saving through the write protocol.
 *
 * Saving uses [ErrorPolicy.KEEP_AND_REPORT]. This is the one place in the app where a write
 * that introduces errors is *kept*: the user typed it deliberately, and refusing to save
 * would lose their work. Generated writes (quick-add, imports) still roll back, because
 * broken output there is our bug rather than their intent.
 */
class EditorController(
    private val workspace: ProjectWorkspace,
    private val writer: ProjectWriter,
    private val drafts: DraftStore,
    private val scope: CoroutineScope,
    /** Told when a save committed, so an Undo can be offered for it. */
    private val onCommitted: (projectId: String, result: WriteResult.Committed) -> Unit = { _, _ -> },
    /** The syntax errors of unsaved text, or null when the engine could not say. */
    private val check: suspend (text: String, relativePath: String, mainFile: String) -> List<LedgerError>? =
        { _, _, _ -> null },
) {
    private val _state = MutableStateFlow<EditorState>(EditorState.Idle)
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private val _checks = MutableStateFlow(EditorChecks())

    /** What the last syntax check found in the open text, and how many errors the file had when it was opened. */
    val checks: StateFlow<EditorChecks> = _checks.asStateFlow()

    private var checkJob: Job? = null

    /** Checks [text] after [delayMs], and keeps the answer only if it is still the text being edited. */
    private fun scheduleCheck(projectId: String, file: EditableFile, text: String, delayMs: Long, atOpen: Boolean) {
        checkJob?.cancel()
        checkJob = scope.launch {
            delay(delayMs)
            if (!file.ledger) return@launch
            val found = withContext(Dispatchers.IO) {
                check(text, file.relativePath, workspace.mainFile(projectId).absolutePath)
            } ?: return@launch
            val current = _state.value as? EditorState.Editing
            if (current?.file != file || current.text != text) return@launch
            _checks.value = _checks.value.copy(
                problems = found,
                atOpen = if (atOpen) found.mapNotNull { it.line }.distinct().size else _checks.value.atOpen,
            )
        }
    }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _folder = MutableStateFlow<FolderView?>(null)

    /** The folder being shown in Files: its rows, or [FolderView.gone] when it is no longer there. */
    val folder: StateFlow<FolderView?> = _folder.asStateFlow()

    private var folderJob: Job? = null

    /**
     * Reads one folder of the ledger's folder for the Files page. [ledgerFiles] are the absolute paths Beancount
     * read (the main file and what it includes); [mirrored] gives what the last mirror pass agreed on, path to
     * content hash, or null when mirroring is off; [conflicts] are the paths waiting for a choice.
     */
    fun showFolder(
        projectId: String,
        path: String,
        ledgerFiles: Set<String>,
        conflicts: Set<String> = emptySet(),
        mirrored: () -> Map<String, String>?,
    ) {
        folderJob?.cancel()
        folderJob = scope.launch {
            _folder.value = withContext(Dispatchers.IO) {
                val projectDir = workspace.projectDir(projectId)
                val entries = FolderListing.list(projectDir, path)
                    ?: return@withContext FolderView(path, emptyList(), gone = true)
                val main = runCatching { workspace.mainFile(projectId).canonicalPath }.getOrNull()
                val sent = mirrored()
                FolderView(
                    path,
                    entries.map { entry ->
                        val absolute = File(projectDir, entry.relativePath)
                        val canonical = runCatching { absolute.canonicalPath }.getOrDefault(absolute.absolutePath)
                        FolderRow(
                            entry = entry,
                            isMain = !entry.isFolder && canonical == main,
                            readByLedger = !entry.isFolder && (
                                absolute.absolutePath in ledgerFiles || canonical in ledgerFiles
                                ),
                            mirror = mirrorBadge(entry, absolute, sent, conflicts),
                        )
                    },
                )
            }
        }
    }

    /** Mirrored means the file is what the folder held at the last pass, not merely that it was once sent. */
    private fun mirrorBadge(
        entry: FolderEntry,
        file: File,
        agreed: Map<String, String>?,
        conflicts: Set<String>,
    ): MirrorBadge? = when {
        agreed == null || entry.isFolder -> null
        BackupArchive.isExcluded(entry.relativePath) || ".conflict-" in entry.relativePath -> MirrorBadge.NEVER
        entry.relativePath in conflicts -> MirrorBadge.NOT_YET
        agreed[entry.relativePath] == runCatching { BackupArchive.sha256(file) }.getOrNull() -> MirrorBadge.MIRRORED
        else -> MirrorBadge.NOT_YET
    }

    /**
     * Opens [entry] for editing, or shows its details when it is not text that can be edited without damage.
     * Every file must be UTF-8 text so that saving cannot change it; a file Beancount does not read must
     * also be of a sensible size.
     */
    fun open(projectId: String, entry: FolderEntry, ledgerFiles: Set<String>) {
        scope.launch {
            val absolute = File(workspace.projectDir(projectId), entry.relativePath)
            val file = EditableFile(
                relativePath = entry.relativePath,
                absolutePath = absolute.absolutePath,
                sizeBytes = entry.sizeBytes,
                ledger = absolute.absolutePath in ledgerFiles ||
                    runCatching { absolute.canonicalPath }.getOrNull() in ledgerFiles ||
                    absolute.canonicalPath == workspace.mainFile(projectId).canonicalPath,
            )
            val reason = withContext(Dispatchers.IO) {
                when {
                    !absolute.isFile -> DetailsReason.GONE
                    // A ledger file has no size cap, but text that is not UTF-8 would be rewritten on save.
                    file.ledger -> if (FolderListing.isText(absolute, Long.MAX_VALUE)) null else DetailsReason.NOT_TEXT
                    absolute.length() > MAX_TEXT_BYTES -> DetailsReason.TOO_BIG
                    !FolderListing.isText(absolute, MAX_TEXT_BYTES) -> DetailsReason.NOT_TEXT
                    else -> null
                }
            }
            if (reason != null) {
                _message.value = null
                _state.value = EditorState.Details(entry, reason)
                return@launch
            }
            open(projectId, file)
        }
    }

    private fun open(projectId: String, file: EditableFile) {
        scope.launch {
            val onDisk = withContext(Dispatchers.IO) { File(file.absolutePath) }
            val currentSha = withContext(Dispatchers.IO) { WriteJournal.sha256(onDisk) }
            val diskText = withContext(Dispatchers.IO) { onDisk.readText() }
            val draft = withContext(Dispatchers.IO) { drafts.load(projectId, file.relativePath) }

            _message.value = null
            _state.value = EditorState.Editing(
                file = file,
                text = draft?.text ?: diskText,
                baseSha = draft?.baseSha ?: currentSha,
                restoredDraft = draft != null,
                // A draft taken against an older version of the file: restoring it blindly
                // would revert whatever changed in between, so the UI says so.
                draftIsStale = draft?.isStaleAgainst(currentSha) == true,
            )
            _checks.value = EditorChecks()
            scheduleCheck(projectId, file, draft?.text ?: diskText, 0L, atOpen = true)
        }
    }

    fun updateText(projectId: String, text: String) {
        val editing = _state.value as? EditorState.Editing ?: return
        _state.value = editing.copy(text = text)
        // One save a moment after the last keystroke, not one per key: the writes shared a temp file and could
        // land out of order, and a big file was rewritten for every character.
        scheduleCheck(projectId, editing.file, text, CHECK_DELAY_MS, atOpen = false)
        draftJob?.cancel()
        draftJob = scope.launch {
            delay(DRAFT_DELAY_MS)
            withContext(Dispatchers.IO) {
                drafts.save(projectId, editing.file.relativePath, text, editing.baseSha)
            }
        }
    }

    private var draftJob: Job? = null

    fun discardDraft(projectId: String) {
        val editing = _state.value as? EditorState.Editing ?: return
        scope.launch {
            withContext(Dispatchers.IO) { drafts.clear(projectId, editing.file.relativePath) }
            open(projectId, editing.file)
        }
    }

    fun close(projectId: String) {
        (_state.value as? EditorState.Editing)?.let { editing ->
            scope.launch {
                withContext(Dispatchers.IO) {
                    drafts.save(projectId, editing.file.relativePath, editing.text, editing.baseSha)
                }
            }
        }
        checkJob?.cancel()
        _checks.value = EditorChecks()
        _state.value = EditorState.Idle
    }

    fun save(projectId: String, onSaved: () -> Unit) {
        val editing = _state.value as? EditorState.Editing ?: return
        // One save at a time: a second tap while the first runs would be refused as stale,
        // after the first had succeeded, and its message would replace "Saved.".
        if (_message.value == SAVING) return
        scope.launch {
            _message.value = SAVING
            val text = withContext(Dispatchers.IO) {
                runCatching { LineEndings.matching(File(editing.file.absolutePath).readText(), editing.text) }
                    .getOrDefault(editing.text)
            }
            val result = writer.replace(
                projectId = projectId,
                file = File(editing.file.absolutePath),
                expectedSha = editing.baseSha,
                newContent = text,
                operation = "raw-edit",
                policy = ErrorPolicy.KEEP_AND_REPORT,
            )

            _message.value = when (result) {
                is WriteResult.Committed -> {
                    onCommitted(projectId, result)
                    withContext(Dispatchers.IO) { drafts.clear(projectId, editing.file.relativePath) }
                    val newSha = withContext(Dispatchers.IO) {
                        WriteJournal.sha256(File(editing.file.absolutePath))
                    }
                    // The text as it is now, not as it was when Save was tapped: a write and its
                    // re-parse take seconds on a large ledger, and what was typed meanwhile is
                    // not in the file. Keeping the older text here, and clearing the draft
                    // above, lost those keystrokes.
                    val now = (_state.value as? EditorState.Editing)
                        ?.takeIf { it.file == editing.file } ?: editing
                    _state.value = now.copy(
                        baseSha = newSha,
                        restoredDraft = false,
                        draftIsStale = false,
                    )
                    if (now.text != editing.text) {
                        withContext(Dispatchers.IO) {
                            drafts.save(projectId, editing.file.relativePath, now.text, newSha)
                        }
                    }
                    onSaved()
                    // A file Beancount does not read can still leave the ledger with errors (a plugin script), but
                    // they are not what was typed here, so only the ledger's own files say "see above".
                    if (result.warnings.isEmpty() || !editing.file.ledger) "Saved."
                    else "Saved. Beancount reports ${result.warnings.size} error(s); see above."
                }

                is WriteResult.Refused ->
                    "Not saved: ${result.reason}. Your text is still here; nothing was overwritten."

                is WriteResult.RolledBack ->
                    "Not saved: ${result.reason}. The file is unchanged."
            }
            Log.i(TAG, "raw edit ${editing.file.relativePath}: ${_message.value}")
        }
    }

    private companion object {
        const val TAG = "EditorController"
        const val SAVING = "Saving…"
        const val DRAFT_DELAY_MS = 300L
        const val CHECK_DELAY_MS = 600L
        const val MAX_TEXT_BYTES = 1_000_000L
    }
}
