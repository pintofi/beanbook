package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.capture.NOTIFICATION_SAMPLES
import io.github.pintofi.beanbook.app.capture.NotificationSamples
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class NewLayoutStep { CLOSED, PASTE, NOTIFICATION }

/**
 * What New layout has open. A ViewModel, because turning the phone rebuilds the page: this keeps the message
 * in memory through that without putting it into saved state.
 */
internal class NewLayoutState : ViewModel() {
    var step by mutableStateOf(NewLayoutStep.CLOSED)
    var sample by mutableStateOf<String?>(null)
    var pasted by mutableStateOf("")
    private var onScreen = 0

    fun shown() {
        onScreen++
    }

    /** The page is also rebuilt when the phone turns, so the message is forgotten only if it stays gone. */
    fun left() {
        onScreen--
        viewModelScope.launch {
            delay(REBUILD_MILLIS)
            if (onScreen == 0) {
                step = NewLayoutStep.CLOSED
                sample = null
                pasted = ""
            }
        }
    }
}

private const val REBUILD_MILLIS = 500L

/**
 * A layout from a message the person has: pasted, or in the Expert edition picked from the notifications
 * showing now. A sheet takes the message and the builder then fills the screen. The message is held in memory only;
 * closing either one or leaving the page forgets it.
 */
@Composable
internal fun NewLayout(accounts: List<String>, currency: String, full: Boolean, onSave: (MessageLayout) -> Unit) {
    val state = viewModel<NewLayoutState>()
    DisposableEffect(state) {
        state.shown()
        onDispose { state.left() }
    }
    val close = {
        state.step = NewLayoutStep.CLOSED
        state.pasted = ""
    }
    val use = { text: String ->
        state.sample = text
        close()
    }
    TonalButton(
        onClick = { state.step = NewLayoutStep.PASTE },
        enabled = !full,
        shapes = ButtonDefaults.shapes(),
    ) { Text(stringResource(R.string.layout_new)) }

    if (state.step != NewLayoutStep.CLOSED) NewLayoutSheet(state, onPick = use, onDismiss = close)

    state.sample?.let { text ->
        LayoutBuilderDialog(
            sample = text,
            accounts = accounts,
            currency = currency,
            onDismiss = { state.sample = null },
            onSave = {
                onSave(it)
                state.sample = null
            },
        )
    }
}

/** Where the message comes from, and the message: a box to paste into, or the notifications showing now. */
@Composable
private fun NewLayoutSheet(state: NewLayoutState, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val pasting = state.step == NewLayoutStep.PASTE
    val tooLong = state.pasted.trim().length > MessageLayouts.MAX_TEMPLATE
    FormSheet(
        title = stringResource(R.string.layout_new),
        dirty = state.pasted.isNotEmpty(),
        onDismiss = onDismiss,
        confirm = {
            // A notification is picked from its list, so only a pasted message has a Next.
            if (pasting) {
                Button(
                    onClick = { onPick(state.pasted.trim()) },
                    enabled = state.pasted.isNotBlank() && !tooLong,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.layout_next)) }
            }
        },
    ) {
        if (NOTIFICATION_SAMPLES) {
            Column(Modifier.selectableGroup()) {
                SourceChoice(R.string.layout_from_text, pasting) { state.step = NewLayoutStep.PASTE }
                SourceChoice(R.string.layout_from_notification, !pasting) {
                    state.step = NewLayoutStep.NOTIFICATION
                }
            }
        }
        if (pasting) {
            OutlinedTextField(
                value = state.pasted,
                onValueChange = { state.pasted = it.take(MessageLayouts.MAX_MESSAGE) },
                label = { Text(stringResource(R.string.layout_message)) },
                isError = tooLong,
                supportingText = if (tooLong) {
                    { Text(stringResource(R.string.layout_message_too_long, MessageLayouts.MAX_TEMPLATE)) }
                } else {
                    null
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            NotificationSamples(onPick)
        }
    }
}

@Composable
private fun SourceChoice(label: Int, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = Measure.rowMinHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(Measure.gap))
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}
