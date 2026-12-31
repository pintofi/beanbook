package io.github.pintofi.beanbook.app.capture

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioRow
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import io.github.pintofi.beanbook.core.domain.NotificationAppRules
import io.github.pintofi.beanbook.core.domain.SmsSenderRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal const val NOTIFICATION_SAMPLES = true

private const val CONNECT_TRIES = 30
private const val CONNECT_STEP_MS = 100L

/** One thing showing now that a layout could be made from: whose it is and its text. */
private data class Sample(val packageName: String, val app: String, val text: String)

/**
 * The notifications of the chosen apps that are showing now, read when this opens and held nowhere else.
 * The text is what the reader itself tries layouts on, so a layout made from it fits the real notification.
 */
@Composable
internal fun NotificationSampleDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as BeancountApplication
    // Null until read. A null list afterwards means the listener is not connected.
    val read by produceState<Result<List<Sample>?>?>(null) {
        value = withContext(Dispatchers.IO) {
            // Android binds the listener a moment after the app starts or the switch is turned on. Off, it never does.
            val on = app.notificationAppStore.load().enabled
            var waited = 0
            while (on && NotificationReader.connected == null && waited++ < CONNECT_TRIES) delay(CONNECT_STEP_MS)
            runCatching { showing(app) }
        }
    }
    val icons = remember { mutableMapOf<String, ImageBitmap?>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.layout_from_notification)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val result = read ?: return@Column
                val samples = result.getOrNull()
                when {
                    samples == null -> Text(
                        stringResource(
                            if (app.notificationAppStore.load().enabled) {
                                R.string.layout_notifications_no_access
                            } else {
                                R.string.layout_notifications_off
                            },
                        ),
                    )
                    samples.isEmpty() -> Text(stringResource(R.string.layout_notifications_none))
                    else -> FolioGroup {
                        samples.forEach { sample ->
                            item {
                                // A layout cannot hold more than this, and a shortened one would not fit the message.
                                val fits = sample.text.length <= MessageLayouts.MAX_TEMPLATE
                                FolioRow(
                                    title = sample.app,
                                    detail = if (fits) {
                                        sample.text
                                    } else {
                                        stringResource(R.string.layout_message_too_long, MessageLayouts.MAX_TEMPLATE)
                                    },
                                    onClick = { if (fits) onPick(sample.text) },
                                    leading = { AppIcon(sample.packageName, icons) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TonalButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

/**
 * The one text a notification is listed with. A layout needs an amount, so one that has figures comes before one
 * without: the message alone, unless only its title carries them. A text too long for a layout is listed, to say so.
 */
internal fun offered(texts: List<String>): String? {
    val fits = texts.filter { it.length <= MessageLayouts.MAX_TEMPLATE }
    return fits.firstOrNull { text -> text.any(Char::isDigit) } ?: fits.firstOrNull() ?: texts.firstOrNull()
}

private fun showing(app: BeancountApplication): List<Sample>? {
    val listener = NotificationReader.connected ?: return null
    val chosen = app.notificationAppStore.load()
    val packages = app.packageManager
    return listener.activeNotifications.orEmpty()
        // The app is checked before any of its notification's text is opened, as the reader does.
        .filter { NotificationAppRules.allows(chosen, it.packageName, app.packageName) }
        .sortedByDescending { it.postTime }
        .mapNotNull { posted ->
            val label = runCatching {
                packages.getApplicationLabel(packages.getApplicationInfo(posted.packageName, 0)).toString()
            }.getOrDefault(posted.packageName)
            offered(NotificationReader.texts(posted.notification))?.let { Sample(posted.packageName, label, it) }
        }
        .distinct()
}
