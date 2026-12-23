package io.github.pintofi.beanbook.app.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * A short buzz for a ledger write that landed or was refused, and a tick for a choice or a switch that
 * changed.
 *
 * It goes through Compose's haptic feedback, which asks the system and so follows the person's own touch-feedback
 * setting; the app has no switch of its own and needs no vibration permission. The outcome effects exist from
 * Android 11 (API 30) and the ticks from Android 14; older versions stay silent.
 */
class OutcomeHaptics(private val feedback: HapticFeedback, private val sdk: Int = Build.VERSION.SDK_INT) {

    /** Something the person asked for was done. */
    fun confirm() {
        if (sdk >= Build.VERSION_CODES.R) feedback.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    /** Something the person asked for was refused. */
    fun reject() {
        if (sdk >= Build.VERSION_CODES.R) feedback.performHapticFeedback(HapticFeedbackType.Reject)
    }

    /** Another choice in a row of choices. */
    fun choose() {
        if (sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    /** A switch turned [on] or off. */
    fun toggle(on: Boolean) {
        if (sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            feedback.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        }
    }
}

@Composable
fun rememberOutcomeHaptics(): OutcomeHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { OutcomeHaptics(feedback) }
}
