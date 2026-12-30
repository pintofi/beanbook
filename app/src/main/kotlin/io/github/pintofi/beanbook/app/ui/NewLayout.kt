package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.capture.NOTIFICATION_SAMPLES
import io.github.pintofi.beanbook.app.capture.NotificationSampleDialog
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts

private enum class NewLayoutStep { CLOSED, CHOOSE, PASTE, NOTIFICATION }

/**
 * A layout from a message the person has: pasted, or in the Expert edition picked from the notifications
 * showing now. The message is held in memory only, so closing the page forgets it.
 */
@Composable
internal fun NewLayout(accounts: List<String>, currency: String, full: Boolean, onSave: (MessageLayout) -> Unit) {
    var step by remember { mutableStateOf(NewLayoutStep.CLOSED) }
    var sample by remember { mutableStateOf<String?>(null) }
    val close = { step = NewLayoutStep.CLOSED }
    val use = { text: String ->
        sample = text
        close()
    }
    TonalButton(
        onClick = { step = if (NOTIFICATION_SAMPLES) NewLayoutStep.CHOOSE else NewLayoutStep.PASTE },
        enabled = !full,
        shapes = ButtonDefaults.shapes(),
    ) { Text(stringResource(R.string.layout_new)) }

    when (step) {
        NewLayoutStep.CLOSED -> Unit
        NewLayoutStep.CHOOSE -> AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.layout_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalButton(
                        onClick = { step = NewLayoutStep.PASTE },
                        modifier = Modifier.fillMaxWidth(),
                        shapes = ButtonDefaults.shapes(),
                    ) { IconLabel(Icons.Outlined.ContentPaste, stringResource(R.string.layout_from_text)) }
                    TonalButton(
                        onClick = { step = NewLayoutStep.NOTIFICATION },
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
        NewLayoutStep.PASTE -> PasteMessage(onPick = use, onDismiss = close)
        NewLayoutStep.NOTIFICATION -> NotificationSampleDialog(onPick = use, onDismiss = close)
    }

    sample?.let { text ->
        LayoutBuilderDialog(
            sample = text,
            accounts = accounts,
            currency = currency,
            onDismiss = { sample = null },
            onSave = {
                onSave(it)
                sample = null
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
private fun PasteMessage(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val tooLong = text.trim().length > MessageLayouts.MAX_TEMPLATE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.layout_from_text)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(MessageLayouts.MAX_MESSAGE) },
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
