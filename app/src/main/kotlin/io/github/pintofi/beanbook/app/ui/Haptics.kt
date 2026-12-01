package io.github.pintofi.beanbook.app.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * A short buzz for the two outcomes a person looks away from: a ledger write that landed, and one that was
 * refused.
 *
 * It goes through Compose's haptic feedback, which asks the system and so follows the person's own touch-feedback
 * setting; the app has no switch of its own and needs no vibration permission. The two effects exist from
 * Android 11 (API 30); on Android 10 nothing happens.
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
}

@Composable
fun rememberOutcomeHaptics(): OutcomeHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { OutcomeHaptics(feedback) }
}
