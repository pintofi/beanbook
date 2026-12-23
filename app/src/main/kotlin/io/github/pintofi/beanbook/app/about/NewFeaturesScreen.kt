package io.github.pintofi.beanbook.app.about

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import io.github.pintofi.beanbook.app.MoreSection
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.Surface as AppSurface
import io.github.pintofi.beanbook.app.route
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioRow
import io.github.pintofi.beanbook.app.ui.RollingFigure
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.Motion
import io.github.pintofi.beanbook.app.ui.theme.MotionDistance
import io.github.pintofi.beanbook.app.ui.theme.rememberAnimationsEnabled
import io.github.pintofi.beanbook.app.ui.totalRule
import io.github.pintofi.beanbook.app.ui.zeroed
import kotlin.math.abs
import kotlinx.coroutines.launch

/** The words the app itself uses for the place an [io.github.pintofi.beanbook.app.OpenPage] value names. */
internal fun openLabel(open: String): String? {
    val surface = open.substringBefore(':')
    val section = open.substringAfter(':', "")
    return if (section.isEmpty()) {
        AppSurface.entries.firstOrNull { it.name == surface }?.label
    } else {
        MoreSection.entries.firstOrNull { it.name == section }?.label
    }
}

/** Goes to the page a feature's open button names, when the app has it. */
internal fun openFeatureTarget(context: android.content.Context, target: String) {
    val activity = context as? io.github.pintofi.beanbook.app.MainActivity
    io.github.pintofi.beanbook.app.OpenPage.known(target)?.let { activity?.route(it) }
}

// --- The clock a hero plays on -------------------------------------------------------------------------------

/**
 * The clock of one hero, in milliseconds, read only inside draw and layer lambdas or through [reached], so a frame
 * never recomposes a page. It runs once, from 0 to [totalMs], when [playing] turns true (the page has settled), and
 * again each time the page comes back. With animation off it stands at [stillMs], the most explanatory frame.
 */
@Composable
internal fun rememberDemoClock(playing: Boolean, totalMs: Int, stillMs: Int): () -> Float {
    val animate = rememberAnimationsEnabled()
    val t = remember { Animatable(if (animate || totalMs == 0) 0f else stillMs.toFloat()) }
    LaunchedEffect(playing, animate, totalMs) {
        when {
            totalMs == 0 -> t.snapTo(0f)
            !animate -> t.snapTo(stillMs.toFloat())
            playing -> {
                t.snapTo(0f)
                t.animateTo(totalMs.toFloat(), tween(totalMs, easing = LinearEasing))
            }
        }
    }
    return { t.value }
}

/** How far through a beat that starts at [fromMs] and lasts [ms] the clock is, from 0 to 1, eased like an arrival. */
internal fun (() -> Float).phase(fromMs: Int, ms: Int = Motion.STANDARD_MS): Float =
    Motion.enter.transform(((this() - fromMs) / ms).coerceIn(0f, 1f))

/** Whether the clock has passed [ms]; it recomposes the caller once, when it does. */
@Composable
internal fun (() -> Float).reached(ms: Int): Boolean {
    val clock = this
    return remember(clock, ms) { derivedStateOf { clock() >= ms } }.value
}

// --- The screen ----------------------------------------------------------------------------------------------

/**
 * The features new in this minor release, full screen: a cover that lists them, then one page each. Every page has
 * Skip at the top end, beside the progress marks and never over them; Back and Next sit below. Swiping turns pages,
 * and system Back steps one page back and closes from the cover. A feature with an [Feature.open] target has a
 * button that closes this and goes there.
 *
 * [rollFrom] is the minor line last seen, so that when this opens by itself the cover's version rolls on from it; a
 * replay from About passes null.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewFeaturesScreen(
    version: String,
    features: List<Feature>,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
    rollFrom: String? = null,
) {
    val count = features.size
    val pager = rememberPagerState { count + 1 }
    val scope = rememberCoroutineScope()
    val animate = rememberAnimationsEnabled()
    val page = pager.currentPage
    val last = page >= count
    val line = version.substringBeforeLast('.')
    val title = stringResource(R.string.new_features_title, line)
    val go: (Int) -> Unit = { target ->
        scope.launch { if (animate) pager.animateScrollToPage(target) else pager.scrollToPage(target) }
    }
    val goBack: () -> Unit = { if (page > 0) go(page - 1) else onClose() }
    val contents = stringResource(R.string.nf_contents_state)
    val progress = stringResource(R.string.tour_progress, page, count)
    Dialog(
        onDismissRequest = goBack,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        // The window is edge to edge, so its system bar icons follow the app's own surface, not the phone's theme.
        val view = LocalView.current
        val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
        }
        val rise = remember { Animatable(if (animate) 0f else 1f) }
        LaunchedEffect(Unit) { if (animate) rise.animateTo(1f, tween(Motion.EMPHASIS_MS, easing = Motion.enter)) }
        val density = LocalDensity.current
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier
                    .safeDrawingPadding()
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 1040.dp)
                    .graphicsLayer {
                        alpha = rise.value
                        translationY = (1f - rise.value) * with(density) { MotionDistance.hierarchy.toPx() }
                    }
                    .semantics { paneTitle = title },
            ) {
                TopBar(title, page, count, { pager.currentPage + pager.currentPageOffsetFraction }, onClose)
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f).semantics {
                        stateDescription = if (page == 0) contents else progress
                    },
                    beyondViewportPageCount = 0,
                ) { index ->
                    if (index == 0) {
                        CoverPage(line, rollFrom, features, onJump = { go(it + 1) })
                    } else {
                        FeaturePage(features[index - 1], index, pager, onOpen)
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Measure.gutter, vertical = Measure.snug),
                    horizontalArrangement = Arrangement.spacedBy(Measure.snug, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(Measure.snug),
                ) {
                    if (page > 0) OutlinedButton(
                        onClick = goBack,
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.tour_previous)) }
                    Button(onClick = { if (last) onClose() else go(page + 1) }, shapes = ButtonDefaults.shapes()) {
                        AnimatedContent(last, label = "next") { done ->
                            Text(stringResource(if (done) R.string.done else R.string.tour_next))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The running head and the page marks at the start, Skip at the end. The marks sit inside the start column, so Skip
 * is always beside them with a gap, at any text size and in either direction, and never over them.
 */
@Composable
private fun TopBar(title: String, page: Int, count: Int, progress: () -> Float, onSkip: () -> Unit) {
    val skipDescription = stringResource(R.string.new_features_skip_describe)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Measure.gutter, vertical = Measure.snug),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Measure.snug)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Measure.snug), verticalAlignment = Alignment.Bottom) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (page > 0) {
                    Text(
                        "$page / $count",
                        style = LedgerType.source,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
            Marks(count, progress, Modifier.testTag("nf_marks").clearAndSetSemantics {})
        }
        Spacer(Modifier.width(Measure.gap))
        OutlinedButton(
            onClick = onSkip,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = skipDescription },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.new_features_skip)) }
    }
}

/** One mark for each feature, drawn in as the pages are swiped, so they follow a finger at no cost. */
@Composable
private fun Marks(count: Int, progress: () -> Float, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val fill = MaterialTheme.colorScheme.primary
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(Measure.rule)) {
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (count - 1)) / count
        val now = progress()
        for (i in 0 until count) {
            val x = i * (w + gap)
            val drawn = (now - i).coerceIn(0f, 1f) * w
            drawRect(track, Offset(if (rtl) size.width - x - w else x, 0f), Size(w, size.height))
            drawRect(fill, Offset(if (rtl) size.width - x - drawn else x, 0f), Size(drawn, size.height))
        }
    }
}

/** The greeting: the version rolling on, the double rule under it, and every feature as a row that jumps to it. */
@Composable
private fun CoverPage(line: String, rollFrom: String?, features: List<Feature>, onJump: (Int) -> Unit) {
    val rule = BeancountTheme.ledger.rule
    val progress = io.github.pintofi.beanbook.app.ui.rememberRuleProgress(drawIn = true)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Measure.gutter),
        verticalArrangement = Arrangement.spacedBy(Measure.gap),
    ) {
        Spacer(Modifier.height(Measure.section))
        RollingFigure(
            line,
            LedgerType.display,
            color = MaterialTheme.colorScheme.primary,
            rollInFrom = rollFrom ?: zeroed(line),
            modifier = Modifier.totalRule(rule, progress),
        )
        Text(stringResource(R.string.nf_cover_lead), style = MaterialTheme.typography.bodyLarge)
        FolioGroup {
            features.forEachIndexed { i, feature ->
                item {
                    FolioRow(
                        title = "${i + 1}  ${stringResource(feature.title)}",
                        detail = stringResource(feature.hook),
                        opens = true,
                        onClick = { onJump(i) },
                    )
                }
            }
        }
        Spacer(Modifier.height(Measure.section))
    }
}

/**
 * One feature: its hero on a plate of ruled paper, then the title, the hook, the steps to try it and the note. On
 * a wide landscape screen the hero takes the start half and the text the end half.
 */
@Composable
private fun FeaturePage(feature: Feature, index: Int, pager: PagerState, onOpen: (String) -> Unit) {
    val playing by remember { derivedStateOf { pager.settledPage == index } }
    val clock = rememberDemoClock(playing, feature.totalMs, feature.stillMs)
    val animate = rememberAnimationsEnabled()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val drift: () -> Float = {
        if (animate) pager.getOffsetDistanceInPages(index).coerceIn(-1f, 1f) * (if (rtl) -1f else 1f) else 0f
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp && maxWidth > maxHeight
        if (wide) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = Measure.gutter),
                horizontalArrangement = Arrangement.spacedBy(Measure.section),
            ) {
                HeroPlate(feature, clock, drift, Modifier.weight(1f).fillMaxHeight().padding(vertical = Measure.snug))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Words(feature, clock, onOpen) }
            }
        } else {
            val plate = (maxHeight * 0.3f).coerceIn(200.dp, 340.dp)
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Measure.gutter),
                ) {
                    HeroPlate(feature, clock, drift, Modifier.fillMaxWidth().heightIn(min = plate), fill = false)
                    Words(feature, clock, onOpen)
                }
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(Measure.section).background(
                        Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surface)),
                    ),
                )
            }
        }
    }
}

/**
 * The plate: ruled paper with a margin rule that draws down when the page arrives, and the hero on it. A screen
 * reader gets the alt text as one picture, touches do nothing, and text in the hero stops growing at 1.3 times.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HeroPlate(
    feature: Feature,
    clock: () -> Float,
    drift: () -> Float,
    modifier: Modifier = Modifier,
    fill: Boolean = true,
) {
    val density = LocalDensity.current
    val alt = stringResource(feature.alt)
    // On AMOLED the plate is the page's own black, so the rows and cards on it (raised above black, as everywhere
    // else) keep their edge; in the other modes it is the slightly raised paper it always was.
    val ground = MaterialTheme.colorScheme.let {
        if (it.background.luminance() < AMOLED_LUMINANCE) it.background else it.surfaceContainerLow
    }
    val lines = MaterialTheme.colorScheme.outlineVariant
    val margin = BeancountTheme.ledger.rule
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier
            .clip(BeanbookShape.Folio.single)
            .background(ground)
            .border(1.dp, lines, BeanbookShape.Folio.single)
            .drawWithCache {
                val step = 24.dp.toPx()
                val inset = 28.dp.toPx()
                onDrawBehind {
                    var y = step
                    while (y < size.height) {
                        drawRect(lines.copy(alpha = 0.5f), Offset(0f, y), Size(size.width, 1f))
                        y += step
                    }
                    val x = if (rtl) size.width - inset else inset
                    drawRect(margin, Offset(x, 0f), Size(2.dp.toPx(), size.height * clock.phase(0, Motion.RULE_MS)))
                }
            }
            .clearAndSetSemantics { contentDescription = alt },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, 1.3f))) {
            Box(
                (if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .padding(start = 40.dp, end = Measure.indent, top = Measure.section, bottom = Measure.section)
                    .graphicsLayer {
                        val d = drift()
                        translationX = d * size.width * 0.18f
                        alpha = 1f - abs(d) * 0.35f
                    },
                contentAlignment = Alignment.CenterStart,
            ) { feature.specimen(clock) }
        }
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
    }
}

/** The title, the hook, the steps to try, the note and the button, as one column. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Words(feature: Feature, clock: () -> Float, onOpen: (String) -> Unit) {
    Column(Modifier.padding(top = Measure.section), verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        Text(
            stringResource(feature.title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Text(stringResource(feature.hook), style = MaterialTheme.typography.bodyLarge)
        if (feature.steps.isNotEmpty()) {
            Text(
                stringResource(R.string.nf_try_it),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            feature.steps.forEachIndexed { i, step ->
                Step(i + 1, stringResource(step), feature.stepAt.getOrNull(i) ?: 0, clock)
            }
        }
        feature.note?.let { Note(stringResource(it)) }
        feature.open?.let { target ->
            openLabel(target)?.let { place ->
                OutlinedButton(onClick = { onOpen(target) }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.new_features_open_page, place))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.padding(start = Measure.snug),
                    )
                }
            }
        }
        Spacer(Modifier.height(Measure.section))
    }
}

/** A numbered step. Its number inks in, and a hairline draws under it, when the hero performs that step. */
@Composable
private fun Step(number: Int, text: String, at: Int, clock: () -> Float) {
    val animate = rememberAnimationsEnabled()
    val inked by animateFloatAsState(
        if (clock.reached(at)) 1f else 0f,
        animationSpec = if (animate) tween(Motion.RULE_MS, easing = Motion.enter) else snap(),
        label = "step",
    )
    val outline = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.drawBehind {
            val y = size.height - 1.dp.toPx()
            drawRect(outline, Offset(0f, y), Size(size.width, 1f))
            drawRect(ink, Offset(0f, y), Size(size.width * inked, 1f))
        }.padding(bottom = Measure.snug),
        horizontalArrangement = Arrangement.spacedBy(Measure.gap),
    ) {
        Text(
            "$number",
            style = LedgerType.source,
            color = androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.outline, ink, inked),
            modifier = Modifier.width(Measure.indent).clearAndSetSemantics {},
        )
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

/** What must not be missed, behind the margin rule. */
@Composable
private fun Note(text: String) {
    val rule = BeancountTheme.ledger.rule
    Column(
        Modifier.fillMaxWidth().drawBehind { drawRect(rule, Offset.Zero, Size(2.dp.toPx(), size.height)) }
            .padding(start = Measure.indent),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            stringResource(R.string.nf_good_to_know),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A background this dark is the AMOLED black. */
private const val AMOLED_LUMINANCE = 0.002f
