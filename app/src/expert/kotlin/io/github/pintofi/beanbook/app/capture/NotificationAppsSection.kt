package io.github.pintofi.beanbook.app.capture

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.FolioBody
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioHeading
import io.github.pintofi.beanbook.app.ui.FolioNote
import io.github.pintofi.beanbook.app.ui.FolioSwitchRow
import io.github.pintofi.beanbook.app.ui.MessageBox
import io.github.pintofi.beanbook.app.ui.NoticeKind
import io.github.pintofi.beanbook.core.domain.NotificationAppRules
import io.github.pintofi.beanbook.core.domain.NotificationApps

/** An installed app with a launcher icon: what the person picks from. */
internal data class LaunchableApp(val packageName: String, val label: String)

internal fun launchableApps(context: Context): List<LaunchableApp> {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val pm = context.packageManager
    return pm.queryIntentActivities(launcher, 0)
        .map { LaunchableApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

/** Expert only: the switch and the list of apps whose notifications are read. */
@Composable
internal fun NotificationAppsSection() {
    val context = LocalContext.current
    val app = context.applicationContext as BeancountApplication
    var rules by remember { mutableStateOf(app.notificationAppStore.load()) }
    var picking by remember { mutableStateOf(false) }
    var checked by remember { mutableIntStateOf(0) }
    val installed = remember { launchableApps(context) }
    val access = remember(checked) {
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    }
    LifecycleResumeEffect(Unit) {
        checked += 1
        onPauseOrDispose { }
    }

    fun change(next: NotificationApps) {
        app.notificationAppStore.save(next)
        rules = next
        NotificationReader.setEnabled(context, next.enabled)
    }

    FolioHeading(stringResource(R.string.apps_heading))
    FolioNote(stringResource(R.string.apps_note))
    FolioGroup {
        item {
            FolioSwitchRow(
                title = stringResource(R.string.apps_switch),
                checked = rules.enabled,
                onCheckedChange = { on ->
                    change(rules.copy(enabled = on))
                    if (on && !access) context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
            )
        }
        rules.packages.forEach { pkg ->
            item {
                val label = installed.firstOrNull { it.packageName == pkg }?.label ?: pkg
                AppRow(label) { change(rules.copy(packages = rules.packages - pkg)) }
            }
        }
        item {
            FolioBody {
                OutlinedButton(
                    enabled = rules.packages.size < NotificationAppRules.MAX_APPS,
                    onClick = { picking = true },
                ) { Text(stringResource(R.string.apps_choose)) }
                if (rules.packages.size >= NotificationAppRules.MAX_APPS) {
                    Text(stringResource(R.string.apps_full, NotificationAppRules.MAX_APPS))
                }
            }
        }
    }
    if (rules.enabled && !access) MessageBox(stringResource(R.string.apps_access), kind = NoticeKind.ERROR)
    if (picking) {
        AppPicker(installed, rules.packages, onDone = { picking = false }) { change(rules.copy(packages = it)) }
    }
}

@Composable
private fun AppRow(label: String, onRemove: () -> Unit) {
    FolioBody {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            val remove = stringResource(R.string.apps_remove, label)
            OutlinedButton(onClick = onRemove, modifier = Modifier.semantics { contentDescription = remove }) {
                Text(stringResource(R.string.share_rule_delete))
            }
        }
    }
}

@Composable
private fun AppPicker(
    apps: List<LaunchableApp>,
    chosen: List<String>,
    onDone: () -> Unit,
    onChange: (List<String>) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val shown = apps.filter { search.isBlank() || it.label.contains(search.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDone,
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.apps_done)) } },
        title = { Text(stringResource(R.string.apps_choose)) },
        text = {
            androidx.compose.foundation.layout.Column {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(stringResource(R.string.apps_search)) },
                    singleLine = true,
                )
                LazyColumn {
                    items(shown, key = { it.packageName }) { app ->
                        val on = app.packageName in chosen
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.toggleable(value = on, role = Role.Checkbox) { add ->
                                val full = chosen.size >= NotificationAppRules.MAX_APPS
                                if (!add) onChange(chosen - app.packageName)
                                else if (!full) onChange(chosen + app.packageName)
                            },
                        ) {
                            Checkbox(checked = on, onCheckedChange = null)
                            Text(app.label)
                        }
                    }
                }
            }
        },
    )
}
