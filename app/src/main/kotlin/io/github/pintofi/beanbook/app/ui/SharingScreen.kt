package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.sharing.ShareAccess
import io.github.pintofi.beanbook.app.sharing.SharingStatus
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Share on Wi-Fi: open this phone's Reports from a browser on another device.
 *
 * The risk is said before the control, every time, as a cleartext connection
 * requires: anyone on the network can reach the sign-in page, only someone with
 * the username and password gets past it, and the connection is not encrypted.
 *
 * Reads its state from the application rather than taking it as parameters, like the other
 * self-contained screens: threading more through `MainActivity` is what detekt's `LargeClass`
 * catches.
 */
@Composable
fun SharingScreen(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as BeancountApplication
    val sharing = app.sharingState
    val status by sharing.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var savedName by remember { mutableStateOf(sharing.settings.username) }
    var editing by remember { mutableStateOf(savedName == null) }
    var username by remember { mutableStateOf(savedName.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    // Read only at every Start: the choice is not remembered, so editing is something the person
    // chooses and confirms each time.
    var access by remember { mutableStateOf(ShareAccess.READ_ONLY) }
    var confirmEdit by remember { mutableStateOf(false) }
    val editEnded by sharing.editEnded.collectAsStateWithLifecycle()
    val start = { if (access == ShareAccess.CAN_EDIT) confirmEdit = true else sharing.start() }

    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
    FolioPage(modifier = Modifier.readableMeasureCentred()) {
        Text(
            "Open your Reports in a browser on another device on the same Wi-Fi, such as a " +
                "laptop. It shows the same pages as the Reports tab, to read and search. It is read " +
                "only unless you choose Can edit below.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Measure.tight),
        )
        // The risk before the control, every time.
        Notice(NoticeTone.ATTENTION) {
            Text(
                "Anyone on this network can reach the sign-in page. Only someone with the " +
                    "username and password gets past it. The connection is http://, which is " +
                    "not encrypted: someone watching the network could read the pages. Use it " +
                    "on a network you trust, such as your home Wi-Fi, and turn it off after.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        if (editEnded) {
            Notice(NoticeTone.ATTENTION) {
                Text(
                    "Reports restarted, so the share is read only again. Stop and start sharing to " +
                        "allow editing.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if ((status as? SharingStatus.On)?.access == ShareAccess.CAN_EDIT) {
            Notice(NoticeTone.ATTENTION) {
                Text(
                    "Editing is on. Changes from the other device are saved to this ledger. Editing " +
                        "ends when you stop sharing.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // While sharing, the address is the subject of the page: large, selectable, first.
        (status as? SharingStatus.On)?.let { current ->
            FolioHeading("Open this address on the other device")
            FolioGroup {
                item {
                    FolioBody {
                        SelectionContainer {
                            Text(
                                current.address,
                                style = LedgerType.figure.copy(
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                ),
                            )
                        }
                        StatusLine("Sharing. Stops when you tap Stop sharing, or from the notification.")
                    }
                }
            }
        }

        FolioHeading("Sign-in")
        FolioGroup {
            item {
                if (editing) {
                    FolioBody {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(stringResource(R.string.username)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        PasswordField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(R.string.password),
                            supportingText = "At least $MIN_PASSWORD characters. Kept on this phone only as a hash.",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                saving = true
                                val chars = password.toCharArray()
                                val name = username.trim()
                                password = ""
                                scope.launch {
                                    // PBKDF2 is slow on purpose; off the main thread.
                                    withContext(Dispatchers.Default) { sharing.settings.save(name, chars) }
                                    savedName = name
                                    saving = false
                                    editing = false
                                }
                            },
                            enabled = !saving && username.isNotBlank() && password.length >= MIN_PASSWORD,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (saving) "Saving…" else "Save sign-in") }
                        if (savedName != null) {
                            OutlinedButton(onClick = { editing = false; password = "" }) { Text(
                                stringResource(R.string.cancel),
                            ) }
                        }
                    }
                } else {
                    FolioRow(
                        title = "Signs in as $savedName",
                        detail = "The password is kept on this phone only as a hash.",
                        icon = Icons.Outlined.Key,
                    ) {
                        OutlinedButton(
                            onClick = {
                                sharing.stop()
                                editing = true
                            },
                            modifier = Modifier.semantics { contentDescription = "Change the username and password" },
                        ) { Text(stringResource(R.string.change)) }
                    }
                }
            }
        }

        if (status is SharingStatus.Off || status is SharingStatus.Failed) {
            FolioHeading("Access")
            FolioGroup {
                item {
                    AccessChoice(
                        selected = access == ShareAccess.READ_ONLY,
                        title = stringResource(R.string.read_only),
                        detail = "The other device can look and search. Nothing can be changed from it.",
                        onSelect = { access = ShareAccess.READ_ONLY },
                    )
                }
                item {
                    AccessChoice(
                        selected = access == ShareAccess.CAN_EDIT,
                        title = stringResource(R.string.can_edit),
                        detail = "The other device can also change your ledger in Fava's editor. " +
                            "Each change is saved the way the app saves, with Undo.",
                        onSelect = { access = ShareAccess.CAN_EDIT },
                    )
                }
            }
        }

        when (val current = status) {
            is SharingStatus.On -> OutlinedButton(
                onClick = { sharing.stop() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.stop_sharing)) }
            SharingStatus.Starting ->
                StatusLine("Starting to share…", modifier = Modifier.padding(horizontal = Measure.indent))
            is SharingStatus.Failed -> {
                Notice(NoticeTone.PROBLEM) { Text(current.reason, style = MaterialTheme.typography.bodyMedium) }
                Button(
                    onClick = { start() },
                    enabled = !editing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(stringResource(R.string.try_again)) }
            }
            SharingStatus.Off -> Button(
                onClick = { start() },
                enabled = !editing,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(top = 4.dp),
            ) { Text(stringResource(R.string.start_sharing)) }
        }
    }
    }
    if (confirmEdit) {
        AlertDialog(
            onDismissRequest = { confirmEdit = false },
            title = { Text(stringResource(R.string.allow_editing_from_another_device)) },
            text = {
                Text(
                    "Anyone signed in on the other device can change your ledger until you stop " +
                        "sharing. The connection is not encrypted, so someone watching this Wi-Fi " +
                        "could take over the signed-in browser and change your ledger, not only " +
                        "read it. Use this only on a network you trust, and stop sharing when you're done.",
                )
            },
            confirmButton = {
                Button(onClick = { confirmEdit = false; sharing.start(ShareAccess.CAN_EDIT) }) {
                    Text(stringResource(R.string.allow_editing))
                }
            },
            dismissButton = { OutlinedButton(onClick = { confirmEdit = false }) { Text(
                stringResource(R.string.cancel),
            ) } },
        )
    }
}

@Composable
private fun AccessChoice(selected: Boolean, title: String, detail: String, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = Measure.tight, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val MIN_PASSWORD = 8
