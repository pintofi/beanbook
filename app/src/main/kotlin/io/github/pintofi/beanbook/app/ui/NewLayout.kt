package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.capture.NOTIFICATION_SAMPLES
import io.github.pintofi.beanbook.app.capture.NotificationSampleDialog
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class NewLayoutStep { CLOSED, CHOOSE, PASTE, NOTIFICATION }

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
 * showing now. The message is held in memory only; closing the dialog or leaving the page forgets it.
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
        onClick = { state.step = if (NOTIFICATION_SAMPLES) NewLayoutStep.CHOOSE else NewLayoutStep.PASTE },
        enabled = !full,
        shapes = ButtonDefaults.shapes(),
    ) { Text(stringResource(R.string.layout_new)) }

    when (state.step) {
        NewLayoutStep.CLOSED -> Unit
        NewLayoutStep.CHOOSE -> AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.layout_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalButton(
                        onClick = { state.step = NewLayoutStep.PASTE },
                        modifier = Modifier.fillMaxWidth(),
                        shapes = ButtonDefaults.shapes(),
                    ) { IconLabel(Icons.Outlined.ContentPaste, stringResource(R.string.layout_from_text)) }
                    TonalButton(
                        onClick = { state.step = NewLayoutStep.NOTIFICATION },
                        modifier = Modifier.fillMaxWidth(),
                        shapes = ButtonDefaults.shapes(),
                    ) { IconLabel(Icons.Outlined.Notifications, stringResource(R.string.layout_from_notification)) }
                }
            },
            confirmButton = {},
            dismissButton = {
                TonalButton(onClick = close, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel)) }
            },
        )
        NewLayoutStep.PASTE -> PasteMessage(state.pasted, { state.pasted = it }, onPick = use, onDismiss = close)
        NewLayoutStep.NOTIFICATION -> NotificationSampleDialog(onPick = use, onDismiss = close)
    }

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

@Composable
private fun IconLabel(icon: ImageVector, label: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label)
}

@Composable
private fun PasteMessage(text: String, onText: (String) -> Unit, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val tooLong = text.trim().length > MessageLayouts.MAX_TEMPLATE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.layout_from_text)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { onText(it.take(MessageLayouts.MAX_MESSAGE)) },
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
        },
        confirmButton = {
            Button(
                onClick = { onPick(text.trim()) },
                enabled = text.isNotBlank() && !tooLong,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.layout_next)) }
        },
        dismissButton = {
            TonalButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
