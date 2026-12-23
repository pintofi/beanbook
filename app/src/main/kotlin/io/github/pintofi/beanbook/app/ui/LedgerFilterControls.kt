package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.EntryFilter
import io.github.pintofi.beanbook.core.domain.matchCount
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.AccountSuggestions
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import io.github.pintofi.beanbook.core.domain.ViewRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The filters Home, Journal and Balances share, written once: the Filters button, the sheet it
 * opens (period, text, tags and links, amount and account), and the search box beside it. Period, text, tags and
 * amounts are asked of Fava in the engine; the search and the account name narrow what is listed.
 */

/** How many of the filters in the sheet are on: period, text, tags, amounts (one), payee and account. */
@Composable
internal fun activeFilterCount(): Int {
    val filter = ledgerFilter().filter
    val view = filter.view
    return listOf(
        view.time, view.text, view.tags, view.amount, filter.account, filter.payee,
    ).count { it.isNotBlank() }
}

/** Tags and links the ledger has, as Fava's filter bar takes them: `#trip` and `^invoice-4411`. */
@Composable
internal fun offeredTags(snapshot: LedgerSnapshot?, given: List<String>? = null): List<String> =
    given ?: remember(snapshot?.journal) {
        snapshot?.journal.orEmpty().let { journal ->
            journal.flatMap { it.tags }.distinct().sorted().map { "#$it" } +
                journal.flatMap { it.links }.distinct().sorted().map { "^$it" }
        }
    }

/** The payees the ledger has, most recent first, each once. */
@Composable
internal fun offeredPayees(snapshot: LedgerSnapshot?): List<String> =
    remember(snapshot?.journal) {
        snapshot?.journal.orEmpty().mapNotNull { it.payee?.takeIf(String::isNotBlank) }.distinct()
    }

private val SEARCH_MIN_WIDTH = 160.dp

/**
 * The search box, the Filters button beside it, what is on, and the period: the top of Home and
 * Journal. Balances has its own box (it searches accounts) and uses the same button, line and sheet.
 */
@Composable
internal fun EntryFilterBar(
    snapshot: LedgerSnapshot?,
    modifier: Modifier = Modifier,
    inset: Dp = Measure.gutter,
    tagSuggestions: List<String>? = null,
    /** False while a list scrolled down wants the room; the chips of what is on stay. */
    showRow: Boolean = true,
    onRowFocus: (Boolean) -> Unit = {},
    /** In place of the search box, where a screen searches its own way. */
    search: (@Composable () -> Unit)? = null,
    /** Whether the sheet may say how many entries it will show: only over a list of them that nothing else narrows. */
    countable: Boolean = false,
) {
    val shared = ledgerFilter()
    val query = shared.filter.query
    var filtering by rememberSaveable { mutableStateOf(false) }
    val clearSearch = stringResource(R.string.clear_search)
    val searchDescribed = stringResource(R.string.search_entries_describe)
    Column(modifier = modifier) {
        // At large text the search box keeps its width and Filters moves to the line below.
        val searchMinWidth = SEARCH_MIN_WIDTH * LocalDensity.current.fontScale
        LedgerReveal(visible = showRow) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onRowFocus(it.hasFocus) }
                    .padding(horizontal = inset, vertical = Measure.snug),
                horizontalArrangement = Arrangement.spacedBy(Measure.snug),
                // The search icon is shorter than Filters; the text box is lined up by the padding below.
                itemVerticalAlignment = if (search == null) Alignment.Top else Alignment.CenterVertically,
            ) {
                if (search != null) {
                    search()
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = shared::setQuery,
                        label = { Text(stringResource(R.string.search_entries)) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        // Null when empty: an empty slot still takes its width from the label.
                        trailingIcon = if (query.isEmpty()) {
                            null
                        } else {
                            {
                                IconButton(
                                    onClick = { shared.setQuery("") },
                                    modifier = Modifier.semantics { contentDescription = clearSearch },
                                    shapes = IconButtonDefaults.shapes(),
                                ) { Icon(Icons.Filled.Close, contentDescription = null) }
                            }
                        },
                        shape = BeanbookShape.control,
                        modifier = Modifier
                            .weight(1f)
                            .width(searchMinWidth)
                            .semantics { contentDescription = searchDescribed },
                    )
                }
                FiltersButton(
                    active = activeFilterCount(),
                    onClick = { filtering = true },
                    // Lined up with the field's box, under the floating label's notch.
                    modifier = Modifier.padding(top = if (search == null) Measure.snug else 0.dp),
                )
            }
        }
        LedgerFilterBar(inset = inset)
    }
    if (filtering) {
        FiltersSheet(
            view = shared.filter.view,
            onView = shared::setView,
            account = shared.filter.account,
            onAccount = shared::setAccount,
            payee = shared.filter.payee,
            onPayee = shared::setPayee,
            payeeSuggestions = offeredPayees(snapshot),
            tagSuggestions = offeredTags(snapshot, tagSuggestions),
            accountSuggestions = snapshot?.accounts.orEmpty().map { it.name },
            onDismiss = { filtering = false },
            countable = countable,
        )
    }
}

/**
 * The button that opens the period and tag filters, saying how many are on.
 *
 * Tonal while any is on, outlined while none is, and the count is in the words as well as on
 * the badge: "Filters, 2 on".
 */
@Composable
internal fun FiltersButton(active: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val describe = if (active == 0) "Filters: period, text, tags, amount and account" else "Filters, $active on"
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Filled.Tune,
            contentDescription = null,
            modifier = Modifier.padding(end = Measure.tight),
        )
        Text(if (active == 0) "Filters" else "Filters · $active")
    }
    if (active == 0) {
        androidx.compose.material3.OutlinedButton(
            onClick = onClick,
            shape = io.github.pintofi.beanbook.app.ui.theme.BeanbookShape.control,
            modifier = modifier
                .heightIn(min = 56.dp)
                .semantics { contentDescription = describe },
            content = content,
        )
    } else {
        androidx.compose.material3.FilledTonalButton(
            onClick = onClick,
            shape = io.github.pintofi.beanbook.app.ui.theme.BeanbookShape.control,
            modifier = modifier
                .heightIn(min = 56.dp)
                .semantics { contentDescription = describe },
            content = content,
        )
    }
}

/**
 * Every filter, in one sheet: the same on Home, Journal and Balances. Period, text, tags and links and an amount
 * range are asked of Fava in the engine and applied when the sheet closes, because a half-typed filter such as
 * `#trip,` is an error until it is finished. The account name narrows what is listed.
 */
@OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
)
@Composable
internal fun FiltersSheet(
    view: ViewRequest,
    onView: (ViewRequest) -> Unit,
    account: String,
    onAccount: (String) -> Unit,
    payee: String,
    onPayee: (String) -> Unit,
    payeeSuggestions: List<String>,
    tagSuggestions: List<String>,
    accountSuggestions: List<String>,
    onDismiss: () -> Unit,
    countable: Boolean = false,
    /** False draws the content with no sheet window around it, for the screenshot tests. */
    asSheet: Boolean = true,
) {
    var draft by rememberSaveable(stateSaver = ViewRequestSaver) { mutableStateOf(view) }
    var accountDraft by rememberSaveable { mutableStateOf(account) }
    var payeeDraft by rememberSaveable { mutableStateOf(payee) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val trimmed = {
        draft.copy(
            time = draft.time.trim(), text = draft.text.trim(), tags = draft.tags.trim(),
            amount = draft.amount.trim(),
        )
    }
    val shared = ledgerFilter()
    val typed = EntryFilter(shared.filter.query, accountDraft.trim(), trimmed(), payeeDraft.trim())
    // Off the main thread, as a long ledger takes more than a frame. A number for other inputs is never shown.
    val inputs = Triple(typed, shared.whole.takeIf { countable }, shared.answer)
    val counted by produceState<Pair<Any, Int?>?>(null, inputs) {
        value = inputs to withContext(Dispatchers.Default) { inputs.second?.matchCount(typed, inputs.third) }
    }
    val count = counted?.takeIf { it.first == inputs }?.second
    val close = {
        onView(trimmed())
        onAccount(accountDraft.trim())
        onPayee(payeeDraft.trim())
        onDismiss()
    }
    if (picking) {
        PeriodPickerDialog(
            today = java.time.LocalDate.now(),
            onPick = { picked ->
                draft = draft.copy(time = picked)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
    val content: @Composable () -> Unit = {
        Column(modifier = Modifier.navigationBarsPadding()) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .androidxVerticalScroll()
                .padding(horizontal = Measure.gutter)
                .padding(bottom = Measure.section),
            verticalArrangement = Arrangement.spacedBy(Measure.snug),
        ) {
            Text(
                "Filters",
                style = MaterialTheme.typography.titleLargeEmphasized,
                modifier = Modifier.semantics { heading() },
            )
            FolioNote("Home, Journal and Balances share these filters.")
            FolioHeading("Period")
            PeriodChips(draft.time) { draft = draft.copy(time = it) }
            FilterField(
                value = draft.time,
                onValueChange = { draft = draft.copy(time = it) },
                label = stringResource(R.string.time),
                describe = "Filter by period",
                placeholder = "2020-03",
            )
            OutlinedButton(
                onClick = { picking = true },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.period_pick)) }
            FolioNote(
                "Fava's time filter: 2020, 2020-03, 2020-Q1, FY2020, month-1 or 2020-01-15 to 2020-03-10. " +
                    "A period shows what each account held at its end, with earlier history carried in.",
            )
            FolioHeading("Text, tags and links")
            FilterField(
                value = draft.text,
                onValueChange = { draft = draft.copy(text = it) },
                label = stringResource(R.string.text),
                describe = "Filter by text",
                placeholder = stringResource(R.string.grocer),
            )
            FolioNote("Searches payees, descriptions and notes. A comma means or.")
            SuggestingField(
                value = draft.tags,
                onValueChange = { draft = draft.copy(tags = it) },
                label = stringResource(R.string.tags_and_links),
                suggestions = tagSuggestions,
                describe = "Filter by tags or links",
                placeholder = stringResource(R.string.trip_reimbursed_invoice_4411),
                modifier = Modifier.fillMaxWidth(),
            )
            FolioNote(
                "#tag and ^link, a minus to leave out, a comma for or, parentheses to group, any(account:Food).",
            )
            FolioHeading("Amount")
            FilterField(
                value = draft.amount,
                onValueChange = { draft = draft.copy(amount = it) },
                label = stringResource(R.string.amount),
                describe = "Filter by amount",
                placeholder = ">=100 <500",
            )
            FolioNote(
                "Fava's amount filter: >100, >=100, <50, <=50 or =12.5 (a minus sign ahead of it leaves it out, as " +
                    "in -=12.5). A space means and, a comma or, and parentheses group. An entry is kept when any of " +
                    "its postings fits; any(account:Food >20) asks about one account.",
            )
            FolioHeading("Account")
            SuggestingField(
                value = accountDraft,
                onValueChange = { accountDraft = it },
                label = stringResource(R.string.account),
                suggestions = accountSuggestions,
                describe = "Filter by account",
                placeholder = stringResource(R.string.expenses_food),
                matcher = AccountSuggestions::matching,
                modifier = Modifier.fillMaxWidth(),
            )
            FolioNote(
                "Lists only entries with a posting to an account whose name contains this, and Balances lists only " +
                    "those accounts. Figures stay as they are.",
            )
            FolioHeading(stringResource(R.string.payee))
            SuggestingField(
                value = payeeDraft,
                onValueChange = { payeeDraft = it },
                label = stringResource(R.string.payee),
                suggestions = payeeSuggestions,
                describe = stringResource(R.string.filter_by_payee),
                modifier = Modifier.fillMaxWidth(),
            )
            FolioNote(stringResource(R.string.payee_filter_note))
        }
        // Pinned, so closing the sheet never needs a scroll to the end of it.
        androidx.compose.material3.Button(
            onClick = close,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Measure.gutter, vertical = Measure.gap)
                .heightIn(min = 52.dp),
        ) {
            Text(
                if (count == null) {
                    stringResource(R.string.done)
                } else {
                    pluralStringResource(R.plurals.show_entries, count, count)
                },
            )
        }
        }
    }
    if (!asSheet) {
        content()
        return
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = close,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = io.github.pintofi.beanbook.app.ui.theme.BeanbookShape.sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        content()
    }
}

/** The periods asked for most, one tap each; the field below takes the rest. A second tap clears it. */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PeriodChips(time: String, onTime: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Measure.snug)) {
        listOf(
            R.string.period_this_month to "month",
            R.string.period_last_month to "month-1",
            R.string.period_this_year to "year",
            R.string.period_last_year to "year-1",
        ).forEach { (label, value) ->
            androidx.compose.material3.FilterChip(
                selected = time == value,
                onClick = { onTime(if (time == value) "" else value) },
                label = { Text(stringResource(label)) },
                shapes = androidx.compose.material3.FilterChipDefaults.shapes(),
            )
        }
    }
}

@Composable
private fun FilterField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    describe: String,
    placeholder: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = describe },
    )
}

/** Keeps the sheet's fields across rotation. */
private val ViewRequestSaver = androidx.compose.runtime.saveable.listSaver<ViewRequest, String>(
    save = { listOf(it.time, it.text, it.tags, it.amount) },
    restore = { ViewRequest(it[0], it[1], it[2], it[3]) },
)

/** The sheet's own scroll, so a tall keyboard never hides the last field. */
@Composable
private fun Modifier.androidxVerticalScroll(): Modifier =
    this.verticalScroll(androidx.compose.foundation.rememberScrollState())
