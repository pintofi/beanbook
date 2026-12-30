package io.github.pintofi.beanbook.app.capture

import androidx.compose.runtime.Composable

/** The Play edition reads no notifications, so a layout there starts from pasted text only. */
internal const val NOTIFICATION_SAMPLES = false

@Composable
@Suppress("EmptyFunctionBlock", "UnusedParameter")
internal fun NotificationSampleDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
}
