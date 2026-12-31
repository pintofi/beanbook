package io.github.pintofi.beanbook.app.capture

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioHeading
import io.github.pintofi.beanbook.app.ui.FolioNote
import io.github.pintofi.beanbook.app.ui.FolioSwitchRow
import io.github.pintofi.beanbook.app.ui.MessageBox
import io.github.pintofi.beanbook.app.ui.NoticeKind
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.NotificationAppRules
import io.github.pintofi.beanbook.core.domain.NotificationApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    var consent by rememberSaveable { mutableStateOf(false) }
    var checked by remember { mutableIntStateOf(0) }
    val installed by produceState(emptyList<LaunchableApp>()) {
        value = withContext(Dispatchers.IO) { launchableApps(context) }
    }
    // Asked of Android itself: the settings string lags behind when switching off has dropped the access.
    val access = remember(checked) {
        context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(context, NotificationReader::class.java))
    }
    LifecycleResumeEffect(Unit) {
        checked += 1
        onPauseOrDispose { }
    }

    fun change(next: NotificationApps) {
        app.notificationAppStore.save(next)
        rules = next
        NotificationReader.setEnabled(context, next.enabled)
        checked += 1
    }

    if (consent) {
        CaptureConsent(
            R.string.apps_consent_title,
            R.string.apps_consent_body,
            R.string.apps_consent_note,
            onTurnOn = {
                consent = false
                change(rules.copy(enabled = true))
                openNotificationAccess(context)
            },
            onNotNow = { consent = false },
        )
    }
    FolioHeading(stringResource(R.string.apps_heading))
    FolioNote(stringResource(R.string.apps_note))
    FolioGroup {
        item {
            FolioSwitchRow(
                title = stringResource(R.string.apps_switch),
                checked = rules.enabled,
                onCheckedChange = { on ->
                    if (on && !access) consent = true else change(rules.copy(enabled = on))
                },
            )
        }
    }
    TonalButton(
        // A full list still opens: the picker is the only place an app is unticked.
        enabled = installed.isNotEmpty(),
        onClick = { picking = true },
    ) { Text(stringResource(R.string.apps_choose)) }
    if (rules.packages.size >= NotificationAppRules.MAX_APPS) {
        FolioNote(stringResource(R.string.apps_full, NotificationAppRules.MAX_APPS))
    }
    if (rules.enabled && !access) {
        MessageBox(stringResource(R.string.apps_access), kind = NoticeKind.ERROR)
        Row(horizontalArrangement = Arrangement.spacedBy(Measure.snug)) {
            TonalButton(onClick = { openNotificationAccess(context) }) {
                Text(stringResource(R.string.apps_access_open))
            }
            TonalButton(onClick = { openAppInfo(context) }) { Text(stringResource(R.string.capture_app_info)) }
        }
    }
    // After the phone turns the list of apps takes a moment; the page waits for it.
    if (picking && installed.isNotEmpty()) {
        // An app since uninstalled has no row to untick, so it must not hold one of the places.
        val present = rules.packages.filter { pkg -> installed.any { it.packageName == pkg } }
        AppPicker(
            installed,
            present,
            onSave = {
                picking = false
                change(rules.copy(packages = it))
            },
            onDismiss = { picking = false },
        )
    }
}

/** Opens the page where Notification access is allowed: Beanbook's own switch when Android has one. */
private fun openNotificationAccess(context: Context) {
    val own = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
        ComponentName(context, NotificationReader::class.java).flattenToString(),
    )
    runCatching { context.startActivity(own) }.onFailure {
        orLog("open notification access") { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    }
}
