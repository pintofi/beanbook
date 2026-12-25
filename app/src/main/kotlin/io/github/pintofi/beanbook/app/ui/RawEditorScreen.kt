package io.github.pintofi.beanbook.app.ui

import androidx.compose.runtime.mutableStateMapOf
import io.github.pintofi.beanbook.app.ledgerBack
import io.github.pintofi.beanbook.app.BackLayers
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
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
    ) : EditorState

    /** A file that is not opened for editing, with the reason, so the screen can say what it is. */
    data class Details(val entry: io.github.pintofi.beanbook.core.data.FolderEntry, val reason: DetailsReason) :
        EditorState
}

/**
 * Raw editing of every file in the project — free forever, and the reason this app can
 * claim not to lock anyone in (docs/distribution.md §4.4).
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
    // In two panes nothing is covered, so nothing is drawn back.
    val drawnBack = ledgerBack(
        enabled = state != EditorState.Idle || path.isNotEmpty() || inTrash || inSearch,
        preview = !twoPane,
    ) {
        when {
            state != EditorState.Idle -> onClose()
            inTrash -> inTrash = false
            inSearch -> inSearch = false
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
                    message?.let { MessageBox(it) }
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

    val above = when {
        state != EditorState.Idle -> listed
        inTrash || inSearch -> FOLDER + path
        path.isNotEmpty() -> (FOLDER + path.substringBeforeLast('/', "")).takeIf { it.removePrefix(FOLDER) in seen }
        else -> null
    }
    BackLayers(drawnBack, if (state == EditorState.Idle) listed else OPEN_FILE, above, modifier) { shown ->
        if (shown != OPEN_FILE) {
            browser(shown, Modifier)
        } else if (state is EditorState.Details) {
            FileDetailsOrViewer(state, onClose, actions, Modifier)
        } else if (state is EditorState.Editing) {
            Editor(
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

// VisualTransformation goes with the TextFieldState API: moving to it rewrites this editor.
@Suppress("DEPRECATION")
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
    // The draft is written when the editor leaves the screen — including when the process
    // is about to be killed, which is the case that matters.
    val latest by rememberUpdatedState(state.text)
    DisposableEffect(state.file.absolutePath) {
        onDispose { onTextChanged(latest) }
    }

    // The field's selection is held here, so the find bar can select a match; the text itself stays the
    // state's, which is what is saved and hashed.
    var field by remember(state.file.absolutePath) { mutableStateOf(TextFieldValue(state.text)) }
    val value = if (field.text == state.text) {
        field
    } else {
        val end = state.text.length
        val sel = TextRange(field.selection.start.coerceAtMost(end), field.selection.end.coerceAtMost(end))
        TextFieldValue(state.text, sel)
    }
    var finding by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var matchCase by rememberSaveable { mutableStateOf(false) }
    var wholeWord by rememberSaveable { mutableStateOf(false) }
    var regex by rememberSaveable { mutableStateOf(false) }
    var replacement by rememberSaveable { mutableStateOf("") }
    var current by rememberSaveable { mutableStateOf(-1) }
    // The text before the last Replace all, for one Undo.
    var beforeReplaceAll by remember(state.file.absolutePath) { mutableStateOf<String?>(null) }
    var replacedCount by remember { mutableStateOf(0) }
    var goingToLine by remember { mutableStateOf(false) }
    val matches = remember(state.text, query, matchCase, wholeWord, regex, finding) {
        if (finding) TextFind.findRanges(state.text, query, matchCase, wholeWord, regex) else emptyList()
    }
    val at = if (current in matches.indices) current else {
        TextFind.firstFrom(matches.map { it.first }, value.selection.start)
    }
    fun goTo(i: Int) {
        current = i
        if (i in matches.indices) field = value.copy(selection = TextRange(matches[i].first, matches[i].last + 1))
    }
    fun apply(text: String, caret: Int) {
        field = TextFieldValue(text, TextRange(caret))
        current = -1
        onTextChanged(text)
    }

    // Errors to mark: the live syntax check of this text, and what the last load found in this file while the
    // text is still the one that was loaded (after that their line numbers no longer match).
    val loadedText = remember(state.file.absolutePath) { state.text }
    val problems = remember(checks, errors, state.text, state.file) {
        if (!state.file.ledger) return@remember emptyList<LedgerError>()
        val fromLoad = if (state.text == loadedText) {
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
    val caretLine = remember(value.text, value.selection.start) {
        1 + value.text.take(value.selection.start.coerceAtMost(value.text.length)).count { it == '\n' }
    }
    var confirmingSave by remember { mutableStateOf(false) }
    val newErrors = state.file.ledger && checks.lines > checks.atOpen
    var showErrorScroll by remember { mutableStateOf<(Int) -> Unit>({}) }
    LaunchedEffect(state.file.absolutePath, state.startLine) {
        val line = state.startLine ?: return@LaunchedEffect
        field = TextFieldValue(state.text, TextRange(TextFind.offsetOfLine(state.text, line)))
        // The text has not been laid out yet in the frame that opened it.
        kotlinx.coroutines.delay(150)
        showErrorScroll(line)
    }
    fun showError() {
        val first = problems.firstOrNull()?.line ?: return
        field = value.copy(selection = TextRange(TextFind.offsetOfLine(value.text, first)))
        showErrorScroll(first)
    }

    // What the caret is completing, from the line before it. Hidden after a pick until the text changes again.
    var picked by remember(state.file.absolutePath) { mutableStateOf<String?>(null) }
    val suggestions = vocabulary.takeIf { state.file.ledger }
    val completion = remember(value.text, value.selection, suggestions, picked) {
        if (suggestions == null || !value.selection.collapsed || picked == value.text) {
            null
        } else {
            EditorCompletion.at(value.text, value.selection.start)?.let { context ->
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
                onClick = onClose,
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
                    onClick = { if (newErrors) confirmingSave = true else onSave() },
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
            TonalButton(
                onClick = onDiscardDraft,
                modifier = Modifier.padding(horizontal = 12.dp),
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.discard_restored_changes)) }
        }

        message?.let { StatusLine(it, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) }

        if (errors.isNotEmpty()) ErrorBanner(errors)

        // The field does not scroll itself: the column around it does, so the squiggles drawn behind the text (from
        // the text layout, in the field's own coordinates) stay on their lines while it scrolls.
        val scroll = rememberScrollState()
        var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
        val error = MaterialTheme.colorScheme.error
        val squiggle = with(androidx.compose.ui.platform.LocalDensity.current) { 1.5.dp.toPx() }
        val scope = rememberCoroutineScope()
        showErrorScroll = { line ->
            layout?.let { l ->
                val index = TextFind.offsetOfLine(value.text, line)
                scope.launch { scroll.animateScrollTo(l.getLineTop(l.getLineForOffset(index)).toInt()) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
            BasicTextField(
                value = value,
                onValueChange = {
                    field = it
                    if (it.text != state.text) onTextChanged(it.text)
                },
                onTextLayout = { layout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp)
                    .padding(12.dp)
                    .drawBehind {
                        val l = layout ?: return@drawBehind
                        if (errorLines.isEmpty() || l.layoutInput.text.length != value.text.length) return@drawBehind
                        drawSquiggles(l, TextFind.lineRanges(value.text, errorLines), error, squiggle)
                    }
                    .semantics { contentDescription = "Source of ${state.file.relativePath}" },
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                visualTransformation = beancountHighlighting(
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
            CompletionRow(options) { choice ->
                val insert = EditorCompletion.insertion(context, choice)
                val text = value.text.substring(0, context.from) + insert + value.text.substring(value.selection.start)
                field = TextFieldValue(text, TextRange(context.from + insert.length))
                picked = text
                onTextChanged(text)
            }
        }
        beforeReplaceAll?.let { before ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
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
                        beforeReplaceAll = null
                        apply(before, minOf(value.selection.start, before.length))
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
                            field = value.copy(selection = TextRange(TextFind.offsetOfLine(value.text, number)))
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
                onQuery = { query = it; current = -1 },
                matchCase = matchCase,
                onMatchCase = { matchCase = it; current = -1 },
                count = matches.size,
                current = at,
                onPrevious = { goTo(TextFind.previous(matches.size, at)) },
                onNext = { goTo(TextFind.next(matches.size, at)) },
                onClose = { finding = false },
                wholeWord = wholeWord,
                onWholeWord = { wholeWord = it; current = -1 },
                regex = regex,
                onRegex = { regex = it; current = -1 },
                invalid = !TextFind.isValid(query, regex),
                replacement = replacement,
                onReplacement = { replacement = it },
                onReplace = {
                    val range = matches.getOrNull(at)
                    val done = range?.let {
                        TextFind.replaceOne(state.text, it, query, replacement, matchCase, wholeWord, regex)
                    }
                    if (range != null && done != null) {
                        beforeReplaceAll = null
                        apply(done, range.first + (done.length - state.text.length + range.last + 1 - range.first))
                    }
                },
                onReplaceAll = {
                    TextFind.replaceAll(state.text, query, replacement, matchCase, wholeWord, regex)?.let { (done, n) ->
                        beforeReplaceAll = state.text
                        replacedCount = n
                        apply(done, minOf(value.selection.start, done.length))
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
 * A `VisualTransformation` rather than a styled value, because the field's text stays a plain
 * `String` the write protocol can hash and compare. `OffsetMapping.Identity` is correct here
 * for the same reason: no character is added, removed or reordered, so a cursor at offset *n*
 * is still at offset *n*. Any transformation that changed length would need a real mapping,
 * and getting that wrong puts the caret in the wrong place on every keystroke.
 *
 * Colours come from the theme rather than being fixed, so the editor stays readable in dark
 * mode and under a dynamic palette.
 */
// VisualTransformation goes with the TextFieldState API: moving to it rewrites these fields.
@Suppress("DEPRECATION")
@Composable
internal fun beancountHighlighting(
    matches: List<IntRange> = emptyList(),
    current: Int = -1,
    /** False for a file that is not Beancount: only the find matches are marked. */
    syntax: Boolean = true,
): VisualTransformation {
    val scheme = MaterialTheme.colorScheme
    val palette = mapOf(
        BeancountText.TokenKind.COMMENT to scheme.onSurfaceVariant,
        BeancountText.TokenKind.STRING to scheme.tertiary,
        BeancountText.TokenKind.DATE to scheme.primary,
        BeancountText.TokenKind.KEYWORD to scheme.primary,
        BeancountText.TokenKind.ACCOUNT to scheme.secondary,
        BeancountText.TokenKind.NUMBER to scheme.onSurface,
        BeancountText.TokenKind.CURRENCY to scheme.onSurfaceVariant,
        BeancountText.TokenKind.TAG to scheme.tertiary,
    )

    // The colour runs of the text last seen: moving the caret or stepping through find matches asks for the
    // same text again, and colouring a big ledger is the one expensive part.
    val cache = remember { arrayOfNulls<Pair<String, List<BeancountText.Token>>>(1) }

    return VisualTransformation { text ->
        val tokens = if (!syntax) emptyList() else cache[0]?.takeIf { it.first == text.text }?.second
            ?: BeancountText.highlight(text.text).also { cache[0] = text.text to it }
        val annotated = buildAnnotatedString {
            append(text.text)
            tokens.forEach { token ->
                // Defensive: a span past the end would throw inside the renderer, where the
                // stack trace says nothing about the highlighter.
                if (token.end <= text.text.length) {
                    palette[token.kind]?.let { colour ->
                        addStyle(SpanStyle(color = colour), token.start, token.end)
                    }
                }
            }
            // Matches over the colours, the current one stronger; only a background, so no offset moves.
            matches.forEachIndexed { i, range ->
                if (range.last < text.text.length) {
                    val tint = if (i == current) scheme.tertiaryContainer else scheme.secondaryContainer
                    addStyle(SpanStyle(background = tint), range.first, range.last + 1)
                }
            }
        }
        TransformedText(annotated, OffsetMapping.Identity)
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
