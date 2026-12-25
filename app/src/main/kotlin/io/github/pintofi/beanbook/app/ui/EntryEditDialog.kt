package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.theme.Measure

/**
 * Edits one entry's own source text.
 *
 * Text, not fields. Decomposing an entry into a form and rebuilding it would silently drop
 * whatever the form does not model — a comment inside the entry, metadata with no field, the
 * user's own alignment — and invariant 4 forbids exactly that. Replacing the entry's byte
 * range with what the user typed leaves every other byte in the file untouched.
 *
 * Nothing is validated here. The write protocol re-parses before it commits, so an entry that
 * no longer parses is rolled back with the reason rather than caught by a second, weaker
 * check written into the UI.
 */
@Composable
fun EntryEditDialog(
    original: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // The caret starts at the top, where the entry does.
    val field = remember(original) { TextFieldState(original, TextRange.Zero) }

    // The whole screen: an entry's own lines are too wide and too long for a small box.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize().clearFocusOnBlankTap()) {
            Column(
                modifier = Modifier.safeDrawingPadding().padding(Measure.gutter),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.edit_this_entry),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                OutlinedTextField(
                    state = field,
                    label = { Text(stringResource(R.string.entry_text_label)) },
                    placeholder = { Text(stringResource(R.string.hint_entry_text)) },
                    // Monospace, because Beancount's columns are how people read a posting,
                    // and a proportional font makes an aligned ledger look broken.
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                    outputTransformation = beancountHighlighting(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .semantics {
                            contentDescription = "The text of this entry, as it is written in your ledger file"
                        },
                )
                Text(
                    "Saved only if Beancount still accepts the file.",
                    style = MaterialTheme.typography.bodySmall,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Measure.snug, Alignment.End),
                ) {
                    TonalButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.cancel))
                    }
                    val text = field.text.toString()
                    Button(onClick = { onSave(text) }, enabled = text.isNotBlank(), shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.save))
                    }
                }
            }
        }
    }
}
