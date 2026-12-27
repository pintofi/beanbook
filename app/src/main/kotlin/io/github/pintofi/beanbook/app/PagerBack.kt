package io.github.pintofi.beanbook.app

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Back through a pager: the finger draws the pages back the way Next turned them. */
@Composable
internal fun PagerBack(pager: PagerState) {
    val motion = LocalMotionEnabled.current
    val scope = rememberCoroutineScope()
    val width = LocalWindowInfo.current.containerSize.width
    val slop = with(LocalDensity.current) { BACK_SLOP_DP.dp.toPx() }
    // Held on to while the finger is down, though the first page is by then the one mostly showing.
    var drawing by remember { mutableStateOf(false) }
    PredictiveBackHandler((drawing || pager.targetPage > 0) && !LocalPeeked.current) { events ->
        val from = pager.targetPage
        try {
            events.collect {
                val at = from - it.drawnAcross(width, slop)
                if (motion && (drawing || at < from)) {
                    drawing = true
                    val nearest = at.roundToInt()
                    pager.scrollToPage(nearest, at - nearest)
                }
            }
            // Outside this handler, so that a second Back does not stop the page half way.
            scope.launch { if (motion) pager.animateScrollToPage(from - 1) else pager.scrollToPage(from - 1) }
        } catch (cancelled: CancellationException) {
            if (drawing) scope.launch { pager.animateScrollToPage(from) }
            throw cancelled
        } finally {
            drawing = false
        }
    }
}
