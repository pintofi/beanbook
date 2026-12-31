package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.Measure
import kotlinx.coroutines.launch

/**
 * A short form in a sheet from the bottom. While [dirty], it cannot be swiped away, and a tap outside it or
 * Back asks before what was typed is lost. The cancel button is the person saying so, and does not ask.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormSheet(
    title: String,
    dirty: Boolean,
    onDismiss: () -> Unit,
    confirm: @Composable () -> Unit,
    cancel: String = stringResource(R.string.cancel),
    /** Stays put above the part that scrolls. */
    pinned: (@Composable ColumnScope.() -> Unit)? = null,
    /** Full height whatever is in it, for a sheet whose content changes under the reader. */
    fill: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheet = rememberFullSheetState()
    val scope = rememberCoroutineScope()
    var asking by rememberSaveable { mutableStateOf(false) }
    // The sheet may hold on to the first callback it was given, so it reads the latest value.
    val typed by rememberUpdatedState(dirty)
    val leave: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = { if (typed) asking = true else onDismiss() },
        sheetState = sheet,
        sheetGesturesEnabled = !dirty,
        shape = BeanbookShape.sheet,
    ) {
        Column(Modifier.imePadding().padding(horizontal = Measure.gutter).padding(bottom = Measure.gap)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (pinned != null) {
                Column(Modifier.padding(top = Measure.snug, bottom = Measure.snug), content = pinned)
            }
            Column(
                modifier = Modifier
                    .weight(1f, fill = fill)
                    .verticalScroll(rememberScrollState())
                    .padding(top = Measure.snug),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = Measure.gap),
                horizontalArrangement = Arrangement.spacedBy(Measure.snug, Alignment.End),
            ) {
                TonalButton(onClick = leave, shapes = ButtonDefaults.shapes()) { Text(cancel) }
                confirm()
            }
        }
    }
    if (asking) {
        // Keeping brings the sheet back, with everything still in it.
        DiscardQuestion(
            onDiscard = {
                asking = false
                leave()
            },
            onKeep = {
                asking = false
                scope.launch { sheet.show() }
            },
        )
    }
}

/** Asks before what was typed or marked is lost. */
@Composable
internal fun DiscardQuestion(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.discard_typed_title)) },
        confirmButton = {
            Button(colors = destructiveButtonColors(), onClick = onDiscard, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.discard))
            }
        },
        dismissButton = {
            TonalButton(onClick = onKeep, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.keep_editing))
            }
        },
    )
}
