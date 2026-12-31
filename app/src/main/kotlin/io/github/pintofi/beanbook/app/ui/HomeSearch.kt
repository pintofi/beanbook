package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExpandedFullScreenContainedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberContainedSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.JournalEntry
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import kotlinx.coroutines.launch

/**
 * Home's search: a pill that opens a full-screen box over the entries. What is typed here stays here, so
 * the cards underneath are never narrowed by words the person can no longer see.
 */
@Composable
internal fun HomeSearch(
    ledger: LedgerSnapshot,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier,
    onOpenEntry: (JournalEntry) -> Unit,
) {
    val scope = rememberCoroutineScope()
    SearchPill(
        modifier = modifier,
        describe = stringResource(R.string.search_entries_describe),
        placeholder = stringResource(R.string.search_entries),
    ) { query, close ->
        val (found, months) = rememberSearched(ledger.journal.size, ledger.journal, query) {
            val listed = ledger.journal.filterNot { it.addedByFilter }
            val hits = if (query.isBlank()) listed else listed.filter { it.matches(query) }
            hits to headingRuns(hits)
        }
        if (found.isEmpty()) {
            NoMatch(stringResource(R.string.no_entries_match))
        }
        val list = rememberLazyListState()
        Box {
            SearchResults(list, bar = months.size < SCROLLER_MONTHS) {
                months.forEach { run ->
                    stickyHeader {
                        MonthHeading(run.first(), background = LocalHeadingFill.current)
                    }
                    itemsIndexed(run) { index, entry ->
                        EntryRow(
                            entry,
                            hideAmounts,
                            onOpen = {
                                scope.launch {
                                    close()
                                    onOpenEntry(it)
                                }
                            },
                            format = ledger.format,
                            modifier = Modifier.resultRow(index, run.size),
                        )
                    }
                }
            }
            MonthScroller(list, months, headers = 0, modifier = Modifier.matchParentSize())
        }
    }
}

/** What a search found, as one group of rows with seams between them. [bar] is off where the caller draws its own. */
@Composable
internal fun SearchResults(
    list: LazyListState = rememberLazyListState(),
    bar: Boolean = true,
    rows: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = list,
        // The top gap is outside the list, or rows would show in it above a heading stuck there.
        modifier = Modifier.fillMaxWidth().clearFocusOnBlankTap().padding(top = Measure.gap)
            .then(if (bar) Modifier.scrollbar(list) else Modifier),
        contentPadding = PaddingValues(start = Measure.gutter, end = Measure.gutter, bottom = Measure.gap),
        verticalArrangement = Arrangement.spacedBy(Measure.seam),
        content = rows,
    )
}

/** Row [index] of [count] in a group of search results. */
@Composable
internal fun Modifier.resultRow(index: Int, count: Int): Modifier =
    clip(BeanbookShape.Folio.at(index, count))
        // A step above the contained search page, which is itself a container colour.
        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        .padding(horizontal = Measure.snug)

/** Nothing found, said the way the other empty places say it. */
@Composable
internal fun NoMatch(title: String) {
    EmptyState(
        title = title,
        detail = stringResource(R.string.search_try_fewer),
        art = EmptyArt.SEARCH,
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Measure.gutter),
    )
}

/** What a heading stuck in a search fills itself with: the colour of the search's surface. */
private val LocalHeadingFill = compositionLocalOf { Color.Transparent }

/** A search pill that opens a full-screen search, with [results] for what is typed under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchPill(
    modifier: Modifier = Modifier,
    describe: String,
    placeholder: String,
    results: @Composable ColumnScope.(query: String, close: suspend () -> Unit) -> Unit,
) {
    val state = rememberContainedSearchBarState()
    // The Expressive "contained" style: a filled field on the page, with no divider under it.
    // White on the page while closed, like the cards under it.
    val contained = SearchBarDefaults.containedColors(state)
    val white = folioContainer()
    // Blended by how far it is open: switched at once, the whole page flashed white as Back was let go.
    val open = state.progress.coerceIn(0f, 1f)
    val field = lerp(white, contained.inputFieldColors.unfocusedContainerColor, open)
    val colors = contained.copy(
        containerColor = lerp(white, SearchBarDefaults.fullScreenContainedSearchBarColor, open),
        inputFieldColors = contained.inputFieldColors.copy(
            focusedContainerColor = field,
            unfocusedContainerColor = field,
        ),
    )
    val text = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    val back = stringResource(R.string.close_search)
    val clear = stringResource(R.string.clear_search)
    // What was typed goes with the search it belonged to: the closed pill says what it searches.
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SearchBarValue.Collapsed) text.clearText()
    }
    val input = @Composable {
        val open = state.targetValue == SearchBarValue.Expanded
        SearchBarDefaults.InputField(
            textFieldState = text,
            searchBarState = state,
            colors = colors.inputFieldColors,
            onSearch = {},
            modifier = Modifier.semantics { contentDescription = describe },
            placeholder = { Text(placeholder, maxLines = 1) },
            leadingIcon = {
                if (open) {
                    IconButton(
                        onClick = { scope.launch { state.animateToCollapsed() } },
                        modifier = Modifier.semantics { contentDescription = back },
                        shapes = IconButtonDefaults.shapes(),
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                } else {
                    Icon(Icons.Filled.Search, contentDescription = null)
                }
            },
            trailingIcon = if (text.text.isEmpty()) {
                null
            } else {
                {
                    IconButton(
                        onClick = { text.clearText() },
                        modifier = Modifier.semantics { contentDescription = clear },
                        shapes = IconButtonDefaults.shapes(),
                    ) { Icon(Icons.Filled.Close, contentDescription = null) }
                }
            },
        )
    }
    SearchBar(state = state, inputField = input, modifier = modifier, colors = colors)

    ExpandedFullScreenContainedSearchBar(
        state = state,
        inputField = input,
        colors = colors,
    ) {
        // Headings take the colour of the surface under them, which changes as the search closes.
        CompositionLocalProvider(LocalHeadingFill provides colors.containerColor) {
            results(text.text.toString()) { state.animateToCollapsed() }
        }
    }
}
