package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.work.BatteryExemption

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
    val haptics = rememberOutcomeHaptics()
    val context = androidx.compose.ui.platform.LocalContext.current
    val askBattery = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { }
    val needsBattery = BatteryExemption.available && !BatteryExemption.granted(context)
    FolioGroup {
        item {
            FolioSwitchRow(
                title = title,
                detail = detail,
                checked = checked,
                onCheckedChange = { if (it) asking = true else onChange(false) },
                describe = "$title. $detail",
                // Turning it on only asks; the tick is for Turn on.
                tick = { !it },
            )
        }
    }
    if (asking) {
        AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.auto_install_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(confirmText)
                    if (needsBattery) Text(stringResource(R.string.auto_install_battery_note))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        asking = false
                        haptics.toggle(true)
                        onChange(true)
                        // Only after Turn on, and only where Android may still ask; a refusal changes nothing.
                        if (needsBattery) {
                            orLog("ask about battery use") {
                                askBattery.launch(BatteryExemption.request(context))
                            }
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.turn_on)) }
            },
            dismissButton = {
                TonalButton(
                    onClick = { asking = false },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
