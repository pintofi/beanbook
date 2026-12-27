package io.github.pintofi.beanbook.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.Motion

/*
 * The destinations of the bar, side by side. One number places a pair of them: 0 shows the one to the left, 1
 * the one to the right. Going right runs it up; going left, by a tap, the Back key or a finger, runs the same
 * number down, so each is the other in reverse.
 */

/** One change of destination and how far along it is, 1 once [to] is all there is. */
private class Turn<T>(val from: T, val to: T, start: Float) {
    val run = Animatable(start)
}

private class Turns<T>(var now: Turn<T>) {
    /** What the finger was last drawing towards, so that arriving there does not play the move again. */
    var drawn: T? = null
}

/**
 * [target], moving from the destination before it, or under the Back gesture towards [back]. [forward] says
 * whether the second of two lies to the right of the first; null where nothing should move.
 */
@Composable
internal fun <T : Any> TabPages(
    drag: BackDrag,
    back: Back<T>?,
    target: T,
    forward: (from: T, to: T) -> Boolean?,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val motion = LocalMotionEnabled.current
    val turns = remember { Turns(Turn(target, target, 1f)) }
    if (turns.now.to != target) {
        val from = turns.now.to
        val still = turns.drawn == target || !motion || forward(from, target) == null
        turns.now = Turn(from, target, if (still) 1f else 0f)
        turns.drawn = null
    }
    val turn = turns.now
    LaunchedEffect(turn) { turn.run.animateTo(1f, tween(Motion.STANDARD_MS, easing = Motion.standardEasing)) }
    val under = back?.to?.takeIf { drag.showing && it != target && forward(target, it) != null }
    if (under != null) turns.drawn = under else if (!drag.showing) turns.drawn = null
    // The two pages on screen, and how far from the first to the second: the finger's say, or the clock's.
    val first = if (under != null) target else turn.from
    val second = under ?: target
    val moving by remember(turn, under) {
        derivedStateOf { first != second && (under != null || turn.run.value < 1f) }
    }
    Box(modifier) {
        val right = if (first != second) forward(first, second) else null
        val shown = if (moving && right != null) {
            if (right) listOf(first, second) else listOf(second, first)
        } else {
            listOf(target)
        }
        shown.forEachIndexed { index, page ->
            key(page) {
                val behind = page != target
                CompositionLocalProvider(LocalPeeked provides (behind || LocalPeeked.current)) {
                    val placed = if (shown.size < 2) {
                        Modifier
                    } else {
                        Modifier.graphicsLayer {
                            val part = if (under != null) drag() else turn.run.value
                            val at = if (right == true) part else 1f - part
                            if (index == 0) {
                                alpha = 1f - (at / LEFT_GONE_BY).coerceIn(0f, 1f)
                                translationX = -TRAVEL * size.width * at
                            } else {
                                alpha = at.coerceIn(0f, 1f)
                                translationX = TRAVEL * size.width * (1f - at)
                            }
                        }
                    }
                    Box(placed.then(if (behind) Modifier.clearAndSetSemantics {} else Modifier)) { content(page) }
                }
            }
        }
    }
}

/** How far of its width a destination slides, and by when the one on the left has faded. */
private const val TRAVEL = 0.06f
private const val LEFT_GONE_BY = 0.6f
