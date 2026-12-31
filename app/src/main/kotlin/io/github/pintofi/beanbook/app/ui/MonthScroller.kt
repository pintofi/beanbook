package io.github.pintofi.beanbook.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.JournalEntry
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Fewer months than this and a plain bar says enough. */
internal const val SCROLLER_MONTHS = 3

/** Where each run's heading sits in a list with [headers] items above the first; each run has a heading. */
internal fun monthStarts(sizes: List<Int>, headers: Int): IntArray {
    var next = headers
    return IntArray(sizes.size) { run -> next.also { next += sizes[run] + 1 } }
}

/** The run that the list item at [index] belongs to. */
internal fun runOf(index: Int, starts: IntArray): Int {
    val found = starts.binarySearch(index)
    return if (found >= 0) found else (-found - 2).coerceAtLeast(0)
}

/**
 * How far down its track the handle is: [first] is the row at the top of the view and [bottom] the one at its
 * foot, both with the part of the row already passed. It reaches 0 and 1 by itself and only ever moves one way.
 */
internal fun handleAt(first: Float, bottom: Float, rows: Int): Float {
    val left = (rows - bottom).coerceAtLeast(0f)
    val passed = first.coerceAtLeast(0f)
    return if (passed + left <= 0f) 0f else passed / (passed + left)
}

/** The row to put at the top for the handle at [fraction] of its track, [span] rows being in view. */
internal fun rowAt(fraction: Float, span: Float, rows: Int): Float = fraction * (rows - span).coerceAtLeast(0f)

/** The row, and the part of it passed, at the top of the list and at its foot, counted from [headers]. */
private fun LazyListLayoutInfo.view(index: Int, offset: Int, headers: Int): Pair<Float, Float> {
    val top = visibleItemsInfo.firstOrNull { it.index == index } ?: return 0f to 0f
    val foot = viewportEndOffset - afterContentPadding
    val last = visibleItemsInfo.lastOrNull { it.offset < foot } ?: top
    return (index - headers + offset.toFloat() / top.size.coerceAtLeast(1)) to
        (last.index - headers + ((foot - last.offset).toFloat() / last.size.coerceAtLeast(1)).coerceIn(0f, 1f))
}

/** The month that has most of the view. */
private fun LazyListLayoutInfo.mostShown(starts: IntArray, headers: Int): Int {
    val foot = viewportEndOffset - afterContentPadding
    val height = IntArray(starts.size)
    visibleItemsInfo.filter { it.index >= headers }.forEach {
        val shown = minOf(it.offset + it.size, foot) - maxOf(it.offset, 0)
        if (shown > 0) height[runOf(it.index, starts)] += shown
    }
    return height.indices.maxByOrNull { height[it] } ?: 0
}

/**
 * A handle at the end edge of a dated list, to drag through it, showing the month it is at. It shows while the list moves,
 * and only the handle takes touches. TalkBack reads it as a slider of months.
 */
@Composable
internal fun MonthScroller(
    list: LazyListState,
    months: List<List<JournalEntry>>,
    headers: Int,
    modifier: Modifier = Modifier,
) {
    if (months.size < SCROLLER_MONTHS) return
    val starts = remember(months, headers) { monthStarts(months.map { it.size }, headers) }
    val scope = rememberCoroutineScope()
    val haptics = rememberOutcomeHaptics()
    var dragging by remember { mutableStateOf(false) }
    var dragged by remember { mutableFloatStateOf(0f) }
    var span by remember { mutableFloatStateOf(0f) }
    var track by remember { mutableStateOf(IntSize.Zero) }
    var height by remember { mutableIntStateOf(0) }
    val thumb = with(LocalDensity.current) { THUMB.roundToPx() }
    val sway = with(LocalDensity.current) { SWAY.roundToPx() }
    val range = (track.height - thumb).coerceAtLeast(1)
    val rows = months.sumOf { it.size + 1 }
    val month by remember(starts) {
        derivedStateOf {
            when {
                !list.canScrollBackward -> 0
                !list.canScrollForward -> starts.lastIndex
                else -> list.layoutInfo.mostShown(starts, headers)
            }
        }
    }

    fun view() = list.layoutInfo.view(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, headers)

    fun place(): Float = view().let { (first, bottom) -> handleAt(first, bottom, rows) }

    // Straight to the place under the finger, part of a row included, so the list moves as the handle does.
    fun follow() {
        val row = rowAt(dragged / range, span, rows)
        val index = headers + row.toInt()
        fun size() = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.size
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            // A row off screen has no height to go by: putting it at the top measures it before anything is drawn.
            if (size() == null) list.scrollToItem(index)
            list.scrollToItem(index, ((row - row.toInt()) * (size() ?: 0)).toInt())
        }
    }

    LaunchedEffect(starts) {
        snapshotFlow { month }.drop(1).collect { if (dragging) haptics.choose() }
    }

    var shown by remember { mutableStateOf(false) }
    val moving = list.isScrollInProgress || dragging
    LaunchedEffect(moving) {
        if (moving) {
            shown = true
        } else {
            delay(LINGER_MS)
            shown = false
        }
    }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, label = "month scroller")
    val label = monthLabel(months[month.coerceIn(months.indices)].first())
    val name = stringResource(R.string.month_scroller)

    // The row above a list comes and goes as it scrolls. The track keeps the shorter height, measured up from
    // the foot, so the handle does not jump with it; a bigger change, a keyboard or a turn, is taken.
    Box(
        modifier.onSizeChanged {
            height = it.height
            if (it.width != track.width || it.height < track.height || it.height - track.height > sway) track = it
        },
    ) {
        Row(
            Modifier.align(Alignment.TopEnd)
                .offset {
                    val along = if (dragging) dragged else place() * range
                    IntOffset(0, height - track.height + along.roundToInt())
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
        ) {
            if (dragging) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.inverseSurface,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = Measure.indent, vertical = Measure.snug),
                    )
                }
            }
            val drag = rememberDraggableState { delta ->
                dragged = (dragged + delta).coerceIn(0f, range.toFloat())
                follow()
            }
            Box(
                Modifier.size(THUMB)
                    // Hidden, it must not take the taps meant for the rows under it.
                    .then(
                        if (shown) {
                            Modifier.systemGestureExclusion().draggable(
                                state = drag,
                                orientation = Orientation.Vertical,
                                startDragImmediately = true,
                                onDragStarted = {
                                    span = view().let { (first, bottom) -> bottom - first }
                                    dragged = place() * range
                                    dragging = true
                                },
                                onDragStopped = {
                                    // The very top also holds what is above the first month. Not while dragging:
                                    // reaching it brings the row above the list back.
                                    if (dragged <= 0f) list.requestScrollToItem(0)
                                    dragging = false
                                },
                            )
                        } else {
                            Modifier
                        },
                    )
                    .semantics {
                        contentDescription = name
                        stateDescription = label
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            month.toFloat(),
                            0f..(months.size - 1).toFloat(),
                            (months.size - 2).coerceAtLeast(0),
                        )
                        setProgress { to ->
                            scope.launch { list.scrollToItem(starts[to.roundToInt().coerceIn(months.indices)]) }
                            true
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    Modifier.padding(end = Measure.tight)
                        .size(width = HANDLE_WIDTH, height = HANDLE_HEIGHT)
                        // Only the drawing fades: a see-through node would also be hidden from TalkBack.
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                            MaterialTheme.shapes.extraLarge,
                        ),
                )
            }
        }
    }
}

private val THUMB = 48.dp
private val HANDLE_WIDTH = 8.dp
private val HANDLE_HEIGHT = 40.dp
private const val LINGER_MS = 1500L

/** The most the list's height changes without the track changing with it. */
private val SWAY = 160.dp
