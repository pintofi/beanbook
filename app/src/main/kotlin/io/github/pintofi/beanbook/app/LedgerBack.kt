package io.github.pintofi.beanbook.app

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import kotlinx.coroutines.flow.collectLatest

/**
 * The shell's Back, with the predictive gesture: [onBack] runs only when the gesture is completed, never
 * when it is cancelled. Returns how far the finger has drawn it, for [backPreview]; that stays at zero
 * without [preview] or with animation off.
 */
@Composable
internal fun ledgerBack(enabled: Boolean, preview: Boolean, onBack: () -> Unit): () -> Float {
    val motion = LocalMotionEnabled.current
    val shows by rememberUpdatedState(preview && motion)
    val commit by rememberUpdatedState(onBack)
    // Read only in effects and the draw phase, so a moving finger does not recompose the shell.
    val drawn = remember { mutableFloatStateOf(0f) }
    val eased = remember { Animatable(0f) }
    LaunchedEffect(motion) {
        snapshotFlow { drawn.floatValue }.collectLatest {
            if (motion) eased.animateTo(it, MotionRole.local()) else eased.snapTo(it)
        }
    }
    PredictiveBackHandler(enabled) { events ->
        try {
            // A cancelled gesture throws out of here, past the commit.
            events.collect { if (shows) drawn.floatValue = it.progress }
            commit()
        } finally {
            drawn.floatValue = 0f
        }
    }
    return remember { { eased.value } }
}

/** The page drawing back and rounding its corners under a Back gesture. */
internal fun Modifier.backPreview(progress: () -> Float): Modifier = graphicsLayer {
    val drawn = progress()
    if (drawn > 0f) {
        scaleX = 1f - BACK_SHRINK * drawn
        scaleY = scaleX
        shape = RoundedCornerShape(BACK_CORNER_DP.dp * drawn)
        clip = true
    }
}

private const val BACK_SHRINK = 0.08f
private const val BACK_CORNER_DP = 28
