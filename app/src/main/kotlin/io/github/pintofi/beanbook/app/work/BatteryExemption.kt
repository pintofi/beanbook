package io.github.pintofi.beanbook.app.work

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import io.github.pintofi.beanbook.app.packages.UpdateChecker

/**
 * Whether Android may stop Beanbook's background work to save battery, and the system prompt that lifts that.
 *
 * Asked for in the Expert edition only, where installs run on their own: without it Android refuses the
 * "keep working" notice to a background job, so an install can be cut short. It is never required.
 */
object BatteryExemption {
    /** The Play edition does not ask: it installs nothing in the background. */
    val available: Boolean get() = UpdateChecker.AVAILABLE

    fun granted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Shows Android's own "Allow Beanbook to always run in the background?" prompt. */
    fun request(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
}
