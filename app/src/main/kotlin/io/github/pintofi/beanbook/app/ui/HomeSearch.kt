package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberContainedSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.FullPage
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.TRAVEL_MS
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.opensPage
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.JournalEntry
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import kotlinx.coroutines.delay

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
                        MonthHeading(run.first(), background = SearchBarDefaults.fullScreenContainedSearchBarColor)
                    }
                    itemsIndexed(run) { index, entry ->
                        EntryRow(
                            entry,
                            hideAmounts,
                            onOpen = { close { onOpenEntry(it) } },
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

/**
 * A search pill that opens a full-screen search, with [results] for what is typed under it. The search is a
 * page like any other: the pill turns into it, and Back turns it into the pill again. [results] leaves it
 * with `close`, which runs what it is given once the page has gone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchPill(
    modifier: Modifier = Modifier,
    describe: String,
    placeholder: String,
    results: @Composable ColumnScope.(query: String, close: (then: () -> Unit) -> Unit) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val text = rememberTextFieldState()
    // White on the page, like the cards under it.
    val white = folioContainer()
    Surface(
        shape = RoundedCornerShape(PILL_CORNER),
        color = white,
        modifier = modifier.fillMaxWidth().opensPage(white, PILL_CORNER),
    ) {
        Box {
            PillFace(placeholder)
            // Over the face, so a tap opens the search and never reaches the field under it.
            Box(
                Modifier.matchParentSize().then(
                    if (open) {
                        Modifier
                    } else {
                        Modifier.clickable(role = Role.Button) { open = true }.semantics {
                            contentDescription = describe
                            this.text = AnnotatedString(placeholder)
                        }
                    },
                ),
            )
        }
    }
    if (open) {
        var then by remember { mutableStateOf<(() -> Unit)?>(null) }
        FullPage(
            // What was typed goes with the search it belonged to: the closed pill says what it searches.
            onDismiss = {
                open = false
                text.clearText()
                then?.invoke()
            },
        ) { close ->
            Surface(color = SearchBarDefaults.fullScreenContainedSearchBarColor, modifier = Modifier.fillMaxSize()) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                    SearchField(text, describe, placeholder, onBack = close)
                    results(text.text.toString()) {
                        then = it
                        close()
                    }
                }
            }
        }
    }
}

/**
 * What a closed pill shows: Material's own search field, so its insets and its height with large text are
 * Material's. It is only looked at: it takes no focus and says nothing to a screen reader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PillFace(placeholder: String) {
    val state = rememberContainedSearchBarState()
    Box(Modifier.clearAndSetSemantics {}) {
        SearchBarDefaults.InputField(
            textFieldState = rememberTextFieldState(),
            searchBarState = state,
            // The pill under it is the colour; the field's own fill would grey it.
            colors = SearchBarDefaults.containedColors(state).inputFieldColors.copy(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
            ),
            onSearch = {},
            modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false },
            placeholder = { Text(placeholder, maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        )
    }
}

/** The field at the top of an open search, with the way back and a way to empty it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchField(text: TextFieldState, describe: String, placeholder: String, onBack: () -> Unit) {
    val state = rememberContainedSearchBarState(initialValue = SearchBarValue.Expanded)
    val colors = SearchBarDefaults.containedColors(state)
    val focus = remember { FocusRequester() }
    // Once the page has arrived: opening it clears focus, and the keyboard would cover the movement.
    LaunchedEffect(Unit) {
        delay(TRAVEL_MS.toLong())
        focus.requestFocus()
    }
    val back = stringResource(R.string.close_search)
    val clear = stringResource(R.string.clear_search)
    SearchBarDefaults.InputField(
        textFieldState = text,
        searchBarState = state,
        colors = colors.inputFieldColors,
        onSearch = {},
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = Measure.gutter, vertical = Measure.snug)
            .focusRequester(focus)
            .semantics { contentDescription = describe },
        placeholder = { Text(placeholder, maxLines = 1) },
        leadingIcon = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = back },
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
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

/** Half the pill's height, so its ends are round, both at rest and as the page returns into it. */
private val PILL_CORNER = 28.dp
