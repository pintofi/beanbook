package io.github.pintofi.beanbook.app

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.unveilIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.pintofi.beanbook.app.ui.LedgerContent
import io.github.pintofi.beanbook.app.ui.Move
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.app.ui.transformFor
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/*
 * The predictive gesture: while it is drawn back, the page Back would show is drawn beneath the one being
 * left. A page whose container animates uses [BackContent]; one swapped by a plain `when` uses [BackLayers];
 * one laid over a page that is already there needs only [backPreview].
 */

/** True while a page is only being shown beneath another under the gesture: it must not act. */
internal val LocalPeeked = compositionLocalOf { false }

/** True from the finger going down until a [BackContent] page has settled, after release too. */
internal val LocalBackByHand = compositionLocalOf { false }

/** The drag shared by the pages of one [BackLayers], for those that handle Back themselves. */
internal val LocalBackDrag = compositionLocalOf<BackDrag?> { null }

/** How far a Back gesture has drawn a page: 0 at rest. */
@Stable
internal class BackDrag : () -> Float {
    val drawn = Animatable(0f)

    /** Which way the page slides: 1 for a swipe from the left edge, -1 from the right. */
    var toward = 1f

    /** The finger is on it. */
    var held by mutableStateOf(false)

    /** Stays true while a cancelled gesture springs back. */
    val showing by derivedStateOf { held || drawn.value > 0f }

    override fun invoke(): Float = drawn.value
}

/**
 * Back with the predictive gesture: [onBack] runs only when the gesture is completed, never when it is
 * cancelled. The result says how far the finger has drawn it; that stays at zero without [preview] or with
 * animation off.
 */
@Composable
internal fun ledgerBack(
    enabled: Boolean,
    preview: Boolean,
    drag: BackDrag = LocalBackDrag.current ?: remember { BackDrag() },
    onBack: () -> Unit,
): BackDrag {
    val motion = LocalMotionEnabled.current
    val shows by rememberUpdatedState(preview && motion)
    val commit by rememberUpdatedState(onBack)
    val scope = rememberCoroutineScope()
    val width = LocalWindowInfo.current.containerSize.width
    val slop = with(LocalDensity.current) { BACK_SLOP_DP.dp.toPx() }
    PredictiveBackHandler(enabled && !LocalPeeked.current) { events ->
        try {
            events.onEach { drag.toward = if (it.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f }
                .drawnBack(width, slop)
                .collect {
                    if (shows) {
                        drag.held = true
                        drag.drawn.snapTo(it)
                    }
                }
            // A drawn page finishes leaving before it is swapped, the sooner the further it already is.
            if (drag.held) {
                val left = ((1f - drag()) * LEAVE_MS).toInt()
                drag.drawn.animateTo(1f, tween(left, easing = LinearOutSlowInEasing))
            }
            commit()
            drag.held = false
            // The page arriving must not start out shrunk.
            drag.drawn.snapTo(0f)
        } catch (cancelled: CancellationException) {
            drag.held = false
            scope.launch { drag.drawn.animateTo(0f, MotionRole.local()) }
            throw cancelled
        }
    }
    return drag
}

/**
 * How far across the window the finger is from the edge it started at, so the page edge stays near it. The
 * first [slop] pixels move nothing, so that brushing the edge does not shift the page. The system's own
 * progress grows far slower than the finger moves, and stands in where no position is given.
 */
internal fun BackEventCompat.drawnAcross(width: Int, slop: Float): Float {
    val from = if (swipeEdge == BackEventCompat.EDGE_RIGHT) width - touchX else touchX
    val across = if (width > slop && touchX > 0f) (from - slop) / (width - slop) else progress
    return if (across.isFinite()) across.coerceIn(0f, 1f) else 0f
}

/**
 * How far to draw the page at each move of a gesture. Up to [BACK_TRIGGER] it only stirs, to say what is
 * coming; past it the page leaves by itself, and short of it again it comes home, the finger still down.
 * The flow ends only once the page has finished moving.
 */
internal fun Flow<BackEventCompat>.drawnBack(
    width: Int,
    slop: Float,
    /** Off for a page that will stay and ask first: it stirs, and never leaves only to come back. */
    leaves: Boolean = true,
): Flow<Float> = channelFlow {
    // 0 with the finger, 1 gone. It runs apart from the finger's moves, which would otherwise keep restarting it.
    val gone = Animatable(0f)
    var stir = 0f
    var aim = 0f
    var run: Job? = null
    fun drawn() = lerp(stir, 1f, gone.value)
    collect { event ->
        val across = event.drawnAcross(width, slop)
        stir = backStir(across)
        val target = if (leaves && across >= BACK_TRIGGER) 1f else 0f
        if (target != aim) {
            aim = target
            run?.cancel()
            run = launch {
                gone.animateTo(target, tween(PLAY_MS, easing = LinearOutSlowInEasing)) { trySend(drawn()) }
            }
        } else if (run?.isActive != true) {
            send(drawn())
        }
    }
}.conflate()

/** The little a page moves before the trigger: most of it at once, then hardly any more. */
internal fun backStir(across: Float): Float {
    val part = (across / BACK_TRIGGER).coerceAtMost(1f)
    return BACK_STIR * part * (2f - part)
}

/** The page drawing back, aside and rounding its corners under a Back gesture, over a shade on whatever is beneath. */
@Composable
internal fun Modifier.backPreview(progress: BackDrag): Modifier {
    val shade = MaterialTheme.colorScheme.scrim
    val page = MaterialTheme.colorScheme.background
    return drawBehind {
        if (progress() > 0f) drawRect(
            shade.copy(alpha = SHADE * (progress() * SHADE_IN).coerceAtMost(1f) * (1f - progress())),
        )
    }
        .graphicsLayer {
            val drawn = progress()
            if (drawn > 0f) {
                scaleX = 1f - BACK_SHRINK * drawn
                scaleY = scaleX
                translationX = progress.toward * drawn * BACK_ASIDE * size.width
                shape = RoundedCornerShape(BACK_CORNER_DP.dp * drawn)
                clip = true
            }
        }
        .drawBehind { if (progress() > 0f) drawRect(page) }
}

/** [page] over [previous], which is composed only while the gesture shows it. */
@Composable
internal fun <K : Any> BackLayers(
    drag: BackDrag,
    page: K,
    previous: K?,
    modifier: Modifier = Modifier,
    content: @Composable (K) -> Unit,
) {
    Box(modifier) {
        listOfNotNull(previous.takeIf { drag.showing && it != page }, page).forEach { shown ->
            // Keyed, so on Back the page already drawn beneath becomes the page.
            key(shown) {
                val peeked = shown != page
                CompositionLocalProvider(
                    LocalPeeked provides (peeked || LocalPeeked.current),
                    LocalBackDrag provides drag,
                ) {
                    // With nothing to show beneath, the page holds still.
                    val moving = if (previous == null) Modifier else Modifier.backPreview(drag)
                    Box(if (peeked) Modifier.clearAndSetSemantics {} else moving) {
                        content(shown)
                    }
                }
            }
        }
    }
}

/** Where Back would go; a wrapper, because the page it goes to may itself be null. */
internal class Back<T>(val to: T)

/** [LedgerContent] that the Back gesture moves by hand, showing [back] beneath the page being left. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun <T> BackContent(
    drag: BackDrag,
    back: Back<T>?,
    targetState: T,
    move: (initial: T, target: T) -> Move,
    modifier: Modifier = Modifier,
    label: String = "surface",
    contentKey: (T) -> Any? = { it },
    content: @Composable AnimatedVisibilityScope.(T) -> Unit,
) {
    if (!LocalMotionEnabled.current) {
        LedgerContent(targetState, modifier, label, contentKey, move, content)
        return
    }
    val seek = remember { SeekableTransitionState(targetState) }
    var byHand by remember { mutableStateOf(false) }
    // Each page keeps the z-index it entered with, so every gesture has to go lower than the last.
    var under by remember { mutableFloatStateOf(0f) }
    val held = drag.held && back != null
    val toward = if (held) back.to else targetState
    LaunchedEffect(held, toward) {
        when {
            held -> {
                byHand = true
                under -= 1f
                // Only while the finger is down: the reset after release would pull the page back to the
                // start, and it would leave a second time.
                snapshotFlow { drag() }.collect { if (drag.held) seek.seekTo(it * DRAG_PART, toward) }
            }
            seek.currentState != targetState -> {
                if (seek.targetState != targetState) byHand = false
                seek.animateTo(targetState)
                byHand = false
            }
            seek.targetState != targetState -> {
                // Cancelled: wound back along the same segment, not started as a new one.
                animate(seek.fraction, 0f, animationSpec = MotionRole.local()) { value, _ ->
                    launch { seek.seekTo(value) }
                }
                seek.snapTo(targetState)
                byHand = false
            }
        }
    }
    val shade = MaterialTheme.colorScheme.scrim
    rememberTransition(seek, label).AnimatedContent(
        modifier = modifier,
        contentKey = contentKey,
        transitionSpec = {
            if (!byHand) {
                transformFor(move(initialState, targetState), true)
            } else {
                (
                    unveilIn(tween(SETTLE_MS, easing = LinearEasing), shade.copy(alpha = SHADE)) togetherWith
                        // The finger covers half of this, so it goes as far aside as [backPreview] does.
                        slideOutHorizontally(tween(SETTLE_MS, easing = LinearEasing)) {
                            (drag.toward * it * BACK_ASIDE / DRAG_PART).toInt()
                        } +
                        scaleOut(tween(SETTLE_MS / 2, easing = LinearEasing), 1f - BACK_SHRINK * 1.25f) +
                        fadeOut(tween(SETTLE_MS / 2, delayMillis = SETTLE_MS / 2))
                    )
                    .apply { targetContentZIndex = under }
                    .using(SizeTransform(clip = false))
            }
        },
    ) { shown ->
        // [byHand] too: after a cancelled drag the page beneath is still there while it winds back.
        val peeked = (held || byHand) && shown != targetState
        CompositionLocalProvider(
            LocalPeeked provides (peeked || LocalPeeked.current),
            LocalBackByHand provides byHand,
        ) {
            val corners = if (peeked) {
                Modifier.clearAndSetSemantics {}
            } else {
                Modifier.graphicsLayer {
                    // The page being left rounds its corners as it draws back, as [backPreview] does.
                    if (byHand && shown == seek.currentState) {
                        shape = RoundedCornerShape(BACK_CORNER_DP.dp * (seek.fraction / DRAG_PART).coerceAtMost(1f))
                        clip = shown != seek.targetState
                    }
                }
            }
            Box(corners) { content(shown) }
        }
    }
}

internal const val BACK_SLOP_DP = 32

/** How far across, past the slop, the finger goes before the page leaves on its own. */
internal const val BACK_TRIGGER = 0.05f
internal const val BACK_STIR = 0.02f
private const val PLAY_MS = 250
private const val BACK_SHRINK = 0.08f
private const val BACK_CORNER_DP = 28

/** How far of its width a page slides aside under a gesture drawn right across. */
private const val BACK_ASIDE = 1f
private const val SHADE = 0.32f
private const val SHADE_IN = 4f

/** The finger plays the shrink only, so the page stays solid under it; letting go plays the fade. */
private const val DRAG_PART = 0.5f
private const val SETTLE_MS = 200

/** The longest a released page takes to finish leaving. */
private const val LEAVE_MS = 160
