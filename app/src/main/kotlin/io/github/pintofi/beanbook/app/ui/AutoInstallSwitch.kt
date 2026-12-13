package io.github.pintofi.beanbook.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.R

/**
 * A switch for installing updates by themselves. Turning it off is one tap; turning it on asks first, because
 * code then arrives without being seen. [confirmText] says so in the words of what is being installed.
 */
@Composable
fun AutoInstallSwitch(
    title: String,
    detail: String,
    confirmText: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    var asking by remember { mutableStateOf(false) }
    FolioGroup {
        item {
            FolioSwitchRow(
                title = title,
                detail = detail,
                checked = checked,
                onCheckedChange = { if (it) asking = true else onChange(false) },
                describe = "$title. $detail",
            )
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.auto_install_confirm_title)) },
            text = { Text(confirmText) },
            confirmButton = {
                Button(onClick = { asking = false; onChange(true) }) { Text(stringResource(R.string.turn_on)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
