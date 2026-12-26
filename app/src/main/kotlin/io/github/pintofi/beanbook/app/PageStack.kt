package io.github.pintofi.beanbook.app

import androidx.compose.animation.core.animate
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.geometry.Offset
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.Motion

/*
 * Pages laid over the app, each the whole window. One number drives a page: 0 is the control it came from,
 * 1 the whole window. Opening runs it up, a Back gesture draws it down by hand, and every way of leaving runs
 * it back to 0, so Back is the opening in reverse.
 */

/** Where the last pressed control that opens a page is, so the page can grow out of it. */
internal class PageSource {
    var bounds: Rect? = null
    var at = 0L

    /** The press that opened a page just now, once; a page opened by anything else has none. */
    fun take(): Rect? = bounds.takeIf { android.os.SystemClock.uptimeMillis() - at < FRESH_MS }.also { bounds = null }

    private companion object {
        const val FRESH_MS = 1500
    }
}

internal val LocalPageSource = staticCompositionLocalOf { PageSource() }

/** Marks a control that opens a page: the page grows out of it and Back returns into it. */
internal fun Modifier.opensPage(): Modifier = composed {
    val source = LocalPageSource.current
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { here[0] = it }.pointerInput(source) {
        awaitPointerEventScope {
            while (true) {
                if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) {
                    source.bounds = here[0]?.takeIf { it.isAttached }?.boundsInWindow()
                    source.at = android.os.SystemClock.uptimeMillis()
                }
            }
        }
    }
}

@Stable
private class PageLayer<P>(var page: P, val from: Rect?, start: Float) {
    val open = Animatable(start)
    var pulled by mutableStateOf(false)
}

/**
 * [base] with [pages] over it, the last on top. [onBack] closes the top one; [preview] says whether it may
 * follow the finger first. A page under another stays composed, so nothing typed in it is lost.
 * A change of [arrangement] moves pages in or out of [base] at once: a page drawn in both would share
 * its saved state with itself.
 */
@Composable
internal fun <P : Any> PageStack(
    pages: List<P>,
    onBack: (P) -> Unit,
    preview: (P) -> Boolean,
    base: @Composable () -> Unit,
    arrangement: Any = Unit,
    page: @Composable (P) -> Unit,
) {
    val motion = LocalMotionEnabled.current
    val source = LocalPageSource.current
    val layers = remember(arrangement) { ArrayList<PageLayer<P>>() }
    var dropped by remember { mutableIntStateOf(0) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    // Read, so that removing a layer that has left draws again.
    check(dropped >= 0)
    // A page already there when the app is first drawn does not animate in.
    var drawn by remember(arrangement) { mutableStateOf(false) }
    pages.forEachIndexed { index, wanted ->
        val known = layers.firstOrNull { it.page == wanted }
        if (known == null) {
            val start = if (drawn) 0f else 1f
            val at = if (index == pages.lastIndex) layers.size else index.coerceAtMost(layers.size)
            layers.add(at, PageLayer(wanted, source.take()?.translate(-origin), start))
        }
    }
    LaunchedEffect(arrangement) { drawn = true }
    val top = pages.lastOrNull()
    val focus = LocalFocusManager.current
    // The keyboard must not stay up over a page that has just opened or closed.
    LaunchedEffect(top) { if (drawn) focus.clearFocus() }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        Covered(pages.isNotEmpty(), { layers.any { it.open.value >= 1f } }) { base() }
        layers.toList().forEachIndexed { index, layer ->
            key(layer.page) {
                val stays = layer.page in pages
                LaunchedEffect(stays, layer.pulled) {
                    if (layer.pulled) return@LaunchedEffect
                    // A page another has taken the place of stays put until that one covers it.
                    val replaced = !stays && layers.indexOf(layer) < layers.indexOfLast { it.page in pages }
                    val target = if (stays) 1f else 0f
                    val rest = kotlin.math.abs(target - layer.open.value)
                    if (motion && replaced) {
                        animate(0f, 1f, animationSpec = tween(TRAVEL_MS.toInt())) { _, _ -> }
                    } else if (motion) {
                        layer.open.animateTo(target, tween((TRAVEL_MS * rest).toInt(), easing = Motion.standardEasing))
                    } else {
                        layer.open.snapTo(target)
                    }
                    if (!stays) {
                        layers.remove(layer)
                        dropped++
                    }
                }
                // Before the page's content, so that whatever inside the page handles Back is asked first.
                PageBack(layer, enabled = layer.page == top, preview = preview, onBack = onBack)
                Covered(layer.page != top, { layers.drop(index + 1).any { it.open.value >= 1f } }) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .growsFrom(layer)
                            .background(MaterialTheme.colorScheme.background)
                            // Touches stop here rather than reaching what is underneath.
                            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
                    ) { page(layer.page) }
                }
            }
        }
    }
}

@Composable
private fun <P : Any> PageBack(layer: PageLayer<P>, enabled: Boolean, preview: (P) -> Boolean, onBack: (P) -> Unit) {
    val motion = LocalMotionEnabled.current
    val back by rememberUpdatedState(onBack)
    val shows by rememberUpdatedState(motion && preview(layer.page))
    val width = LocalWindowInfo.current.containerSize.width
    val focus = LocalFocusManager.current
    PredictiveBackHandler(enabled && !LocalPeeked.current) { events ->
        try {
            events.collect {
                if (shows) {
                    // A field's suggestions are a window of their own and would not move with the page.
                    if (!layer.pulled) focus.clearFocus(force = true)
                    layer.pulled = true
                    layer.open.snapTo(1f - it.across(width))
                }
            }
            back(layer.page)
        } finally {
            layer.pulled = false
        }
    }
}

/** How far across the window the finger is from the edge it started at, so the page edge stays under it. */
private fun BackEventCompat.across(width: Int): Float {
    val from = if (swipeEdge == BackEventCompat.EDGE_RIGHT) width - touchX else touchX
    val across = if (width > 0 && touchX > 0f) from / width else progress
    return if (across.isFinite()) across.coerceIn(0f, 1f) else 0f
}

/** Under another page: it neither acts nor is read out, and once [hidden] is not drawn. */
@Composable
private fun Covered(covered: Boolean, hidden: () -> Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPeeked provides (covered || LocalPeeked.current)) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)
                .drawWithContent { if (!(covered && hidden())) drawContent() },
        ) { content() }
    }
}

@Composable
private fun Modifier.growsFrom(layer: PageLayer<*>): Modifier {
    val shade = MaterialTheme.colorScheme.scrim
    return drawBehind {
        val open = layer.open.value
        if (open < 1f) drawRect(shade.copy(alpha = SHADE * open))
    }.graphicsLayer {
        val open = layer.open.value
        if (open >= 1f) return@graphicsLayer
        val whole = Rect(0f, 0f, size.width, size.height)
        // With no control to come from, it rises a little.
        val from = layer.from ?: Rect(size.width * SIDE, size.height * DROP, size.width * (1f - SIDE), size.height)
        val now = lerp(from, whole, open)
        val scale = now.width / size.width
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = scale
        scaleY = scale
        translationX = now.left
        translationY = now.top
        alpha = (open / FADED_BY).coerceIn(0f, 1f)
        clip = true
        val tall = now.height / scale
        val corner = CORNER.dp.toPx() * (1f - open * open) / scale
        shape = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
                Outline.Rounded(RoundRect(0f, 0f, size.width, tall, CornerRadius(corner)))
        }
    }
}

internal const val TRAVEL_MS = 300f
private const val SHADE = 0.32f
private const val CORNER = 28
private const val FADED_BY = 0.3f
private const val SIDE = 0.06f
private const val DROP = 0.14f

/** What one page over the app shows. */
internal sealed interface Shown {
    data class Section(val section: MoreSection, val overForm: Boolean = false) : Shown

    data class Entry(val id: String) : Shown

    /** [serial] tells a new form from one still on its way out. */
    data class Form(val serial: Int) : Shown
}
