package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import io.github.pintofi.beanbook.core.domain.BeancountText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.pintofi.beanbook.core.domain.EditorCompletion
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import io.github.pintofi.beanbook.core.domain.TextFind
import io.github.pintofi.beanbook.core.domain.LedgerError

/** One file the user can edit, as the picker lists it. */
data class EditableFile(
    val relativePath: String,
    val absolutePath: String,
    val sizeBytes: Long,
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
    ) : EditorState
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
    files: List<EditableFile>,
    state: EditorState,
    errors: List<LedgerError>,
    message: String?,
    onOpen: (EditableFile) -> Unit,
    onClose: () -> Unit,
    onTextChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDiscardDraft: () -> Unit,
    modifier: Modifier = Modifier,
    twoPane: Boolean = false,
    vocabulary: LedgerVocabulary? = null,
) {
    if (twoPane) {
        // List and editor side by side. On a wide window the one-at-a-time flow means
        // closing the file you are editing to see which other files exist, which is exactly
        // the comparison someone editing a ledger across several files wants to make.
        Row(modifier) {
            FileList(files, errors, message, onOpen, Modifier.weight(0.38f))
            androidx.compose.material3.VerticalDivider()
            Box(Modifier.weight(0.62f)) {
                when (state) {
                    EditorState.Idle -> Text(
                        "Choose a file to edit.",
                        modifier = Modifier.padding(24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    is EditorState.Editing -> Editor(
                        state = state,
                        errors = errors,
                        message = message,
                        onClose = onClose,
                        onTextChanged = onTextChanged,
                        onSave = onSave,
                        onDiscardDraft = onDiscardDraft,
                        vocabulary = vocabulary,
                        modifier = Modifier,
                    )
                }
            }
        }
        return
    }

    when (state) {
        EditorState.Idle -> FileList(files, errors, message, onOpen, modifier)
        is EditorState.Editing -> Editor(
            state = state,
            errors = errors,
            message = message,
            onClose = onClose,
            onTextChanged = onTextChanged,
            onSave = onSave,
            onDiscardDraft = onDiscardDraft,
            vocabulary = vocabulary,
            modifier = modifier,
        )
    }
}

@Composable
private fun FileList(
    files: List<EditableFile>,
    errors: List<LedgerError>,
    message: String?,
    onOpen: (EditableFile) -> Unit,
    modifier: Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize()) {
        if (errors.isNotEmpty()) item { ErrorBanner(errors) }
        message?.let { item { Text(it, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) } }

        items(files, key = { it.absolutePath }) { file ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onOpen(file) }
                    .padding(16.dp)
                    .semantics { contentDescription = "Edit ${file.relativePath}" },
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(file.relativePath, style = MaterialTheme.typography.bodyLarge)
                Text(fileSize(file.sizeBytes), style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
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
    var current by rememberSaveable { mutableStateOf(-1) }
    val matches = remember(state.text, query, matchCase, finding) {
        if (finding) TextFind.find(state.text, query, matchCase) else emptyList()
    }
    val at = if (current in matches.indices) current else TextFind.firstFrom(matches, value.selection.start)
    fun goTo(i: Int) {
        current = i
        if (i in matches.indices) field = value.copy(selection = TextRange(matches[i], matches[i] + query.length))
    }

    // What the caret is completing, from the line before it. Hidden after a pick until the text changes again.
    var picked by remember(state.file.absolutePath) { mutableStateOf<String?>(null) }
    val completion = remember(value.text, value.selection, vocabulary, picked) {
        if (vocabulary == null || !value.selection.collapsed || picked == value.text) {
            null
        } else {
            EditorCompletion.at(value.text, value.selection.start)?.let { context ->
                EditorCompletion.suggestions(context, vocabulary).takeIf { it.isNotEmpty() }?.let { context to it }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // The same arrow as the section top bar, for the same act. It carries its own
            // description because there is no longer a label to supply one, and it says
            // where it goes: "Back" alone does not, when a file is open inside a section
            // that is itself inside More.
            IconButton(
                onClick = onClose,
                modifier = Modifier.semantics { contentDescription = "Back to the file list" },
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                state.file.relativePath,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 14.dp),
            )
            Row {
                val findCd = stringResource(R.string.find_in_file)
                IconButton(
                    onClick = { finding = !finding },
                    modifier = Modifier.semantics { contentDescription = findCd },
                ) { Icon(Icons.Filled.Search, contentDescription = null) }
                Button(onClick = onSave) { Text(stringResource(R.string.save)) }
            }
        }

        if (state.restoredDraft) {
            Text(
                text = if (state.draftIsStale) {
                    "Restored unsaved changes, but the file has changed since. Saving will be " +
                        "refused; copy what you need first."
                } else {
                    "Restored unsaved changes from your last session."
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            OutlinedButton(onClick = onDiscardDraft) { Text(stringResource(R.string.discard_restored_changes)) }
        }

        message?.let { StatusLine(it, Modifier.padding(horizontal = 12.dp)) }

        if (errors.isNotEmpty()) ErrorBanner(errors)

        BasicTextField(
            value = value,
            onValueChange = {
                field = it
                if (it.text != state.text) onTextChanged(it.text)
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
                .semantics { contentDescription = "Source of ${state.file.relativePath}" },
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = beancountHighlighting(
                matches = if (finding) matches else emptyList(),
                length = query.length,
                current = at,
            ),
        )
        completion?.let { (context, options) ->
            CompletionRow(options) { choice ->
                val insert = EditorCompletion.insertion(context, choice)
                val text = value.text.substring(0, context.from) + insert + value.text.substring(value.selection.start)
                field = TextFieldValue(text, TextRange(context.from + insert.length))
                picked = text
                onTextChanged(text)
            }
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
            )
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
            androidx.compose.material3.AssistChip(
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
@Composable
internal fun beancountHighlighting(
    matches: List<Int> = emptyList(),
    length: Int = 0,
    current: Int = -1,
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
        val tokens = cache[0]?.takeIf { it.first == text.text }?.second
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
            matches.forEachIndexed { i, start ->
                if (start + length <= text.text.length) {
                    val tint = if (i == current) scheme.tertiaryContainer else scheme.secondaryContainer
                    addStyle(SpanStyle(background = tint), start, start + length)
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
private fun fileSize(bytes: Long): String = when {
    bytes < 1_000 -> "$bytes B"
    bytes < 1_000_000 -> "${bytes / 1_000} KB"
    else -> "%.1f MB".format(bytes / 1_000_000.0)
}
