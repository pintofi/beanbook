package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.JournalEntry
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import kotlinx.coroutines.launch

/**
 * Home's search: an icon that opens a full-screen box over the entries. What is typed here stays here, so
 * the cards underneath are never narrowed by words the person can no longer see.
 */
@Composable
internal fun HomeSearch(ledger: LedgerSnapshot, hideAmounts: Boolean, onOpenEntry: (JournalEntry) -> Unit) {
    val scope = rememberCoroutineScope()
    SearchIcon(
        describe = stringResource(R.string.search_entries_describe),
        placeholder = stringResource(R.string.search_entries),
    ) { query, close ->
        val found = rememberSearched(ledger.journal.size, ledger.journal, query) {
            if (query.isBlank()) ledger.journal else ledger.journal.filter { it.matches(query) }
        }
        if (found.isEmpty()) {
            Text(
                stringResource(R.string.no_entries_match),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(Measure.gutter),
            )
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(found) { entry ->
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
                    modifier = Modifier.padding(horizontal = Measure.gutter),
                )
            }
        }
    }
}

/** An icon that opens a full-screen search box, with [results] for what is typed under it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchIcon(
    describe: String,
    placeholder: String,
    results: @Composable ColumnScope.(query: String, close: suspend () -> Unit) -> Unit,
) {
    val state = rememberSearchBarState()
    val text = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    val back = stringResource(R.string.close_search)
    val clear = stringResource(R.string.clear_search)
    IconButton(
        onClick = {
            text.clearText()
            scope.launch { state.animateToExpanded() }
        },
        modifier = Modifier.semantics { contentDescription = describe },
        shapes = IconButtonDefaults.shapes(),
    ) { Icon(Icons.Filled.Search, contentDescription = null) }

    ExpandedFullScreenSearchBar(
        state = state,
        inputField = {
            SearchBarDefaults.InputField(
                textFieldState = text,
                searchBarState = state,
                onSearch = {},
                placeholder = { Text(placeholder) },
                leadingIcon = {
                    IconButton(
                        onClick = { scope.launch { state.animateToCollapsed() } },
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
        },
    ) {
        results(text.text.toString()) { state.animateToCollapsed() }
    }
}
