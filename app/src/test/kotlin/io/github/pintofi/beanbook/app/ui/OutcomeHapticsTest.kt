package io.github.pintofi.beanbook.app.ui

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Test

/** The two outcome buzzes, and that Android 10 gets none. */
class OutcomeHapticsTest {

    private class Recording : HapticFeedback {
        val seen = mutableListOf<HapticFeedbackType>()
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            seen += hapticFeedbackType
        }
    }

    @Test fun `confirm and reject buzz from Android 11`() {
        val feedback = Recording()
        val haptics = OutcomeHaptics(feedback, sdk = 30)

        haptics.confirm()
        haptics.reject()

        assertEquals(listOf(HapticFeedbackType.Confirm, HapticFeedbackType.Reject), feedback.seen)
    }

    @Test fun `Android 10 gets nothing`() {
        val feedback = Recording()
        val haptics = OutcomeHaptics(feedback, sdk = 29)

        haptics.confirm()
        haptics.reject()

        assertEquals(emptyList<HapticFeedbackType>(), feedback.seen)
    }
}
