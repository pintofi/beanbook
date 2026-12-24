package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.Measure

/**
 * The progress bar for every wait: Material's Expressive wavy bar, or with [wavy] off the flat
 * rule along the foot of a status banner.
 *
 * **Honours reduce-motion.** A wave is a loop, and Material's runs whatever the system says. With
 * motion off an indeterminate wait draws a still, flat rule -- a third of the track -- and still
 * reports indeterminate progress to accessibility services, and a [progress] value is drawn
 * without the wave.
 */
@Composable
fun LedgerProgressRule(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    colour: Color = BeancountTheme.ledger.rule,
    wavy: Boolean = true,
) {
    // Darker than Material's track, which vanishes on the status banner's own tint.
    val track = MaterialTheme.colorScheme.outlineVariant
    val bar = modifier.fillMaxWidth()
    val motion = LocalMotionEnabled.current
    when {
        progress != null -> LinearWavyProgressIndicator(
            progress = progress,
            modifier = bar,
            color = colour,
            trackColor = track,
            amplitude = { if (motion) 1f else 0f },
        )
        motion && wavy -> LinearWavyProgressIndicator(modifier = bar, color = colour, trackColor = track)
        motion -> LinearProgressIndicator(
            modifier = bar.height(Measure.rule),
            color = colour,
            trackColor = track,
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
        )
        else -> Box(
            bar.height(Measure.rule).progressSemantics().background(track),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(STILL_FRACTION)
                    .fillMaxHeight()
                    .background(colour),
            )
        }
    }
}

/** How much of the track the still rule fills: enough to read as "under way", not as "done". */
private const val STILL_FRACTION = 0.33f
