package io.github.pintofi.beanbook.app.about

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.DialogProperties
import io.github.pintofi.beanbook.app.MoreSection
import io.github.pintofi.beanbook.app.route
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.Surface as AppSurface
import io.github.pintofi.beanbook.app.ui.RollingFigure
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import io.github.pintofi.beanbook.app.ui.theme.rememberAnimationsEnabled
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

/**
 * The features new in this minor release, full screen, one page each. Skip is at the top end of every page,
 * the last included; Back and Next sit below. Swiping turns pages, and system Back steps one page back and
 * closes from the first. A feature with an [Feature.open] target has a button that closes this and goes there.
 *
 * [rollFrom] is the minor line last seen, so that when this opens by itself the version rolls on from it; a
 * replay from About passes null.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NewFeaturesScreen(
    version: String,
    features: List<Feature>,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
    rollFrom: String? = null,
) {
    val pager = rememberPagerState { features.size }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val last = page >= features.lastIndex
    val line = version.substringBeforeLast('.')
    val title = stringResource(R.string.new_features_title, line)
    val progress = stringResource(R.string.tour_progress, page + 1, features.size)
    val goBack: () -> Unit = { if (page > 0) scope.launch { pager.animateScrollToPage(page - 1) } else onClose() }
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
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.safeDrawingPadding().readableMeasureCentred().semantics { paneTitle = title },
            ) {
                TopBar(page, features.size, onClose)
                Column(Modifier.weight(1f)) {
                    Header(line, rollFrom)
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier.weight(1f).semantics {
                            stateDescription = progress
                        },
                        beyondViewportPageCount = 0,
                    ) { index -> FeaturePage(features[index], onOpen) }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Measure.gutter, vertical = Measure.snug),
                    horizontalArrangement = Arrangement.spacedBy(Measure.snug, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(Measure.snug),
                ) {
                    if (page > 0) OutlinedButton(onClick = goBack) { Text(stringResource(R.string.tour_previous)) }
                    Button(
                        onClick = { if (last) onClose() else scope.launch { pager.animateScrollToPage(page + 1) } },
                    ) {
                        AnimatedContent(last, label = "next") { done ->
                            Text(stringResource(if (done) R.string.done else R.string.tour_next))
                        }
                    }
                }
            }
        }
    }
}

/** The folio number and its hairline at the start, Skip at the end. */
@Composable
private fun TopBar(page: Int, count: Int, onSkip: () -> Unit) {
    val animate = rememberAnimationsEnabled()
    val skipDescription = stringResource(R.string.new_features_skip_describe)
    Column(Modifier.padding(horizontal = Measure.gutter)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (count > 1) "${page + 1} / $count" else "",
                style = LedgerType.source,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).clearAndSetSemantics {},
            )
            OutlinedButton(
                onClick = onSkip,
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = skipDescription },
            ) { Text(stringResource(R.string.new_features_skip)) }
        }
        if (count > 1) {
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(count) { i ->
                    val color by animateColorAsState(
                        if (i <= page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        animationSpec = if (animate) tween(300) else snap(),
                        label = "segment",
                    )
                    Box(Modifier.weight(1f).height(2.dp).background(color))
                }
            }
        }
    }
}

/** "New in 1.1", the version rolling on from the line last seen when this opens by itself. */
@Composable
private fun Header(line: String, rollFrom: String?) {
    val style = MaterialTheme.typography.labelLarge
    val color = MaterialTheme.colorScheme.primary
    Row(
        Modifier.padding(horizontal = Measure.gutter, vertical = Measure.snug),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rollFrom == null) {
            Text(stringResource(R.string.new_features_title, line), style = style, color = color)
        } else {
            Text(stringResource(R.string.new_features_lead) + " ", style = style, color = color)
            RollingFigure(line, style, color = color, rollInFrom = rollFrom)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FeaturePage(feature: Feature, onOpen: (String) -> Unit) {
    val fade = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Measure.gutter),
            verticalArrangement = Arrangement.spacedBy(Measure.gap),
        ) {
            Specimen(stringResource(feature.alt), feature.specimen)
            Text(
                stringResource(feature.title),
                style = MaterialTheme.typography.titleLargeEmphasized,
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Text(stringResource(feature.body), style = MaterialTheme.typography.bodyLarge)
            feature.open?.let { target ->
                openLabel(target)?.let { place ->
                    OutlinedButton(onClick = { onOpen(target) }) {
                        Text(stringResource(R.string.new_features_open_page, place))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.padding(start = Measure.snug),
                        )
                    }
                }
            }
            Box(Modifier.height(Measure.section))
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(Measure.section)
                .background(Brush.verticalGradient(listOf(Color.Transparent, fade))),
        )
    }
}

/**
 * The picture of a feature: the feature itself, drawn small with invented values. A screen reader gets [alt] as
 * one picture, touches do nothing, and text in it stops growing at 1.3 times (the text around it does not).
 */
@Composable
private fun Specimen(alt: String, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.4f).dp
    val rule = MaterialTheme.colorScheme.primary
    val rtl = LocalConfiguration.current.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
    Box(
        Modifier.fillMaxWidth().heightIn(max = maxHeight).aspectRatio(1.6f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .drawBehind {
                val bar = 3.dp.toPx()
                drawRect(rule, topLeft = Offset(if (rtl) size.width - bar else 0f, 0f), size = Size(bar, size.height))
            }
            .clearAndSetSemantics { contentDescription = alt },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, 1.3f))) {
            content()
        }
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
    }
}
