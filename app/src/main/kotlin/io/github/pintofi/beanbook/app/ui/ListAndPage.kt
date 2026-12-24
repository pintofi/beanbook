package io.github.pintofi.beanbook.app.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.Back
import io.github.pintofi.beanbook.app.BackContent
import io.github.pintofi.beanbook.app.LocalBackByHand
import io.github.pintofi.beanbook.app.ledgerBack
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.Measure

/**
 * A list and the page opened from it. In one pane the page rises over the list; in two they sit side
 * by side and the page fades in where it is.
 */
@Composable
internal fun <T : Any> ListAndPage(
    twoPane: Boolean,
    open: T?,
    onBack: () -> Unit,
    key: (T) -> Any,
    list: @Composable () -> Unit,
    page: @Composable (T) -> Unit,
) {
    if (twoPane) {
        var share by rememberSaveable { mutableFloatStateOf(HALF) }
        var width by remember { mutableIntStateOf(0) }
        Row(Modifier.fillMaxSize().onSizeChanged { width = it.width }) {
            Box(Modifier.weight(share)) { list() }
            PaneHandle(share, width) { dragged -> if (width > 0) share = paneShare(share + dragged / width) }
            LedgerContent(
                targetState = open,
                modifier = Modifier.weight(1f - share).fillMaxSize(),
                label = "page",
                contentKey = { it?.let(key) },
                move = { _, _ -> Move.none },
            ) { shown ->
                if (shown != null) {
                    page(shown)
                } else {
                    Box(Modifier.fillMaxSize().padding(Measure.gutter), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.pick_an_entry),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    } else {
        val motion = LocalMotionEnabled.current
        val drag = ledgerBack(enabled = open != null, preview = true, onBack = onBack)
        SharedTransitionLayout {
            BackContent<T?>(
                drag = drag,
                back = if (open != null) Back(null) else null,
                targetState = open,
                label = "page",
                contentKey = { it?.let(key) },
                move = { _, to -> if (to != null) Move.deeper() else Move.back() },
            ) { shown ->
                // Not under the gesture, nor while a released page finishes leaving: the shared bounds would
                // pull against the page, then play it into its row a second time.
                val shares = motion && !drag.showing && !LocalBackByHand.current
                val scopes = if (shares) SharedEntryScopes(this@SharedTransitionLayout, this) else null
                CompositionLocalProvider(LocalSharedEntry provides scopes) {
                    // On its own paper, so the page leaving does not show through the one arriving.
                    Box(Modifier.sharedEntry(shown?.let(key)).background(MaterialTheme.colorScheme.background)) {
                        if (shown == null) list() else page(shown)
                    }
                }
            }
        }
    }
}

/**
 * The line between the panes, which can be dragged. A screen reader adjusts it like a slider. [onDrag] takes
 * the distance towards the second pane, in pixels.
 */
@Composable
private fun PaneHandle(share: Float, width: Int, onDrag: (Float) -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val towardsEnd = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val describe = stringResource(R.string.resize_panes)
    Box(
        modifier = Modifier
            .width(PANE_HANDLE_WIDTH.dp)
            .fillMaxHeight()
            .draggable(
                state = rememberDraggableState { onDrag(it * towardsEnd) },
                orientation = Orientation.Horizontal,
                interactionSource = interactions,
            )
            .semantics {
                contentDescription = describe
                progressBarRangeInfo = ProgressBarRangeInfo(share, MIN_SHARE..MAX_SHARE)
                setProgress {
                    onDrag((paneShare(it) - share) * width)
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        VerticalDivider()
        VerticalDragHandle(interactionSource = interactions)
    }
}

/** The list's part of the width, kept where both panes stay readable. */
internal fun paneShare(wanted: Float): Float = wanted.coerceIn(MIN_SHARE, MAX_SHARE)

private const val HALF = 0.5f
private const val MIN_SHARE = 0.35f
private const val MAX_SHARE = 0.65f
private const val PANE_HANDLE_WIDTH = 24

/** What a row and the page it opens need to be drawn as one thing changing size. */
internal class SharedEntryScopes(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

/** Null in two panes, with animation off, and on a screen shown on its own. */
internal val LocalSharedEntry = compositionLocalOf<SharedEntryScopes?> { null }

/** Grows into, and shrinks back into, whatever else carries the same [key]; nothing without one. */
@Composable
internal fun Modifier.sharedEntry(key: Any?): Modifier {
    val scopes = LocalSharedEntry.current
    if (scopes == null || key == null) return this
    return with(scopes.transition) {
        this@sharedEntry.sharedBounds(rememberSharedContentState(key), scopes.visibility)
    }
}
