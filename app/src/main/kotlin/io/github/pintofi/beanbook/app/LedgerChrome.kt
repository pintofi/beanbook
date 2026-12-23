package io.github.pintofi.beanbook.app

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationItemColors
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pintofi.beanbook.app.ui.LedgerHairline
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled

// The app's chrome around the destinations: the bar, the rail, and the add button
//. Split out of LedgerApp.kt and AppChrome.kt so the shell
// stays a list of decisions rather than a wall of components.

/**
 * A destination's label, which never clips.
 *
 * At 200% text the bar used to become a scrolling row of words with no icons, and "More" was
 * cut to "M" (device audit 2026-10-10). Now every destination keeps its icon, and its label is
 * capped at one and a half times its normal size and then shrunk, if it still has to be, to fit
 * the width its item has: five words that all fit beat five that do not.
 */
@Composable
private fun DestinationLabel(text: String) {
    val scale = LocalDensity.current.fontScale
    val base = MaterialTheme.typography.labelMedium.fontSize.value
    // In sp, which the system multiplies by the font scale again: so this is the size that,
    // once scaled, is at most LABEL_SCALE_CAP times the label's normal size.
    val capped = base * minOf(scale, LABEL_SCALE_CAP) / scale
    Text(
        text,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelMedium,
        autoSize = TextAutoSize.StepBased(
            minFontSize = (capped * LABEL_MIN_FRACTION).sp,
            maxFontSize = capped.sp,
            stepSize = 0.5.sp,
        ),
    )
}

/** How far a destination label grows with the system font before it stops. */
private const val LABEL_SCALE_CAP = 1.5f

/** How far it may then shrink to fit a narrow item. */
private const val LABEL_MIN_FRACTION = 0.7f

/** The bar's and the rail's colours: a pill behind the chosen destination's icon. */
@Composable
private fun destinationColours(): NavigationItemColors = ShortNavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedTextColorTopIconPosition = MaterialTheme.colorScheme.onSurface,
    // Beside the icon, the words sit inside the pill.
    selectedTextColorStartIconPosition = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedIndicatorColor = MaterialTheme.colorScheme.secondaryContainer,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/**
 * The destination bar on a phone: Material 3 Expressive's short bar, on the band.
 *
 * The footer rule: a hairline above it, no shadow. Nothing is selected while the entry
 * form is open: the form is not a destination.
 */
@Composable
internal fun LedgerBottomBar(selected: Surface, adding: Boolean, onSelect: (Surface) -> Unit) {
    Column {
        LedgerHairline()
        ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            Surface.entries.forEach { surface ->
                val chosen = !adding && selected == surface
                ShortNavigationBarItem(
                    selected = chosen,
                    onClick = { onSelect(surface) },
                    icon = { Icon(surface.icon, contentDescription = null) },
                    label = { DestinationLabel(surface.label) },
                    colors = destinationColours(),
                    // No contentDescription: the label supplies one, and setting both made
                    // TalkBack say "Reports, Reports" on every destination.
                )
            }
        }
    }
}

/**
 * The navigation rail, for windows too wide for a bottom bar, with the add button in its header
 *: in landscape the floating button sat in the far corner, a hand's width
 * from the content it adds to; on the rail it is beside the destinations, where a hand already is.
 *
 * The wide rail has no scrolling of its own, so a short window keeps the narrow one, which scrolls.
 */
@Composable
internal fun LedgerNavigationRail(
    selected: Surface,
    adding: Boolean,
    showAdd: Boolean,
    onAdd: () -> Unit,
    onSelect: (Surface) -> Unit,
) {
    val window = LocalConfiguration.current
    if (window.screenHeightDp >= WIDE_RAIL_MIN_HEIGHT_DP) {
        WideRail(selected, adding, showAdd, window.screenWidthDp >= EXPANDED_RAIL_MIN_WIDTH_DP, onAdd, onSelect)
        return
    }
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        header = {
            if (showAdd) {
                FloatingActionButton(
                    onClick = onAdd,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    elevation = FloatingActionButtonDefaults.loweredElevation(),
                    modifier = Modifier.padding(vertical = 4.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.add_an_entry))
                }
            }
        },
    ) {
        // Scrolls when the window is shorter than the rail, so no destination is ever out of
        // reach. On a phone in landscape -- about 410dp tall -- the add button leaves the
        // rail for the corner of the page ([railHoldsAdd]), and the five destinations fit.
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        Surface.entries.forEach { surface ->
            val chosen = !adding && selected == surface
            NavigationRailItem(
                selected = chosen,
                onClick = { onSelect(surface) },
                icon = { Icon(surface.icon, contentDescription = null) },
                label = { DestinationLabel(surface.label) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        }
    }
}

/** The Expressive rail: icons over words, or, on an expanded window, a wider one with the words beside. */
@Composable
private fun WideRail(
    selected: Surface,
    adding: Boolean,
    showAdd: Boolean,
    expanded: Boolean,
    onAdd: () -> Unit,
    onSelect: (Surface) -> Unit,
) {
    val value = if (expanded) WideNavigationRailValue.Expanded else WideNavigationRailValue.Collapsed
    val state = rememberWideNavigationRailState(initialValue = value)
    val motion = LocalMotionEnabled.current
    // The remembered state outlives a resize or a turn, so it is brought to the window's width.
    LaunchedEffect(value, motion) {
        when {
            !motion -> state.snapTo(value)
            expanded -> state.expand()
            else -> state.collapse()
        }
    }
    WideNavigationRail(
        state = state,
        colors = WideNavigationRailDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        header = {
            if (showAdd) {
                Box(Modifier.padding(start = 20.dp)) { AddEntryButton(onClick = onAdd, collapsed = !expanded) }
            }
        },
    ) {
        Surface.entries.forEach { surface ->
            WideNavigationRailItem(
                selected = !adding && selected == surface,
                onClick = { onSelect(surface) },
                icon = { Icon(surface.icon, contentDescription = null) },
                label = {
                    if (expanded) Text(surface.label, maxLines = 1) else DestinationLabel(surface.label)
                },
                railExpanded = expanded,
                colors = destinationColours(),
            )
        }
    }
}

private const val WIDE_RAIL_MIN_HEIGHT_DP = 600
private const val EXPANDED_RAIL_MIN_WIDTH_DP = 840

/**
 * Whether the rail has room for the add button above its five destinations. Below about
 * 480dp of height -- a phone on its side -- it does not: "More" was pushed off the bottom and
 * "Reports" lost its icon. There the button floats in the page's corner, as on a phone held
 * upright.
 */
@Composable
internal fun railHoldsAdd(): Boolean =
    androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= SHORT_RAIL_DP

/**
 * Whether the page's name is set large: More, and the pages under it that are only read. Not in a short
 * window or at large text, where the title would take the room of the page.
 */
@Composable
internal fun hasLargeTitle(selected: Surface, adding: Boolean, section: MoreSection?): Boolean {
    val page = selected == Surface.MORE && !adding && section in LARGE_TITLES
    return railHoldsAdd() && LocalDensity.current.fontScale <= LARGE_TITLE_TEXT_CAP && page
}

/** Null is More itself. */
private val LARGE_TITLES = setOf(null, MoreSection.LICENCES, MoreSection.ABOUT)
private const val LARGE_TITLE_TEXT_CAP = 1.3f

/** The window height below which the add button leaves the rail. */
private const val SHORT_RAIL_DP = 480

/**
 * Whether the page under the add button is being scrolled down.
 *
 * Read from the scroll every surface already dispatches, at the shell, so no screen has to
 * report it: a finger moving the page up -- reading further down -- shrinks the button to its icon,
 * and the smallest move back spreads it again. The wide button covered the last figures on a page
 * while the page moved under it (device audit 2026-10-10); as an icon it covers little of them.
 */
@Stable
internal class ActionScroll : NestedScrollConnection {
    var readingOn by mutableStateOf(false)
        private set

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Only a scroll that moved something counts: a fling against the end of the list, or
        // a drag on a page too short to scroll, should not hide the button forever.
        if (consumed.y < -SCROLL_SLOP) readingOn = true
        if (consumed.y > SCROLL_SLOP) readingOn = false
        // A pull downwards that the page has no room for -- at the top of a list, or on a page
        // opened after the button stepped aside (an entry page closing back to the Journal) --
        // also brings it back, so it is never hidden with no scroll left to recall it.
        if (available.y > SCROLL_SLOP && source == NestedScrollSource.UserInput) readingOn = false
        return Offset.Zero
    }

    /** A new destination starts with the button in view. */
    fun reset() {
        readingOn = false
    }

    private companion object {
        const val SCROLL_SLOP = 1f
    }
}

/**
 * The add button: "New entry", with its icon, extended where there is room for the words and
 * a plain round button where there is not (200% text) or while the page is read downwards.
 */
@Composable
internal fun AddEntryButton(onClick: () -> Unit, collapsed: Boolean = false) {
    val roomForWords = LocalDensity.current.fontScale <= 1.3f && !collapsed
    ExtendedFloatingActionButton(
        onClick = onClick,
        expanded = roomForWords,
        icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
        text = { Text(stringResource(R.string.new_entry), maxLines = 1) },
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        // The description is on the button because the label is not always shown; without it
        // the round form is an unnamed button to a screen reader.
        modifier = Modifier.semantics { contentDescription = "Add an entry" },
    )
}

/**
 * Calls [release] on a tap that nothing beneath took: a tap on blank page, not on a
 * control. `detectTapGestures` waits for an unconsumed press, and a button, a field, a chip or
 * a clickable row consumes its own, so taps on those never reach here; a scroll is a drag, not a
 * tap, and does not either.
 */
internal fun Modifier.releaseFocusOnBlankTap(release: () -> Unit): Modifier =
    this.then(
        Modifier.pointerInput(Unit) {
            detectTapGestures(onTap = { release() })
        },
    )

/** The key a page's kept state is filed under: a destination, or a More section within it. */
internal fun pageKey(surface: Surface, section: MoreSection? = null): String =
    if (section == null) "page:${surface.name}" else "page:${surface.name}:${section.name}"

/**
 * [content] with its remembered-and-saved state -- scroll positions, list positions -- filed
 * under [key] in [pages], so it comes back when the page does. A null key keeps nothing.
 */
@Composable
internal fun KeptPage(
    pages: androidx.compose.runtime.saveable.SaveableStateHolder,
    key: String?,
    content: @Composable () -> Unit,
) {
    if (key == null) content() else pages.SaveableStateProvider(key, content)
}
