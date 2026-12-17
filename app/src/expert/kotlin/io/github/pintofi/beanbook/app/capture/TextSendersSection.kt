package io.github.pintofi.beanbook.app.capture

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.FolioBody
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioHeading
import io.github.pintofi.beanbook.app.ui.FolioNote
import io.github.pintofi.beanbook.app.ui.FolioSwitchRow
import io.github.pintofi.beanbook.app.ui.MessageBox
import io.github.pintofi.beanbook.app.ui.NoticeKind
import io.github.pintofi.beanbook.core.domain.SmsSenderRules
import io.github.pintofi.beanbook.core.domain.SmsSenders

/** Expert only: the switch, the permission and the list of senders whose texts are read. */
@Composable
internal fun TextSendersSection() {
    val context = LocalContext.current
    val app = context.applicationContext as BeancountApplication
    var rules by remember { mutableStateOf(app.smsSenderStore.load()) }
    var refused by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }

    fun change(next: SmsSenders) {
        app.smsSenderStore.save(next)
        rules = next
        SmsReceiver.setEnabled(context, next.enabled)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        change(rules.copy(enabled = granted))
    }
    val hasPermission = context.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

    FolioHeading(stringResource(R.string.texts_heading))
    FolioNote(stringResource(R.string.texts_note))
    FolioGroup {
        item {
            FolioSwitchRow(
                title = stringResource(R.string.texts_switch),
                checked = rules.enabled && hasPermission,
                onCheckedChange = { on ->
                    when {
                        !on -> change(rules.copy(enabled = false))
                        hasPermission -> change(rules.copy(enabled = true))
                        else -> ask.launch(Manifest.permission.RECEIVE_SMS)
                    }
                },
            )
        }
        rules.senders.forEach { sender ->
            item {
                FolioBody {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sender, modifier = Modifier.weight(1f))
                        val remove = stringResource(R.string.texts_sender_remove, sender)
                        OutlinedButton(
                            onClick = { change(rules.copy(senders = rules.senders - sender)) },
                            modifier = Modifier.semantics { contentDescription = remove },
                        ) { Text(stringResource(R.string.share_rule_delete)) }
                    }
                }
            }
        }
        item {
            FolioBody {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it; invalid = false },
                    label = { Text(stringResource(R.string.texts_sender_label)) },
                    isError = invalid,
                    supportingText = if (invalid) {
                        { Text(stringResource(R.string.texts_sender_invalid)) }
                    } else if (rules.senders.size >= SmsSenderRules.MAX_SENDERS) {
                        { Text(stringResource(R.string.texts_sender_full, SmsSenderRules.MAX_SENDERS)) }
                    } else {
                        null
                    },
                    singleLine = true,
                )
                OutlinedButton(
                    enabled = rules.senders.size < SmsSenderRules.MAX_SENDERS,
                    onClick = {
                        val name = SmsSenderRules.clean(typed)
                        if (name == null) {
                            invalid = true
                        } else {
                            change(rules.copy(senders = (rules.senders + name).distinctBy { it.lowercase() }))
                            typed = ""
                        }
                    },
                ) { Text(stringResource(R.string.texts_sender_add)) }
            }
        }
    }
    if (refused && !hasPermission) MessageBox(stringResource(R.string.texts_refused), kind = NoticeKind.ERROR)
    NotificationAppsSection()
}
