package io.github.pintofi.beanbook.app.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.ui.FolioBody
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioHeading
import io.github.pintofi.beanbook.app.ui.FolioNote
import io.github.pintofi.beanbook.app.ui.FolioSwitchRow
import io.github.pintofi.beanbook.app.ui.MessageBox
import io.github.pintofi.beanbook.app.ui.NoticeKind
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.OutlinedTextField
import io.github.pintofi.beanbook.core.domain.SmsSenderRules
import io.github.pintofi.beanbook.core.domain.SmsSenders

/** Expert only: the switch, the permission and the list of senders whose texts are read. */
@Composable
internal fun TextSendersSection() {
    val context = LocalContext.current
    val app = context.applicationContext as BeancountApplication
    var rules by remember { mutableStateOf(app.smsSenderStore.load()) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var waiting by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }

    fun change(next: SmsSenders) {
        app.smsSenderStore.save(next)
        rules = next
        SmsReceiver.setEnabled(context, next.enabled)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        waiting = !granted
        change(rules.copy(enabled = granted))
    }
    LifecycleResumeEffect(Unit) {
        resumed += 1
        onPauseOrDispose { }
    }
    val hasPermission = remember(resumed) {
        context.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
    }
    // Android may refuse until restricted settings are allowed; when the person comes back with texts allowed,
    // finish what they asked for instead of making them tap again.
    LaunchedEffect(hasPermission) {
        if (waiting && hasPermission) {
            waiting = false
            change(rules.copy(enabled = true))
        }
    }

    if (consent) {
        CaptureConsent(
            R.string.texts_consent_title,
            R.string.texts_consent_body,
            R.string.texts_consent_note,
            onTurnOn = {
                consent = false
                ask.launch(Manifest.permission.RECEIVE_SMS)
            },
            onNotNow = { consent = false },
        )
    }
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
                        else -> consent = true
                    }
                },
            )
        }
        if (waiting && !hasPermission) {
            item {
                FolioBody {
                    MessageBox(stringResource(R.string.texts_refused), kind = NoticeKind.ERROR)
                    TonalButton(onClick = { openAppInfo(context) }) {
                        Text(stringResource(R.string.capture_app_info))
                    }
                }
            }
        }
        rules.senders.forEach { sender ->
            item {
                FolioBody {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sender, modifier = Modifier.weight(1f))
                        val remove = stringResource(R.string.texts_sender_remove, sender)
                        TonalButton(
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
                    placeholder = { Text(stringResource(R.string.texts_sender_hint)) },
                    isError = invalid,
                    supportingText = if (invalid) {
                        { Text(stringResource(R.string.texts_sender_invalid)) }
                    } else if (rules.senders.size >= SmsSenderRules.MAX_SENDERS) {
                        { Text(stringResource(R.string.texts_sender_full, SmsSenderRules.MAX_SENDERS)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TonalButton(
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
    NotificationAppsSection()
}

/** Opens this app's page in Android's settings, where Allow restricted settings and Permissions are. */
internal fun openAppInfo(context: Context) {
    orLog("open app settings") {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
    }
}
