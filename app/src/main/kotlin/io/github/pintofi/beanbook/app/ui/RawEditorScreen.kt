package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.PageStack
import io.github.pintofi.beanbook.app.LocalPeeked
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.engine.EditorChecks
import io.github.pintofi.beanbook.core.domain.BeancountText
import io.github.pintofi.beanbook.core.domain.EditorCompletion
import io.github.pintofi.beanbook.core.domain.LedgerError
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import io.github.pintofi.beanbook.core.domain.TextFind
import kotlinx.coroutines.launch

/** One file the user can edit, as the picker lists it. */
data class EditableFile(
    val relativePath: String,
    val absolutePath: String,
    val sizeBytes: Long,
    /** False for a file Beancount does not read (a config, a CSV, a script): no ledger checks or colouring. */
    val ledger: Boolean = true,
)

/** What the editor is currently doing, so the UI never guesses. */
sealed interface EditorState {
    data object Idle : EditorState
    data class Editing(
        val file: EditableFile,
        val text: String,
        val baseSha: String,
        val restoredDraft: Boolean,
        val draftIsStale: Boolean,
        /** A line to put the caret on and scroll to when the file opens (from a search result). */
        val startLine: Int? = null,
        /** Another number each time a file is opened: the editor takes [text] afresh then, and at no other time. */
        val opening: Int = 0,
    ) : EditorState

    /** A file that is not opened for editing, with the reason, so the screen can say what it is. */
    data class Details(val entry: io.github.pintofi.beanbook.core.data.FolderEntry, val reason: DetailsReason) :
        EditorState
}

/**
 * Raw editing of every file in the project — free forever, and the reason this app can
 * claim not to lock anyone in (docs/dev/distribution.md §4.4).
 *
 * Three rules are visible here:
 *
 *  * **The user's text is never refused.** Saving uses `KEEP_AND_REPORT`: if what they
 *    typed has errors, it is still saved and the errors are shown. Refusing to save would
 *    lose their work, which is worse than an invalid ledger — Beancount tolerates errors,
 *    and so do we.
 *  * **A stale save is refused, not merged.** If the file changed underneath, the save is
 *    rejected with an explanation rather than clobbering the other change.
 *  * **Unsaved text is kept across process death**, and its restoration is announced.
 */
@Composable
fun RawEditorScreen(
    state: EditorState,
    errors: List<LedgerError>,
    message: String?,
    onOpen: (io.github.pintofi.beanbook.core.data.FolderEntry) -> Unit,
    onClose: () -> Unit,
    onTextChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDiscardDraft: () -> Unit,
    modifier: Modifier = Modifier,
    twoPane: Boolean = false,
    vocabulary: LedgerVocabulary? = null,
    checks: EditorChecks = EditorChecks(),
    folder: FolderView? = null,
    onShowFolder: (String) -> Unit = {},
    actions: FilesActions? = null,
) {
    // The folder shown is kept across rotation and a restarted process, as a path from the ledger's folder.
    var path by rememberSaveable { mutableStateOf("") }
    var inTrash by rememberSaveable { mutableStateOf(false) }
    var inSearch by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(inTrash) { if (inTrash) actions?.onShowTrash() }
    LaunchedEffect(path) { onShowFolder(path) }
    // Back reads as one step at a time: out of the file, then up a folder, and only then out of the page.
    val goBack: (String) -> Unit = { left ->
        when (left) {
            OPEN_FILE -> onClose()
            TRASH -> inTrash = false
            SEARCH -> inSearch = false
            else -> path = path.substringBeforeLast('/', "")
        }
    }
    // Each folder as last read, to draw the one above beneath a Back gesture and until it is read again.
    val seen = remember { mutableStateMapOf<String, FolderView>() }
    LaunchedEffect(folder, path) {
        if (folder == null) return@LaunchedEffect
        if (folder.gone) seen.remove(folder.path) else seen[folder.path] = folder
        // A folder that has gone (deleted by a script or the mirror) falls back to the nearest one that is there.
        if (folder.path == path && folder.gone && path.isNotEmpty()) path = path.substringBeforeLast('/', "")
    }
    val browser: @Composable (String, Modifier) -> Unit = { which, m ->
        if (which == TRASH && actions != null) {
            TrashList(actions, m)
        } else if (which == SEARCH && actions != null) {
            SearchResults(actions, m)
        } else {
            val at = which.removePrefix(FOLDER)
            FolderBrowser(
                folder = folder?.takeIf { it.path == at } ?: seen[at],
                onShowFolder = { path = it },
                onOpen = onOpen,
                modifier = m,
                actions = actions,
                onOpenTrash = { inTrash = true },
                onOpenSearch = { inSearch = true },
                header = {
                    if (errors.isNotEmpty()) ErrorBanner(errors)
                    message?.takeUnless(::saidByUndoBar)?.let { MessageBox(it) }
                },
            )
        }
    }
    val listed = if (inTrash) TRASH else if (inSearch) SEARCH else FOLDER + path
    LifecycleResumeEffect(path) {
        onShowFolder(path)
        onPauseOrDispose {}
    }
    if (twoPane) {
        // Nothing is covered here, so Back has nothing to draw.
        BackHandler(
            enabled = (state != EditorState.Idle || path.isNotEmpty() || inTrash || inSearch) && !LocalPeeked.current,
        ) {
            goBack(if (state != EditorState.Idle) OPEN_FILE else listed)
        }
        // List and editor side by side. On a wide window the one-at-a-time flow means
        // closing the file you are editing to see which other files exist, which is exactly
        // the comparison someone editing a ledger across several files wants to make.
        Row(modifier) {
            browser(listed, Modifier.weight(0.38f))
            androidx.compose.material3.VerticalDivider()
            Box(Modifier.weight(0.62f)) {
                when (state) {
                    EditorState.Idle -> Text(
                        stringResource(R.string.files_choose),
                        modifier = Modifier.padding(24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    is EditorState.Details -> FileDetailsOrViewer(state, onClose, actions)
                    is EditorState.Editing -> Editor(
                        state = state,
                        errors = errors,
                        message = message,
                        onClose = onClose,
                        onTextChanged = onTextChanged,
                        onSave = onSave,
                        onDiscardDraft = onDiscardDraft,
                        vocabulary = vocabulary,
                        checks = checks,
                        modifier = Modifier,
                    )
                }
            }
        }
        return
    }

    // Each folder on the way down is a page over the one above; then the trash or search; then the open file.
    val pages = buildList {
        path.split('/').filter { it.isNotEmpty() }.runningReduce { above, name -> "$above/$name" }
            .forEach { add(FOLDER + it) }
        if (inTrash) add(TRASH) else if (inSearch) add(SEARCH)
        if (state != EditorState.Idle) add(OPEN_FILE)
    }
    // The open file as last shown, so that it is still there while its page is on the way out.
    var last by remember { mutableStateOf(state) }
    if (state != EditorState.Idle) last = state
    Box(modifier) {
        PageStack(
            pages = pages,
            onBack = goBack,
            preview = { true },
            base = { browser(FOLDER, Modifier) },
        ) { shown ->
            val open = if (state != EditorState.Idle) state else last
            if (shown != OPEN_FILE) {
                browser(shown, Modifier)
            } else if (open is EditorState.Details) {
                FileDetailsOrViewer(open, onClose, actions, Modifier)
            } else if (open is EditorState.Editing) {
                Editor(
                    state = open,
                    errors = errors,
                    message = message,
                    onClose = onClose,
                    onTextChanged = onTextChanged,
                    onSave = onSave,
                    onDiscardDraft = onDiscardDraft,
                    vocabulary = vocabulary,
                    checks = checks,
                    modifier = Modifier,
                )
            }
        }
    }
}

@Composable
private fun Editor(
    state: EditorState.Editing,
    errors: List<LedgerError>,
    message: String?,
    onClose: () -> Unit,
    onTextChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDiscardDraft: () -> Unit,
    vocabulary: LedgerVocabulary?,
    checks: EditorChecks,
    modifier: Modifier,
) {
    // The field owns the text while the file is open. Every change is told to the caller at once, which keeps the
    // draft and is what is saved; the caller's copy is not read back, because one that lags would undo typing.
    // Not rememberTextFieldState: that one is saveable, and a ledger does not fit in saved state.
    val field = remember(state.file.absolutePath, state.opening) { TextFieldState(state.text, TextRange.Zero) }
    val reporter = rememberTextReporter(field, onTextChanged)
    val text = field.text.toString()
    val selection = field.selection
    fun select(range: TextRange) = field.edit { this.selection = range }
    // Undo and redo are told a moment later; what follows a tap must not run before that.
    fun tellNow() = reporter.tell(field.text.toString())
    /**
     * Replaces [start] to [end] with [with] and leaves the caret at [caret]. False, and nothing changed, when a key
     * landed after this was drawn: the offsets are for the text as it was then.
     */
    fun replace(start: Int, end: Int, with: String, caret: Int): Boolean {
        if (field.text.toString() != text) return false
        field.edit {
            replace(start, end, with)
            this.selection = TextRange(caret)
        }
        tellNow()
        return true
    }
    var finding by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var matchCase by rememberSaveable { mutableStateOf(false) }
    var wholeWord by rememberSaveable { mutableStateOf(false) }
    var regex by rememberSaveable { mutableStateOf(false) }
    var replacement by rememberSaveable { mutableStateOf("") }
    var current by rememberSaveable { mutableStateOf(-1) }
    // The text before the last Replace all, for one Undo.
    var beforeReplaceAll by remember(field) { mutableStateOf<String?>(null) }
    var replacedCount by remember { mutableStateOf(0) }
    var goingToLine by remember { mutableStateOf(false) }
    val matches = remember(text, query, matchCase, wholeWord, regex, finding) {
        if (finding) TextFind.findRanges(text, query, matchCase, wholeWord, regex) else emptyList()
    }
    val at = if (current in matches.indices) current else {
        TextFind.firstFrom(matches.map { it.first }, selection.start)
    }
    // Counted up by whatever should bring the current match into view; typing in the file does not.
    var seek by remember(field) { mutableStateOf(0) }
    fun goTo(i: Int) {
        current = i
        seek++
        if (i in matches.indices) select(TextRange(matches[i].first, matches[i].last + 1))
    }
    fun apply(all: String, caret: Int): Boolean {
        current = -1
        return replace(0, text.length, all, caret)
    }

    // Errors to mark: the live syntax check of this text, and what the last load found in this file while the
    // text is still the one that was loaded (after that their line numbers no longer match).
    val loadedText = remember(field) { text }
    val problems = remember(checks, errors, text, state.file) {
        if (!state.file.ledger) return@remember emptyList<LedgerError>()
        val fromLoad = if (text == loadedText) {
            errors.filter { it.line != null && it.file == state.file.absolutePath }
        } else {
            emptyList()
        }
        (checks.problems + fromLoad)
            .filter { it.line != null }
            .distinctBy { it.line to it.message }
            .sortedBy { it.line }
    }
    val errorLines = remember(problems) { problems.mapNotNull { it.line }.toSet() }
    val caretLine = remember(text, selection.start) {
        1 + text.take(selection.start).count { it == '\n' }
    }
    var confirmingSave by remember { mutableStateOf(false) }
    val newErrors = state.file.ledger && checks.lines > checks.atOpen
    var showOffset by remember { mutableStateOf<(Int) -> Unit>({}) }
    fun showErrorScroll(line: Int) = showOffset(TextFind.offsetOfLine(field.text.toString(), line))
    LaunchedEffect(field, state.startLine) {
        val line = state.startLine ?: return@LaunchedEffect
        select(TextRange(TextFind.offsetOfLine(field.text.toString(), line)))
        // The text has not been laid out yet in the frame that opened it.
        kotlinx.coroutines.delay(150)
        showErrorScroll(line)
    }
    LaunchedEffect(seek, finding) {
        if (!finding) return@LaunchedEffect
        // A replacement is laid out in the next frame.
        androidx.compose.runtime.withFrameNanos {}
        matches.getOrNull(at)?.let { showOffset(it.first) }
    }
    fun showError() {
        val first = problems.firstOrNull()?.line ?: return
        select(TextRange(TextFind.offsetOfLine(text, first)))
        showErrorScroll(first)
    }

    // What the caret is completing, from the line before it. Hidden after a pick until the text changes again.
    var picked by remember(field) { mutableStateOf<String?>(null) }
    val suggestions = vocabulary.takeIf { state.file.ledger }
    val completion = remember(text, selection, suggestions, picked) {
        if (suggestions == null || !selection.collapsed || picked == text) {
            null
        } else {
            EditorCompletion.at(text, selection.start)?.let { context ->
                EditorCompletion.suggestions(context, suggestions).takeIf { it.isNotEmpty() }?.let { context to it }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The same arrow as the section top bar, for the same act. It carries its own
            // description because there is no longer a label to supply one, and it says
            // where it goes: "Back" alone does not, when a file is open inside a section
            // that is itself inside More.
            IconButton(
                onClick = { tellNow(); onClose() },
                modifier = Modifier.semantics { contentDescription = "Back to the file list" },
                shapes = IconButtonDefaults.shapes(),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                state.file.relativePath,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val findCd = stringResource(R.string.find_in_file)
                IconButton(
                    onClick = { finding = !finding },
                    modifier = Modifier.semantics { contentDescription = findCd },
                    shapes = IconButtonDefaults.shapes(),
                ) { Icon(Icons.Filled.Search, contentDescription = null) }
                val lineCd = stringResource(R.string.find_go_to_line)
                IconButton(
                    onClick = { goingToLine = true },
                    modifier = Modifier.semantics { contentDescription = lineCd },
                    shapes = IconButtonDefaults.shapes(),
                ) { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) }
                Button(
                    onClick = { tellNow(); if (newErrors) confirmingSave = true else onSave() },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.save), maxLines = 1, softWrap = false)
                }
            }
        }

        if (state.restoredDraft) {
            MessageBox(
                if (state.draftIsStale) {
                    "Restored unsaved changes, but the file has changed since. Saving will be " +
                        "refused; copy what you need first."
                } else {
                    "Restored unsaved changes from your last session."
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                kind = if (state.draftIsStale) NoticeKind.ERROR else NoticeKind.INFO,
            )
            TonalButton(colors = destructiveButtonColors(),
                onClick = onDiscardDraft,
                modifier = Modifier.padding(horizontal = 12.dp),
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.discard_restored_changes)) }
        }

        message?.takeUnless(::saidByUndoBar)?.let {
            StatusLine(it, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }

        if (errors.isNotEmpty()) ErrorBanner(errors)

        // The field does not scroll itself: the column around it does, so the squiggles drawn behind the text (from
        // the text layout, in the field's own coordinates) stay on their lines while it scrolls.
        val scroll = rememberScrollState()
        var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
        val error = MaterialTheme.colorScheme.error
        val squiggle = with(androidx.compose.ui.platform.LocalDensity.current) { 1.5.dp.toPx() }
        val scope = rememberCoroutineScope()
        showOffset = { offset ->
            layout?.let { l ->
                val line = l.getLineForOffset(offset.coerceAtMost(l.layoutInput.text.length))
                scope.launch { scroll.animateScrollTo(l.getLineTop(line).toInt()) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
            BasicTextField(
                state = field,
                inputTransformation = reporter,
                onTextLayout = { result -> layout = result() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp)
                    .padding(12.dp)
                    .drawBehind {
                        val l = layout ?: return@drawBehind
                        if (errorLines.isEmpty() || l.layoutInput.text.length != text.length) return@drawBehind
                        drawSquiggles(l, TextFind.lineRanges(text, errorLines), error, squiggle)
                    }
                    .semantics { contentDescription = "Source of ${state.file.relativePath}" },
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                outputTransformation = beancountHighlighting(
                    matches = if (finding) matches else emptyList(),
                    current = at,
                    syntax = state.file.ledger,
                ),
            )
        }
        val here = problems.firstOrNull { it.line == caretLine }
        // The find bar needs the room: the text stays marked, and the strip returns when it closes.
        if (finding) Unit else if (here != null) {
            MessageBox(
                stringResource(R.string.editor_error_at_line, caretLine, here.message),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                kind = NoticeKind.ERROR,
            )
        } else if (problems.isNotEmpty()) {
            MessageBox(
                pluralStringResource(R.plurals.editor_error_count, errorLines.size, errorLines.size),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                kind = NoticeKind.ERROR,
            )
        }
        if (confirmingSave) {
            androidx.compose.material3.AlertDialog(
                modifier = Modifier.clearFocusOnBlankTap(),
                onDismissRequest = { confirmingSave = false },
                title = { Text(stringResource(R.string.editor_save_with_errors_title)) },
                text = {
                    Text(
                        pluralStringResource(
                            R.plurals.editor_save_with_errors_body, checks.lines, checks.lines,
                        ),
                    )
                },
                confirmButton = {
                    Button(onClick = { confirmingSave = false; onSave() }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.editor_save_anyway))
                    }
                },
                dismissButton = {
                    TonalButton(
                        onClick = { confirmingSave = false; showError() },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.editor_show_error))
                    }
                },
            )
        }
        completion?.let { (context, options) ->
            Box(Modifier.keepClearOfUndoBar()) { CompletionRow(options) { choice ->
                val insert = EditorCompletion.insertion(context, choice)
                if (replace(context.from, selection.start, insert, context.from + insert.length)) {
                    picked = field.text.toString()
                }
            } }
        }
        beforeReplaceAll?.let { before ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).keepClearOfUndoBar(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MessageBox(
                    pluralStringResource(R.plurals.find_replaced, replacedCount, replacedCount),
                    modifier = Modifier.weight(1f),
                    kind = NoticeKind.SUCCESS,
                )
                TonalButton(
                    onClick = {
                        if (apply(before, minOf(selection.start, before.length))) beforeReplaceAll = null
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.find_undo))
                }
            }
        }
        if (goingToLine) {
            var number by remember { mutableStateOf(caretLine) }
            androidx.compose.material3.AlertDialog(
                modifier = Modifier.clearFocusOnBlankTap(),
                onDismissRequest = { goingToLine = false },
                title = { Text(stringResource(R.string.find_go_to_line)) },
                text = {
                    NumberField(
                        value = number,
                        onValueChange = { number = it },
                        range = 1..9_999_999,
                        label = stringResource(R.string.find_line_number),
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            goingToLine = false
                            select(TextRange(TextFind.offsetOfLine(text, number)))
                            showErrorScroll(number)
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.find_go)) }
                },
            )
        }
        if (finding) {
            EditorFindBar(
                query = query,
                onQuery = { query = it; current = -1; seek++ },
                matchCase = matchCase,
                onMatchCase = { matchCase = it; current = -1; seek++ },
                count = matches.size,
                current = at,
                onPrevious = { goTo(TextFind.previous(matches.size, at)) },
                onNext = { goTo(TextFind.next(matches.size, at)) },
                onClose = { finding = false },
                wholeWord = wholeWord,
                onWholeWord = { wholeWord = it; current = -1; seek++ },
                regex = regex,
                onRegex = { regex = it; current = -1; seek++ },
                invalid = !TextFind.isValid(query, regex),
                replacement = replacement,
                onReplacement = { replacement = it },
                onReplace = {
                    val range = matches.getOrNull(at)
                    val done = range?.let {
                        TextFind.replaceOne(text, it, query, replacement, matchCase, wholeWord, regex)
                    }
                    if (range != null && done != null) {
                        val end = range.last + 1 + done.length - text.length
                        if (replace(range.first, range.last + 1, done.substring(range.first, end), end)) {
                            beforeReplaceAll = null
                            current = -1
                            seek++
                        }
                    }
                },
                onReplaceAll = {
                    TextFind.replaceAll(text, query, replacement, matchCase, wholeWord, regex)?.let { (done, n) ->
                        if (apply(done, minOf(selection.start, done.length))) {
                            beforeReplaceAll = text
                            replacedCount = n
                        }
                    }
                },
            )
        }
    }
}


/** A wavy line under each of [ranges] (character ranges of one line each), from the first letter to the line end. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSquiggles(
    layout: androidx.compose.ui.text.TextLayoutResult,
    ranges: List<IntRange>,
    colour: androidx.compose.ui.graphics.Color,
    width: Float,
) {
    val text = layout.layoutInput.text.text
    for (range in ranges) {
        val first = range.first + text.substring(range.first, range.last + 1).indexOfFirst { !it.isWhitespace() }
            .coerceAtLeast(0)
        val topLine = layout.getLineForOffset(first)
        val lastLine = layout.getLineForOffset(range.last)
        for (line in topLine..lastLine) {
            val from = if (line == topLine) layout.getHorizontalPosition(first, true) else layout.getLineLeft(line)
            val to = layout.getLineRight(line)
            val y = layout.getLineBottom(line) - width
            val step = width * 2f
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(from, y)
                var x = from
                var up = true
                while (x < to) {
                    x = minOf(x + step, to)
                    lineTo(x, if (up) y - width else y + width)
                    up = !up
                }
            }
            drawPath(path, colour, style = androidx.compose.ui.graphics.drawscope.Stroke(width = width))
        }
    }
}

/**
 * The suggestions for what is being typed, in a row that sits above the keyboard. Not a popup: a popup over the
 * soft keyboard is where the entry form's suggestions broke, and a row cannot cover the line being typed.
 */
@Composable
private fun CompletionRow(options: List<String>, onPick: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = { it }) { option ->
            val cd = stringResource(R.string.editor_insert_suggestion, option)
            AssistChip(
                onClick = { onPick(option) },
                label = { Text(option, maxLines = 1) },
                modifier = Modifier.semantics { contentDescription = cd },
            )
        }
    }
}

/**
 * Colours Beancount source in the editor without touching a character of it.
 *
 * An `OutputTransformation` that only adds styles, so the field's text stays the plain text that is saved and
 * hashed. No character is added, removed or reordered, so a caret at offset *n* is still at offset *n*.
 *
 * Colours come from the theme rather than being fixed, so the editor stays readable in dark
 * mode and under a dynamic palette.
 */
@Composable
internal fun beancountHighlighting(
    matches: List<IntRange> = emptyList(),
    current: Int = -1,
    /** False for a file that is not Beancount: only the find matches are marked. */
    syntax: Boolean = true,
): OutputTransformation {
    val scheme = MaterialTheme.colorScheme
    val marks = rememberUpdatedState(Marks(matches, current, syntax, scheme))
    // One object for as long as the field is shown: another one makes the field start its keyboard session again.
    return remember {
        // The colour runs of the text last seen: moving the caret or stepping through find matches asks for the
        // same text again, and colouring a big ledger is the one expensive part.
        var seen: Pair<String, List<BeancountText.Token>>? = null
        OutputTransformation {
            if (length == 0) return@OutputTransformation
            val shown = marks.value
            val text = asCharSequence().toString()
            // One style over everything first: the field compares each new style with every separate stretch styled
            // before it, which adds up on a large ledger. This joins them into one stretch.
            addStyle(SpanStyle(), 0, length)
            if (shown.syntax) {
                val tokens = seen?.takeIf { it.first == text }?.second
                    ?: BeancountText.highlight(text).also { seen = text to it }
                tokens.forEach { token ->
                    // Defensive: a span past the end would throw inside the renderer, where the
                    // stack trace says nothing about the highlighter.
                    if (token.end <= length) {
                        addStyle(SpanStyle(color = shown.colour(token.kind)), token.start, token.end)
                    }
                }
            }
            // Matches over the colours, the current one stronger; only a background, so no offset moves.
            shown.matches.forEachIndexed { i, range ->
                if (range.last < length) {
                    val tint = if (i == shown.current) {
                        shown.scheme.tertiaryContainer
                    } else {
                        shown.scheme.secondaryContainer
                    }
                    addStyle(SpanStyle(background = tint), range.first, range.last + 1)
                }
            }
        }
    }
}

/** What [beancountHighlighting] marks, as last composed. */
private data class Marks(val matches: List<IntRange>, val current: Int, val syntax: Boolean, val scheme: ColorScheme) {
    fun colour(kind: BeancountText.TokenKind) = when (kind) {
        BeancountText.TokenKind.STRING, BeancountText.TokenKind.TAG -> scheme.tertiary
        BeancountText.TokenKind.DATE, BeancountText.TokenKind.KEYWORD -> scheme.primary
        BeancountText.TokenKind.ACCOUNT -> scheme.secondary
        BeancountText.TokenKind.NUMBER -> scheme.onSurface
        BeancountText.TokenKind.COMMENT, BeancountText.TokenKind.CURRENCY -> scheme.onSurfaceVariant
    }
}

/**
 * A file size a person can read at a glance. "5115 B" for a ledger file was accurate and
 * unreadable.
 *
 * Units match `ProjectRegistry.describe`, which already says "KB" on the Projects screen;
 * two spellings of a kilobyte in one app is the kind of detail that looks like a bug.
 */
internal fun fileSize(bytes: Long): String = when {
    bytes < 1_000 -> "$bytes B"
    bytes < 1_000_000 -> "${bytes / 1_000} KB"
    else -> "%.1f MB".format(bytes / 1_000_000.0)
}

/** The keys of the pages Files shows one at a time. */
private const val OPEN_FILE = "file"
private const val TRASH = "trash"
private const val SEARCH = "search"
private const val FOLDER = "folder:"
