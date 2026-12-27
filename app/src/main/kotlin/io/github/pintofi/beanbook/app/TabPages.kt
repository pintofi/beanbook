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
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.pintofi.beanbook.app.ui.Move
import io.github.pintofi.beanbook.app.ui.MotionAxis
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.Motion

/*
 * The destinations of the bar, side by side, and on a wide window More's sections under More. One number
 * places a pair of them: 0 shows the nearer one, 1 the further. Going further runs it up; coming back, by a
 * tap, the Back key or a finger, runs the same number down, so each is the other in reverse.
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
 * [target], moving from the destination before it, or under the Back gesture towards [back]. [step] says how
 * one destination lies from another; [MotionAxis.INSTANT] where nothing should move.
 */
@Composable
internal fun <T : Any> TabPages(
    drag: BackDrag,
    back: Back<T>?,
    target: T,
    step: (from: T, to: T) -> Move,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val motion = LocalMotionEnabled.current
    val moves = { from: T, to: T -> step(from, to).axis != MotionAxis.INSTANT }
    val turns = remember { Turns(Turn(target, target, 1f)) }
    if (turns.now.to != target) {
        val from = turns.now.to
        val still = turns.drawn == target || !motion || !moves(from, target)
        turns.now = Turn(from, target, if (still) 1f else 0f)
        turns.drawn = null
    }
    val turn = turns.now
    LaunchedEffect(turn) { turn.run.animateTo(1f, tween(Motion.STANDARD_MS, easing = Motion.mirrored)) }
    val under = back?.to?.takeIf { drag.showing && it != target && moves(target, it) }
    if (under != null) turns.drawn = under else if (!drag.showing) turns.drawn = null
    // The two pages on screen, and how far from the first to the second: the finger's say, or the clock's.
    val first = if (under != null) target else turn.from
    val second = under ?: target
    val moving by remember(turn, under) {
        derivedStateOf { first != second && (under != null || turn.run.value < 1f) }
    }
    Box(modifier) {
        val move = if (moving) step(first, second) else null
        val onward = move == null || move.direction >= 0
        val shown = when {
            move == null -> listOf(target)
            onward -> listOf(first, second)
            else -> listOf(second, first)
        }
        shown.forEachIndexed { index, page ->
            key(page) {
                val behind = page != target
                CompositionLocalProvider(LocalPeeked provides (behind || LocalPeeked.current)) {
                    val placed = if (move == null) {
                        Modifier
                    } else {
                        Modifier.graphicsLayer {
                            val part = if (under != null) drag() else turn.run.value
                            place(move.axis, further = index == 1, at = if (onward) part else 1f - part)
                        }
                    }
                    Box(placed.then(if (behind) Modifier.clearAndSetSemantics {} else Modifier)) { content(page) }
                }
            }
        }
    }
}

/** One of the pair, [at] of the way from the nearer page to the further. */
private fun GraphicsLayerScope.place(axis: MotionAxis, further: Boolean, at: Float) {
    // Two sections in the same place take turns, or their text would sit on top of each other.
    val gone = if (axis == MotionAxis.NONE) HALF else NEARER_GONE_BY
    val here = if (axis == MotionAxis.NONE) HALF else 0f
    alpha = if (further) ((at - here) / (1f - here)).coerceIn(0f, 1f) else 1f - (at / gone).coerceIn(0f, 1f)
    val off = if (further) 1f - at else -at
    when (axis) {
        MotionAxis.PEER -> translationX = TRAVEL * size.width * off
        MotionAxis.HIERARCHY -> {
            translationY = RISE * size.height * off
            scaleX = if (further) 1f - SHRINK * (1f - at) else 1f + GROW * at
            scaleY = scaleX
        }
        else -> Unit
    }
}

/** How far of its width or height a destination slides, and by when the nearer one has faded. */
private const val TRAVEL = 0.06f
private const val RISE = 0.04f
private const val SHRINK = 0.02f
private const val GROW = 0.01f
private const val NEARER_GONE_BY = 0.6f
private const val HALF = 0.5f
