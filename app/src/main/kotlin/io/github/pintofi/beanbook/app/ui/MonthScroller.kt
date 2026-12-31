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
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.JournalEntry
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

/** The run at [fraction] of the track, on which every month has the same share however many entries it has. */
internal fun runAt(fraction: Float, count: Int): Int = (fraction * count).toInt().coerceIn(0, count - 1)

/**
 * A handle at the end edge of a dated list, to drag through it a month at a time. It shows while the list moves,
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
    var height by remember { mutableIntStateOf(0) }
    val thumb = with(LocalDensity.current) { THUMB.roundToPx() }
    val range = (height - thumb).coerceAtLeast(1)
    val run by remember(starts) { derivedStateOf { runOf(list.firstVisibleItemIndex, starts) } }

    // How far down the track the list is; the two ends are exact, and a month in between moves with its rows.
    fun place(): Float = when {
        !list.canScrollBackward -> 0f
        !list.canScrollForward -> 1f
        else -> {
            val here = runOf(list.firstVisibleItemIndex, starts)
            val into = (list.firstVisibleItemIndex - starts[here]).coerceAtLeast(0)
            (here + into / (months[here].size + 1f)) / months.size
        }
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
    val label = monthLabel(months[run.coerceIn(months.indices)].first())
    val name = stringResource(R.string.month_scroller)

    Box(modifier.onSizeChanged { height = it.height }) {
        Row(
            Modifier.align(Alignment.TopEnd)
                .offset { IntOffset(0, if (dragging) dragged.roundToInt() else (place() * range).roundToInt()) },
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
                val next = runAt(dragged / range, months.size)
                if (next != runOf(list.firstVisibleItemIndex, starts)) {
                    haptics.choose()
                    scope.launch { list.scrollToItem(starts[next]) }
                }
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
                                    dragged = place() * range
                                    dragging = true
                                },
                                onDragStopped = {
                                    // The very top also holds what is above the first month.
                                    if (runAt(dragged / range, months.size) == 0) list.scrollToItem(0)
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
                            run.toFloat(),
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
