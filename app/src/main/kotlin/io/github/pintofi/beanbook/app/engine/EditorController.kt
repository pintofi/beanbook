package io.github.pintofi.beanbook.app.engine

import android.util.Log
import io.github.pintofi.beanbook.app.ui.DetailsReason
import io.github.pintofi.beanbook.app.ui.EditableFile
import io.github.pintofi.beanbook.app.ui.EditorState
import io.github.pintofi.beanbook.app.ui.FolderRow
import io.github.pintofi.beanbook.app.ui.FolderView
import io.github.pintofi.beanbook.app.ui.MirrorBadge
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.MirrorPlan
import io.github.pintofi.beanbook.core.data.DraftStore
import io.github.pintofi.beanbook.core.data.ErrorPolicy
import io.github.pintofi.beanbook.core.data.FileName
import io.github.pintofi.beanbook.core.data.FileSort
import io.github.pintofi.beanbook.core.data.FileTrash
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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    /** Told when a Files action committed (a delete, a new file), with the words for its Undo offer. */
    private val onFileAction: (projectId: String, result: WriteResult.Committed, what: String) -> Unit =
        { _, _, _ -> },
    /** Told when a move committed as two writes, with the one Undo that puts both back. */
    private val onMoved: (projectId: String, what: String, undo: suspend () -> Boolean) -> Unit = { _, _, _ -> },
    /** Told when a Files action changed which files the ledger reads, so the ledger is loaded again. */
    private val onLedgerChanged: (projectId: String) -> Unit = {},
    /** Where the order of the Files list is kept; null keeps it for this run only. */
    private val sortStore: FileSort.Store? = null,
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
    private var reshow: () -> Unit = {}

    /** The open file's text as it is on disk: text the same as this is nothing to keep a draft of. */
    private var savedText: String? = null

    /** How many files have been opened, which tells the editor one opening from the next. */
    private var openings = 0

    /** The ledger the open file belongs to. */
    var openedIn: String? = null
        private set

    private val mover = FolderMove(writer)

    private val _sort = MutableStateFlow(sortStore?.read() ?: FileSort())

    /** How Files orders its rows. */
    val sort: StateFlow<FileSort> = _sort.asStateFlow()

    fun setSort(sort: FileSort) {
        _sort.value = sort
        sortStore?.write(sort)
        reshow()
    }

    /** Reads the folder being shown again, for a change made outside Files (a mirror pass). */
    fun refresh() = reshow()

    /** The files the ledger reads changed (an include added or removed): the rows say which ones. */
    fun ledgerFilesChanged(files: Set<String>) {
        if (files == lastLedgerFiles) return
        lastLedgerFiles = files
        reshow()
    }
    private var lastLedgerFiles: Set<String> = emptySet()
    private val trash = FileTrash(workspace)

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
        reshow = { showFolder(projectId, path, lastLedgerFiles, conflicts, mirrored) }
        lastLedgerFiles = ledgerFiles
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
                    _sort.value.apply(entries).map { entry ->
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

    /**
     * Opens [entry] for editing, or shows its details when it is not text that can be edited without damage.
     * Every file must be UTF-8 text so that saving cannot change it; a file Beancount does not read must
     * also be of a sensible size.
     */
    fun open(projectId: String, entry: FolderEntry, ledgerFiles: Set<String>, line: Int? = null) {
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
                openedIn = projectId
                _message.value = null
                _state.value = EditorState.Details(entry, reason)
                return@launch
            }
            open(projectId, file, line)
        }
    }

    /** Opens the file at [relativePath] with the caret on [line], for a search result. */
    fun openAt(projectId: String, relativePath: String, line: Int, ledgerFiles: Set<String>) {
        val file = File(workspace.projectDir(projectId), relativePath)
        val entry = FolderEntry(file.name, relativePath, false, file.length(), file.lastModified())
        open(projectId, entry, ledgerFiles, line)
    }

    private fun open(projectId: String, file: EditableFile, line: Int? = null) {
        scope.launch {
            val onDisk = withContext(Dispatchers.IO) { File(file.absolutePath) }
            val currentSha = withContext(Dispatchers.IO) { WriteJournal.sha256(onDisk) }
            val diskText = withContext(Dispatchers.IO) { onDisk.readText() }
            val draft = withContext(Dispatchers.IO) {
                drafts.load(projectId, file.relativePath)?.takeUnless { kept ->
                    // Earlier versions kept a draft of a file merely opened. Text that is what the draft
                    // started from was never typed, so it goes rather than warn about a change.
                    (sha256(kept.text) == kept.baseSha)
                        .also { if (it) drafts.clear(projectId, file.relativePath) }
                }
            }

            _message.value = null
            savedText = diskText
            openedIn = projectId
            _state.value = EditorState.Editing(
                file = file,
                text = draft?.text ?: diskText,
                baseSha = draft?.baseSha ?: currentSha,
                restoredDraft = draft != null,
                // A draft taken against an older version of the file: restoring it blindly
                // would revert whatever changed in between, so the UI says so.
                draftIsStale = draft?.isStaleAgainst(currentSha) == true,
                startLine = line,
                opening = ++openings,
            )
            _checks.value = EditorChecks()
            scheduleCheck(projectId, file, draft?.text ?: diskText, 0L, atOpen = true)
        }
    }

    private val _problem = MutableStateFlow<FileProblemNotice?>(null)

    /** Why the last Files action was refused or failed, until the screen has said it. */
    val problem: StateFlow<FileProblemNotice?> = _problem.asStateFlow()

    fun clearProblem() {
        _problem.value = null
    }

    private val _trashed = MutableStateFlow<List<FileTrash.Item>>(emptyList())

    /** What Files has deleted in the last 30 days, newest first. */
    val trashed: StateFlow<List<FileTrash.Item>> = _trashed.asStateFlow()

    fun showTrash(projectId: String) {
        scope.launch { _trashed.value = withContext(Dispatchers.IO) { trash.items(projectId) } }
    }

    private fun problem(kind: FileProblem, detail: String = "") {
        _problem.value = FileProblemNotice(kind, detail)
    }

    private fun nameProblem(bad: FileName.Problem) = problem(
        when (bad) {
            FileName.Problem.EMPTY -> FileProblem.NAME_EMPTY
            FileName.Problem.BAD_CHARACTER -> FileProblem.NAME_CHARS
            FileName.Problem.DOTS -> FileProblem.NAME_DOTS
            FileName.Problem.TOO_LONG -> FileProblem.NAME_LONG
            FileName.Problem.RESERVED -> FileProblem.NAME_RESERVED
            FileName.Problem.EXISTS -> FileProblem.NAME_EXISTS
        },
    )

    private fun failed(result: WriteResult) = problem(
        FileProblem.FAILED,
        when (result) {
            is WriteResult.Refused -> result.reason
            is WriteResult.RolledBack -> result.reason
            is WriteResult.Committed -> ""
        },
    )

    /** Makes an empty file called [name] in [folder] and opens it. */
    fun createFile(projectId: String, folder: String, name: String) {
        scope.launch {
            val projectDir = workspace.projectDir(projectId)
            val clean = name.trim()
            val siblings = withContext(Dispatchers.IO) { FolderListing.list(projectDir, folder) }
                ?.map { it.name } ?: return@launch problem(FileProblem.GONE)
            FileName.check(clean, siblings)?.let { return@launch nameProblem(it) }
            val result = writer.replace(
                projectId = projectId,
                file = File(projectDir, if (folder.isEmpty()) clean else "$folder/$clean"),
                expectedSha = "",
                newContent = "",
                operation = "files-create",
                policy = ErrorPolicy.KEEP_AND_REPORT,
            )
            if (result !is WriteResult.Committed) return@launch failed(result)
            onFileAction(projectId, result, "created $clean")
            val entry = withContext(Dispatchers.IO) { FolderListing.list(projectDir, folder) }
                ?.firstOrNull { it.name == clean }
            reshow()
            if (entry != null) open(projectId, entry, lastLedgerFiles)
        }
    }

    /**
     * Adds an `include` line for a file the ledger does not read to the end of the main file. The write is
     * refused and rolled back if the file brings errors the ledger did not have, and Undo takes the line out.
     */
    fun includeInMain(projectId: String, row: FolderRow) {
        if (row.isMain || row.readByLedger) return
        scope.launch {
            val main = workspace.mainFile(projectId)
            val target = File(workspace.projectDir(projectId), row.entry.relativePath)
            val include = target.relativeTo(main.parentFile ?: target.parentFile).path.replace(File.separatorChar, '/')
            val text = withContext(Dispatchers.IO) { main.readText() }
            if (Regex("""(?m)^\s*include\s+"${Regex.escape(include)}"""").containsMatchIn(text)) {
                onLedgerChanged(projectId)
                return@launch problem(FileProblem.ALREADY_INCLUDED)
            }
            val result = writer.append(projectId, main, "include \"$include\"\n", operation = "files-include")
            if (result !is WriteResult.Committed) return@launch failed(result)
            onFileAction(projectId, result, "included ${row.entry.name}")
            onLedgerChanged(projectId)
        }
    }

    /** Makes an empty folder called [name] in [folder]. Nothing is journalled: there is nothing in it to lose. */
    fun createFolder(projectId: String, folder: String, name: String) {
        scope.launch {
            val projectDir = workspace.projectDir(projectId)
            val clean = name.trim()
            val siblings = withContext(Dispatchers.IO) { FolderListing.list(projectDir, folder) }
                ?.map { it.name } ?: return@launch problem(FileProblem.GONE)
            FileName.check(clean, siblings)?.let { return@launch nameProblem(it) }
            val made = withContext(Dispatchers.IO) {
                File(projectDir, if (folder.isEmpty()) clean else "$folder/$clean").mkdir()
            }
            if (!made) problem(FileProblem.FAILED)
            reshow()
        }
    }

    /**
     * Deletes the file in [row], after keeping a copy in the 30-day trash. The delete itself goes through
     * the writer, so Undo works and the ledger is checked; a file the ledger reads is refused rather than
     * rolled back, because that is the clearer thing to say.
     */
    fun deleteFile(projectId: String, row: FolderRow) {
        val entry = row.entry
        if (row.isMain) return problem(FileProblem.IS_MAIN)
        if (row.readByLedger) return problem(FileProblem.LEDGER_FILE)
        if ((_state.value as? EditorState.Editing)?.file?.relativePath == entry.relativePath) {
            return problem(FileProblem.FILE_OPEN)
        }
        scope.launch {
            val file = File(workspace.projectDir(projectId), entry.relativePath)
            val bytes = withContext(Dispatchers.IO) { file.takeIf { it.isFile }?.readBytes() }
                ?: return@launch problem(FileProblem.GONE)
            val kept = withContext(Dispatchers.IO) { trash.keep(projectId, entry.relativePath, bytes) }
            val result = writer.delete(projectId, file, WriteJournal.sha256(bytes), operation = "files-delete")
            if (result is WriteResult.Committed) {
                onFileAction(projectId, result, "deleted ${entry.name}")
                withContext(Dispatchers.IO) { drafts.clear(projectId, entry.relativePath) }
            } else {
                withContext(Dispatchers.IO) { trash.forget(kept) }
                failed(result)
            }
            reshow()
        }
    }

    /**
     * Copies the file in [row] to [toFolder] as [newName], or moves it there when [copy] is false (a rename is a
     * move within one folder). A move is the copy and then the delete, each a journalled write; if the delete is
     * refused the copy is taken out again, so a failed move leaves nothing behind.
     */
    fun transfer(projectId: String, row: FolderRow, toFolder: String, newName: String, copy: Boolean) {
        val entry = row.entry
        if (!copy) {
            if (row.isMain) return problem(FileProblem.IS_MAIN)
            if (row.readByLedger) return problem(FileProblem.LEDGER_FILE)
            if ((_state.value as? EditorState.Editing)?.file?.relativePath == entry.relativePath) {
                return problem(FileProblem.FILE_OPEN)
            }
        }
        scope.launch {
            val projectDir = workspace.projectDir(projectId)
            val clean = newName.trim()
            val source = File(projectDir, entry.relativePath)
            val bytes = withContext(Dispatchers.IO) { source.takeIf { it.isFile }?.readBytes() }
                ?: return@launch problem(FileProblem.GONE)
            val siblings = withContext(Dispatchers.IO) { FolderListing.list(projectDir, toFolder) }
                ?.map { it.name } ?: return@launch problem(FileProblem.GONE)
            FileName.check(clean, siblings)?.let { return@launch nameProblem(it) }
            val target = File(projectDir, if (toFolder.isEmpty()) clean else "$toFolder/$clean")
            val made = writer.replaceBytes(
                projectId, target, "", bytes, operation = if (copy) "files-copy" else "files-move",
            )
            if (made !is WriteResult.Committed) return@launch failed(made)
            if (copy) {
                onFileAction(projectId, made, "copied ${entry.name}")
            } else {
                val removed = writer.delete(projectId, source, WriteJournal.sha256(bytes), operation = "files-move")
                if (removed is WriteResult.Committed) {
                    val sha = WriteJournal.sha256(bytes)
                    onMoved(projectId, "moved ${entry.name}") {
                        // Only while the file is where the move left it and nothing is at the old place.
                        val back = writer.replaceBytes(projectId, source, "", bytes, operation = "files-move-undo")
                        val gone = writer.delete(projectId, target, sha, operation = "files-move-undo")
                        back is WriteResult.Committed && gone is WriteResult.Committed
                    }
                    withContext(Dispatchers.IO) { drafts.clear(projectId, entry.relativePath) }
                } else {
                    writer.delete(projectId, target, WriteJournal.sha256(bytes), operation = "files-move-undo")
                    failed(removed)
                }
            }
            reshow()
        }
    }

    /**
     * Renames a folder or moves it into another, with everything in it, as one Undo. A folder holding the main file,
     * a file the ledger reads or the file being edited stays where it is, and so does one too big to hold in memory.
     */
    fun transferFolder(projectId: String, entry: FolderEntry, toFolder: String, newName: String) {
        val inside = toFolder == entry.relativePath || toFolder.startsWith(entry.relativePath + "/")
        if (inside) return problem(FileProblem.FOLDER_INTO_ITSELF)
        val open = (_state.value as? EditorState.Editing)?.file?.relativePath.orEmpty()
        if (open.startsWith(entry.relativePath + "/")) return problem(FileProblem.FILE_OPEN)
        scope.launch {
            val projectDir = workspace.projectDir(projectId)
            val source = File(projectDir, entry.relativePath)
            val clean = newName.trim()
            val siblings = withContext(Dispatchers.IO) { FolderListing.list(projectDir, toFolder) }
                ?.map { it.name } ?: return@launch problem(FileProblem.GONE)
            FileName.check(clean, siblings)?.let { return@launch nameProblem(it) }
            val held = withContext(Dispatchers.IO) {
                val reads = (lastLedgerFiles + workspace.mainFile(projectId).absolutePath)
                    .mapNotNull { runCatching { File(it).canonicalPath }.getOrNull() }
                val here = runCatching { source.canonicalPath + File.separator }.getOrNull()
                when {
                    here == null || !source.isDirectory || !FolderListing.isInside(projectDir, source) ->
                        FileProblem.GONE
                    reads.any { it.startsWith(here) } -> FileProblem.FOLDER_HAS_LEDGER_FILE
                    else -> null
                }
            }
            if (held != null) return@launch problem(held)
            val contents = withContext(Dispatchers.IO) { mover.read(source) }
                ?: return@launch problem(FileProblem.FOLDER_TOO_BIG)
            val target = File(projectDir, if (toFolder.isEmpty()) clean else "$toFolder/$clean")
            when (val moved = mover.move(projectId, source, target, contents)) {
                is FolderMove.Result.Moved -> {
                    onMoved(projectId, "moved ${entry.name}", moved.undo)
                    withContext(Dispatchers.IO) {
                        contents.files.forEach { drafts.clear(projectId, "${entry.relativePath}/${it.relative}") }
                    }
                }
                is FolderMove.Result.Refused -> failed(moved.why)
            }
            reshow()
        }
    }

    /** Removes an empty folder; one with files in it is refused, because Undo could not bring them back. */
    fun deleteFolder(projectId: String, entry: FolderEntry) {
        scope.launch {
            val folder = File(workspace.projectDir(projectId), entry.relativePath)
            val removed = withContext(Dispatchers.IO) {
                when {
                    !FolderListing.isInside(workspace.projectDir(projectId), folder) -> FileProblem.GONE
                    folder.listFiles().orEmpty().isNotEmpty() -> FileProblem.NOT_EMPTY
                    !folder.delete() -> FileProblem.FAILED
                    else -> null
                }
            }
            removed?.let { problem(it) }
            reshow()
        }
    }

    /** Puts a trashed file back where it was, unless something is there now. */
    fun restore(projectId: String, item: FileTrash.Item) {
        scope.launch {
            val target = File(workspace.projectDir(projectId), item.relativePath)
            val bytes = withContext(Dispatchers.IO) { trash.read(item) } ?: return@launch problem(FileProblem.GONE)
            if (target.exists()) return@launch problem(FileProblem.SOMETHING_THERE)
            withContext(Dispatchers.IO) { target.parentFile?.mkdirs() }
            val result = writer.replaceBytes(projectId, target, "", bytes, operation = "files-restore")
            if (result is WriteResult.Committed) {
                onFileAction(projectId, result, "restored ${target.name}")
                withContext(Dispatchers.IO) { trash.forget(item) }
            } else {
                failed(result)
            }
            _trashed.value = withContext(Dispatchers.IO) { trash.items(projectId) }
            reshow()
        }
    }

    fun deleteForever(projectId: String, item: FileTrash.Item) {
        scope.launch {
            withContext(Dispatchers.IO) { trash.forget(item) }
            _trashed.value = withContext(Dispatchers.IO) { trash.items(projectId) }
        }
    }

    fun emptyTrash(projectId: String) {
        scope.launch {
            withContext(Dispatchers.IO) { trash.empty(projectId) }
            _trashed.value = emptyList()
        }
    }

    fun updateText(projectId: String, text: String) {
        val editing = _state.value as? EditorState.Editing ?: return
        // In one step, as a save's update is: the two can run at once, and neither may undo the other.
        _state.update { if (it is EditorState.Editing && it.opening == editing.opening) it.copy(text = text) else it }
        // One save a moment after the last keystroke, not one per key: the writes shared a temp file and could
        // land out of order, and a big file was rewritten for every character.
        scheduleCheck(projectId, editing.file, text, CHECK_DELAY_MS, atOpen = false)
        draftJob?.cancel()
        draftJob = scope.launch {
            delay(DRAFT_DELAY_MS)
            keepDraft(projectId, editing.file, text, editing.baseSha)
        }
    }

    /**
     * Follows an Undo that changed the open file under the editor. With nothing typed since it was saved, the
     * editor takes the restored text; otherwise it keeps what was typed, says the file changed, and keeps the old
     * [EditorState.Editing.baseSha] so that a save is still refused.
     */
    fun followUndo(projectId: String) {
        scope.launch {
            val editing = _state.value as? EditorState.Editing ?: return@launch
            if (openedIn != projectId) return@launch
            val (sha, diskText) = withContext(Dispatchers.IO) {
                runCatching {
                    val onDisk = File(editing.file.absolutePath)
                    WriteJournal.sha256(onDisk) to onDisk.readText()
                }.getOrNull()
            } ?: return@launch
            // Decided in one step after the read, so that nothing typed or closed during it is lost.
            var reloaded = false
            _state.update { now ->
                if (now !is EditorState.Editing || now.opening != editing.opening || now.baseSha == sha) {
                    return@update now
                }
                if (now.text != savedText) return@update now.copy(restoredDraft = true, draftIsStale = true)
                reloaded = true
                savedText = diskText
                now.copy(text = diskText, baseSha = sha, startLine = null, opening = ++openings)
            }
            val now = _state.value as? EditorState.Editing ?: return@launch
            if (_message.value != SAVING && (reloaded || now.draftIsStale)) _message.value = null
            if (!reloaded) return@launch
            // A draft write still waiting holds the undone text, which would now count as unsaved typing.
            draftJob?.cancel()
            draftLock.withLock { withContext(Dispatchers.IO) { drafts.clear(projectId, editing.file.relativePath) } }
            _checks.value = EditorChecks()
            scheduleCheck(projectId, editing.file, diskText, 0L, atOpen = true)
        }
    }

    private suspend fun keepDraft(projectId: String, file: EditableFile, text: String, baseSha: String) {
        draftLock.withLock {
            // Asked once the lock is held: a save this write waited for has changed what counts as saved.
            val clean = text == savedText
            withContext(Dispatchers.IO) {
                if (clean) drafts.clear(projectId, file.relativePath)
                else drafts.save(projectId, file.relativePath, text, baseSha)
            }
        }
    }

    private var draftJob: Job? = null

    /** Held for each write of the open file's draft, so that a save cannot put older text over newer. */
    private val draftLock = Mutex()

    fun discardDraft(projectId: String) {
        val editing = _state.value as? EditorState.Editing ?: return
        scope.launch {
            withContext(Dispatchers.IO) { drafts.clear(projectId, editing.file.relativePath) }
            open(projectId, editing.file)
        }
    }

    /** Closes whatever is open, keeping unsaved typing as its draft. */
    fun close(projectId: String? = openedIn) {
        if (projectId == null) return
        (_state.value as? EditorState.Editing)?.let { editing ->
            // Read now: the next file opened replaces it before the write runs.
            // While a save runs, what the file will hold is not yet [savedText], so nothing counts as clean.
            val clean = editing.text == savedText && _message.value != SAVING
            draftJob?.cancel()
            // Started here, so that it is in line for the lock before anything that comes after this call.
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                draftLock.withLock {
                    withContext(Dispatchers.IO) {
                        if (clean) drafts.clear(projectId, editing.file.relativePath)
                        else drafts.save(projectId, editing.file.relativePath, editing.text, editing.baseSha)
                    }
                }
            }
        }
        checkJob?.cancel()
        _checks.value = EditorChecks()
        _state.value = EditorState.Idle
        // "Saving…" also stops a second save, so it stays until that save answers.
        if (_message.value != SAVING) _message.value = null
    }

    /** Whether the open file holds typing that is not in it yet. */
    val unsaved: Boolean
        get() = (_state.value as? EditorState.Editing)
            ?.let { it.text != savedText || _message.value == SAVING } == true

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
                    val newSha = withContext(Dispatchers.IO) { WriteJournal.sha256(File(editing.file.absolutePath)) }
                    // Read after the last wait above: what is typed, or closed, during it must not be undone.
                    _state.update { now ->
                        if (now !is EditorState.Editing || now.file != editing.file) return@update now
                        savedText = editing.text
                        now.copy(baseSha = newSha, restoredDraft = false, draftIsStale = false)
                    }
                    draftLock.withLock {
                        withContext(Dispatchers.IO) {
                            val typed = (_state.value as? EditorState.Editing)?.takeIf { it.file == editing.file }?.text
                            drafts.keepTypedDuringSave(projectId, editing, typed, newSha)
                        }
                    }
                    onSaved()
                    // A file Beancount does not read can still leave the ledger with errors (a plugin script), but
                    // they are not what was typed here, so only the ledger's own files say "see above".
                    if (result.warnings.isEmpty() || !editing.file.ledger) "Saved."
                    else "Saved. Beancount reports ${errorCount(result.warnings.size)}; see above."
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
        fun sha256(text: String): String = java.security.MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

        const val TAG = "EditorController"
        const val SAVING = "Saving…"
        const val DRAFT_DELAY_MS = 300L
        const val CHECK_DELAY_MS = 600L
        const val MAX_TEXT_BYTES = 1_000_000L
    }
}

/** Why a Files action did not happen; the screen says it in words. */
enum class FileProblem {
    NAME_EMPTY, NAME_CHARS, NAME_DOTS, NAME_LONG, NAME_RESERVED, NAME_EXISTS,
    IS_MAIN, LEDGER_FILE, FILE_OPEN, NOT_EMPTY, GONE, SOMETHING_THERE, FAILED, ALREADY_INCLUDED,
    FOLDER_INTO_ITSELF, FOLDER_TOO_BIG, FOLDER_HAS_LEDGER_FILE,
}

data class FileProblemNotice(val problem: FileProblem, val detail: String = "")

/** Mirrored means the file is what the folder held at the last pass, not merely that it was once sent. */
internal fun mirrorBadge(
    entry: FolderEntry,
    file: File,
    agreed: Map<String, String>?,
    conflicts: Set<String>,
): MirrorBadge? = when {
    agreed == null || entry.isFolder -> null
    !MirrorPlan.isMirrored(entry.relativePath) -> MirrorBadge.NEVER
    entry.relativePath in conflicts -> MirrorBadge.NOT_YET
    agreed[entry.relativePath] == runCatching { BackupArchive.sha256(file) }.getOrNull() -> MirrorBadge.MIRRORED
    else -> MirrorBadge.NOT_YET
}

/**
 * Leaves the draft holding the text as it is now, not as it was when Save was tapped: a write and its re-parse take
 * seconds on a large ledger, and what was typed meanwhile is not in the file. [typed] is the text of the editor if
 * the file is still open; a file closed meanwhile has that typing in its draft, written under the same lock.
 */
private fun DraftStore.keepTypedDuringSave(projectId: String, saved: EditorState.Editing, typed: String?, sha: String) {
    val path = saved.file.relativePath
    val latest = typed ?: load(projectId, path)?.text ?: saved.text
    clear(projectId, path)
    if (latest != saved.text) save(projectId, path, latest, sha)
}

private fun errorCount(count: Int) = if (count == 1) "1 error" else "$count errors"
