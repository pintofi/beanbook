package io.github.pintofi.beanbook.app

import androidx.compose.animation.core.animate
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.Motion

/*
 * Pages laid over the app, each the whole window. One number drives a page: 0 is the control it came from,
 * 1 the whole window. Opening runs it up, a Back gesture draws it down by hand, and every way of leaving runs
 * it back to 0, so Back is the opening in reverse.
 */

/** A pressed control: where it is, what it is made of, and its drawing, which becomes the page's picture. */
internal class PageControl(
    val bounds: Rect,
    val ground: Color,
    val corner: Float,
    val drawing: GraphicsLayer?,
    /** The window it was pressed in. Turned or resized since, the control is no longer where it was. */
    private val window: IntSize,
) {
    /** Whether a page [this] size can still turn into it, and not only fade from its old place. */
    fun fits(page: Size) =
        !recoloured && ground.isSpecified && window == IntSize(page.width.toInt(), page.height.toInt())

    /** The theme or colour has changed since the press, so [ground] and [drawing] show the old one. */
    var recoloured by mutableStateOf(false)
}

/** The last pressed control that opens a page, so the page can grow out of it. */
internal class PageSource {
    var control: PageControl? = null
    var at = 0L

    /** The press that opened a page just now, once; a page opened by anything else has none. */
    fun take(): PageControl? =
        control.takeIf { android.os.SystemClock.uptimeMillis() - at < FRESH_MS }.also { control = null }

    private companion object {
        const val FRESH_MS = 1500
    }
}

internal val LocalPageSource = staticCompositionLocalOf { PageSource() }

/**
 * Marks a control that opens a page: the page grows out of it and Back returns into it. With the control's
 * [ground] and [corner] the control turns into the page; without them the page only fades in from its place.
 */
internal fun Modifier.opensPage(ground: Color = Color.Unspecified, corner: Dp = 0.dp): Modifier = composed {
    val source = LocalPageSource.current
    val motion = LocalMotionEnabled.current
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val drawing = if (ground.isSpecified && motion) rememberGraphicsLayer() else null
    var pressed by remember { mutableStateOf(false) }
    val look by rememberUpdatedState(ground to corner)
    onGloballyPositioned { here[0] = it }
        .pointerInput(source, drawing) {
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type != PointerEventType.Press) continue
                    val at = here[0]?.takeIf { it.isAttached }
                    source.control = at?.let {
                        // All of it, though part may be under a bar: the picture is of all of it.
                        val root = it.findRootCoordinates()
                        val bounds = root.localBoundingBoxOf(it, clipBounds = false).translate(root.positionInWindow())
                        val round = look.second.toPx().coerceAtMost(bounds.height / 2)
                        PageControl(bounds, look.first, round, drawing, root.size)
                    }
                    source.at = android.os.SystemClock.uptimeMillis()
                    pressed = true
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (pressed && drawing != null) drawing.record { this@drawWithContent.drawContent() }
        }
}

@Stable
private class PageLayer<P>(
    var page: P,
    val control: PageControl?,
    val from: Rect?,
    start: Float,
    /** Comes from the side and pushes what is under it out, as a pager turns. */
    val sideways: Boolean,
) {
    val open = Animatable(start)

    /** The paper, ink and accent the page opened on. */
    var colours: List<Color>? = null
    var pulled by mutableStateOf(false)
    var picture by mutableStateOf<ImageBitmap?>(null)
}

/**
 * [base] with [pages] over it, the last on top. [onBack] closes the top one; [preview] says whether it may
 * follow the finger first. A page under another stays composed, so nothing typed in it is lost.
 * A change of [arrangement] moves pages in or out of [base] at once: a page drawn in both would share
 * its saved state with itself.
 * With [sideways], a page with no control to grow from is one step along: it turns in from the side.
 */
@Composable
internal fun <P : Any> PageStack(
    pages: List<P>,
    onBack: (P) -> Unit,
    preview: (P) -> Boolean,
    base: @Composable () -> Unit,
    arrangement: Any = Unit,
    sideways: Boolean = false,
    leaves: Boolean = true,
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
            val control = source.take()
            val from = control?.bounds?.translate(-origin)
            layers.add(at, PageLayer(wanted, control, from, start, sideways && control == null))
        }
    }
    LaunchedEffect(arrangement) { drawn = true }
    val top = pages.lastOrNull()
    val focus = LocalFocusManager.current
    // The keyboard must not stay up over a page that has just opened or closed.
    LaunchedEffect(top) { if (drawn) focus.clearFocus() }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        Covered(pages.isNotEmpty(), { layers.any { it.open.value >= 1f } }, Modifier.pushedBy(layers.firstOrNull())) {
            base()
        }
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
                        layer.open.animateTo(target, tween((TRAVEL_MS * rest).toInt(), easing = Motion.mirrored))
                    } else {
                        layer.open.snapTo(target)
                    }
                    if (!stays) {
                        layers.remove(layer)
                        dropped++
                    }
                }
                LaunchedEffect(layer) {
                    val drawing = layer.control?.drawing ?: return@LaunchedEffect
                    // The press has to have been drawn. A control already gone has let its drawing go.
                    withFrameNanos {}
                    if (!drawing.isReleased && drawing.size != IntSize.Zero) layer.picture = drawing.toImageBitmap()
                }
                // Changed on the page itself, as Appearance does: Back must not return into the old colours.
                // Ink too: Higher contrast changes nothing else.
                val colours = MaterialTheme.colorScheme.run {
                    listOf(background, primary, onSurface, onSurfaceVariant)
                }
                SideEffect {
                    if (layer.colours == null) layer.colours = colours
                    if (layer.colours != colours) layer.control?.recoloured = true
                }
                // Before the page's content, so that whatever inside the page handles Back is asked first.
                PageBack(layer, enabled = layer.page == top, preview = preview, leaves = leaves, onBack = onBack)
                val covered = layer.page != top
                val hidden = { layers.drop(index + 1).any { it.open.value >= 1f } }
                Covered(covered, hidden, Modifier.pushedBy(layers.getOrNull(index + 1))) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .growsFrom(layer)
                            .controlUnder(layer)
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
private fun <P : Any> PageBack(
    layer: PageLayer<P>,
    enabled: Boolean,
    preview: (P) -> Boolean,
    leaves: Boolean,
    onBack: (P) -> Unit,
) {
    val goes by rememberUpdatedState(leaves)
    val motion = LocalMotionEnabled.current
    val back by rememberUpdatedState(onBack)
    val shows by rememberUpdatedState(motion && preview(layer.page))
    val width = LocalWindowInfo.current.containerSize.width
    val focus = LocalFocusManager.current
    val slop = with(LocalDensity.current) { BACK_SLOP_DP.dp.toPx() }
    PredictiveBackHandler(enabled && !LocalPeeked.current) { events ->
        try {
            events.drawnBack(width, slop, goes).collect { across ->
                // Nothing happens until the finger has left the edge behind.
                if (shows && (layer.pulled || across > 0f)) {
                    // A field's suggestions are a window of their own and would not move with the page.
                    if (!layer.pulled) focus.clearFocus(force = true)
                    layer.pulled = true
                    layer.open.snapTo(1f - across)
                }
            }
            back(layer.page)
        } finally {
            layer.pulled = false
        }
    }
}

/** Under another page: it neither acts nor is read out, and once [hidden] is not drawn. */
@Composable
private fun Covered(covered: Boolean, hidden: () -> Boolean, place: Modifier, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPeeked provides (covered || LocalPeeked.current)) {
        Box(
            Modifier
                .fillMaxSize()
                .then(place)
                .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)
                .drawWithContent { if (!(covered && hidden())) drawContent() },
        ) { content() }
    }
}

/** Moves a page out ahead of a [sideways][PageLayer.sideways] one arriving over it. */
@Composable
private fun Modifier.pushedBy(next: PageLayer<*>?): Modifier {
    if (next?.sideways != true) return this
    val toStart = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    // Back in its place once hidden, where a screen reader or a test looks for it.
    return graphicsLayer { translationX = -toStart * size.width * (next.open.value.takeIf { it < 1f } ?: 0f) }
}

@Composable
private fun Modifier.growsFrom(layer: PageLayer<*>): Modifier {
    val shade = MaterialTheme.colorScheme.scrim
    if (layer.sideways) {
        val toStart = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
        return graphicsLayer { translationX = toStart * size.width * (1f - layer.open.value) }
    }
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
        // A control's own shape stands there from nearly the start; without one the page fades in whole.
        val control = layer.control?.takeIf { it.fits(size) }
        alpha = (open / if (control != null) SHOWN_BY else FADED_BY).coerceIn(0f, 1f)
        clip = true
        val tall = now.height / scale
        val round = CORNER.dp.toPx() * (1f - open * open)
        val own = control?.corner ?: round
        val corner = androidx.compose.ui.util.lerp(own, round, (open / ROUNDED_BY).coerceIn(0f, 1f)) / scale
        shape = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
                Outline.Rounded(RoundRect(0f, 0f, size.width, tall, CornerRadius(corner)))
        }
    }
}

/** Under a page turning out of a control: the control's colour and, early on, its picture. Then the page. */
private fun Modifier.controlUnder(layer: PageLayer<*>): Modifier {
    val control = layer.control?.takeIf { it.ground.isSpecified } ?: return this
    return drawBehind {
        val open = layer.open.value
        if (open >= 1f || !control.fits(size)) return@drawBehind
        drawRect(control.ground)
        val picture = layer.picture ?: return@drawBehind
        val alpha = 1f - (open / PICTURE_GONE_BY).coerceIn(0f, 1f)
        if (alpha <= 0f) return@drawBehind
        // Across the page's full width, which the page's own scale brings back to the control's size.
        val height = picture.height * size.width / picture.width
        drawImage(picture, dstSize = IntSize(size.width.toInt(), height.toInt()), alpha = alpha)
    }.graphicsLayer {
        val from = if (control.fits(size)) PAGE_FROM else 0f
        alpha = ((layer.open.value - from) / (FADED_BY - from)).coerceIn(0f, 1f)
    }
}

internal const val TRAVEL_MS = 300f
private const val SHADE = 0.32f
private const val CORNER = 28
private const val FADED_BY = 0.5f
private const val SHOWN_BY = 0.03f
private const val PICTURE_GONE_BY = 0.25f
private const val PAGE_FROM = 0.2f
private const val ROUNDED_BY = 0.3f
private const val SIDE = 0.06f
private const val DROP = 0.14f

/** What one page over the app shows. */
internal sealed interface Shown {
    data class Section(val section: MoreSection, val overForm: Boolean = false) : Shown

    data class Entry(val id: String) : Shown

    /** [serial] tells a new form from one still on its way out. */
    data class Form(val serial: Int) : Shown
}
