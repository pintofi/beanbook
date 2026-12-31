package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.nonInteractiveScrollbar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Scrolls up and down and shows how far, with Material's scroll bar. In this order, or the bar scrolls away. */
@Composable
internal fun Modifier.scrollsWithBar(state: ScrollState = rememberScrollState(), enabled: Boolean = true): Modifier =
    scrollbar(state).verticalScroll(state, enabled)

/** The same bar for a list that scrolls itself. It only shows the place; it cannot be dragged. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Modifier.scrollbar(state: ScrollableState): Modifier {
    val indicator = state.scrollIndicatorState ?: return this
    return nonInteractiveScrollbar(indicator, Orientation.Vertical)
}
