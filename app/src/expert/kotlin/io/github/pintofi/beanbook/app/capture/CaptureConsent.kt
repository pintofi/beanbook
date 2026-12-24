package io.github.pintofi.beanbook.app.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.theme.Measure

/**
 * What a capture switch does, said in the app right before Android's own request: what is read, what is kept and
 * how to stop, with a choice to go on or not. The request is made only from [onTurnOn].
 */
@Composable
internal fun CaptureConsent(title: Int, body: Int, note: Int, onTurnOn: () -> Unit, onNotNow: () -> Unit) {
    AlertDialog(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onNotNow,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { Button(onClick = onTurnOn, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.consent_turn_on)) } },
        dismissButton = { TonalButton(onClick = onNotNow) { Text(stringResource(R.string.consent_not_now)) } },
    )
}
