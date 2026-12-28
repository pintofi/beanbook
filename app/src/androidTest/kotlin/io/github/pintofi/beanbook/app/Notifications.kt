package io.github.pintofi.beanbook.app

import android.Manifest
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry

/** A fresh install on Android 13 and later may not post notifications until this is granted. */
fun grantNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS,
    )
}
