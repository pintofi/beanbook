package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.asAmount
import io.github.pintofi.beanbook.app.ui.theme.readableMeasure
import io.github.pintofi.beanbook.core.domain.AccountNode
import io.github.pintofi.beanbook.core.domain.AccountTree
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import io.github.pintofi.beanbook.core.domain.LedgerSummary
import io.github.pintofi.beanbook.core.domain.Valuation
import io.github.pintofi.beanbook.core.domain.shareOfParent
import kotlinx.coroutines.launch

// The account balances surface, split out of LedgerScreens.kt.

@Composable
fun BalancesScreen(
    snapshot: LedgerSnapshot,
    modifier: Modifier = Modifier,
    /** Tags and links the ledger has, for the filter sheet; the snapshot's own when not given. */
    tagSuggestions: List<String>? = null,
) {
    // What *this* ledger calls them. A file with `option "name_expenses" "Ausgaben"`
    // used to get five headings with nothing under any of them.
    val roots = snapshot.accountNames.roots
    // The shared filter is already applied to the snapshot this screen is given; it is shown and changed here,
    // not computed here. The account box on this page and the Account field in the sheet are one value.
    val shared = ledgerFilter()
    val filter = shared.filter.account
    // Remembered across launches, not just recompositions. Somebody who keeps their
    // books at market value sets that once; asking again on every start is the app forgetting
    // something it was told.
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember(context) { ValuationPreference(context) }
    val basis by store.flow.collectAsState()

    // Tags and links, as Fava's filter bar takes them: `#trip`, `^invoice-4411`, or
    // both. The totals below then come from the matching transactions only.
    val tagChoices = offeredTags(snapshot, tagSuggestions)
    var filtering by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // The filters, folded: four stacked controls took 45% of the first
        // screen before any balance was visible (device audit 2026-10-10). The account filter
        // stays on the page -- it is the one typed while reading -- and the period and the tags
        // move behind one button that says how many are on.
        val extra = activeFilterCount()
        SearchRow(
            active = extra,
            onFilters = { filtering = true },
            modifier = Modifier.padding(horizontal = Measure.gutter, vertical = Measure.snug),
        ) { place -> AccountSearch(snapshot, basis, place) }
        LedgerFilterBar()
        BasisChoice(describe = { "Show balances ${it.label}" })

        if (filtering) {
            FiltersSheet(
                view = shared.filter.view,
                onView = shared::setView,
                account = shared.filter.account,
                onAccount = shared::setAccount,
                payee = shared.filter.payee,
                onPayee = shared::setPayee,
                payeeSuggestions = offeredPayees(snapshot),
                tagSuggestions = tagChoices,
                accountSuggestions = snapshot.accounts.map { it.name },
                onDismiss = { filtering = false },
            )
        }


        val needle = filter.trim()
        // The engine's balances, or Fava's for the period and filters, or -- when the search is on -- the matching
        // entries' own totals, which the snapshot already carries (see `LedgerSnapshot.filteredBy`).
        // A closed account with nothing in it is history, not a balance; one that still holds
        // something stays, since that is a mistake worth seeing.
        val source = snapshot.accounts.filterNot { it.isClosed && it.positions.all { p -> p.number.signum() == 0 } }

        // Which branches are open, by full account name. Saved, so rotating the phone or
        // coming back from another surface does not fold the tree the user just opened.
        val expanded = rememberSaveable(
            saver = listSaver<SnapshotStateList<String>, String>(
                save = { it.toList() },
                restore = { it.toMutableStateList() },
            ),
        ) { roots.toMutableStateList() }

        val folding = remember(expanded) { Folding(expanded) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val motion = io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled.current
        val toggle: (String) -> Unit = { scope.launch { folding.toggle(it, motion) } }

        // Room at the end for the floating action button, which draws over the list rather
        // than beside it. Without this the last row's figures sit under the FAB — the cost a
        // FAB always carries, and one the surfaces it appears on have to pay.
        // A ledger's table: account names and figures that read left to right in every language.
        // Mirrored, the figures no longer lined up and the branch rule ran into them.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            val list = rememberLazyListState()
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().readableMeasure().scrollbar(list),
                contentPadding = PaddingValues(bottom = Measure.actionClearance),
            ) {
                if (snapshot.hasErrors) {
                    item { ErrorBanner(snapshot.errors) }
                }
                if (shared.filter.view.isActive || shared.filter.query.isNotBlank()) {
                    item(key = "tagNotice") {
                        Text(
                            text = if (shared.filter.query.isNotBlank()) {
                                "Totals of the entries the search keeps, at cost."
                            } else {
                                "Worked out by Fava for the period and filters above, valued at the end of the period."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Measure.gutter, vertical = Measure.snug),
                        )
                    }
                }
                roots.forEach { root ->
                    val accounts = source
                        .filter { it.name == root || it.name.startsWith("$root:") }
                        .filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) }
                    if (accounts.isEmpty()) return@forEach

                    val tree = AccountTree.of(accounts, root)
                    // A filter is a search, and a search that hides its own results behind a
                    // fold has not answered anything: while one is typed every branch is open.
                    val open = needle.isNotEmpty() || shared.filter.isActive
                    fun collect(nodes: List<AccountNode>): List<AccountNode> = nodes.flatMap { node ->
                        listOf(node) + if (open || node.name in expanded) collect(node.children) else emptyList()
                    }
                    val rows = collect(tree)
                    // What each row is a part of: its parent's branch, or the whole tree for a first level.
                    val byName = rows.associateBy { it.name }
                    val rootTotals = LedgerSummary.sumByCurrency(accounts.flatMap { basis.of(it) })

                    item(key = "header-$root") {
                        // The header totals the accounts *shown*, not the whole root: a total
                        // that ignored the filter would be a different number from the rows
                        // under it, which reads as an arithmetic error.
                        RootHeader(
                            root = root,
                            totals = if (needle.isEmpty() && shared.filter.query.isBlank()) {
                                snapshot.totalFor(root, basis::of)
                            } else {
                                LedgerSummary.sumByCurrency(accounts.flatMap { basis.of(it) })
                            },
                            expanded = open || folding.isOpen(root),
                            onToggle = { toggle(root) },
                            format = snapshot.format,
                            operating = snapshot.operatingCurrencies,
                        )
                    }
                    if (open || root in expanded) {
                        val row = @Composable { node: AccountNode ->
                            AccountRow(
                                // No placement animation: opening a branch slid the rows
                                // below it down while the new rows appeared at once in the space
                                // they were still leaving, so the two overlapped mid-move.
                                node = node,
                                basis = basis,
                                expanded = open || folding.isOpen(node.name),
                                onToggle = { toggle(node.name) },
                                format = snapshot.format,
                                operating = snapshot.operatingCurrencies,
                                parent = byName[node.name.substringBeforeLast(':')]?.subtotal(basis::of) ?: rootTotals,
                            )
                        }
                        // The branch that is moving is one block, clipped as it opens; everything else stays lazy.
                        // A filter holds every branch open, so nothing moves while there is one.
                        val moving = folding.name?.takeIf { !open && (it == root || it.startsWith("$root:")) }
                        val inside = if (moving == null) emptyList() else rows.filter { it.name.startsWith("$moving:") }
                        val at = rows.indexOf(inside.firstOrNull()).takeIf { it >= 0 } ?: rows.size
                        items(rows.take(at), key = { it.name }) { row(it) }
                        if (inside.isNotEmpty()) {
                            item(key = "moving") {
                                Column(Modifier.unfolded { folding.open.value }) {
                                    inside.take(FOLDING_ROWS).forEach { row(it) }
                                }
                            }
                        }
                        items(rows.drop(at + inside.size), key = { it.name }) { row(it) }
                    }
                }
            }
        }
    }
}

/**
 * Balances' search, the same pill as Home's: each account whose name holds the words, with the figure its row
 * in the tree shows. It only looks; the tree underneath and the shared filter are left as they were.
 */
@Composable
private fun AccountSearch(snapshot: LedgerSnapshot, basis: Valuation, modifier: Modifier) {
    SearchPill(
        modifier = modifier,
        describe = stringResource(R.string.search_accounts),
        placeholder = stringResource(R.string.search_accounts),
    ) { query, _ ->
        val nodes = remember(snapshot.accounts, snapshot.accountNames) {
            val open = snapshot.accounts.filterNot { it.isClosed && it.positions.all { p -> p.number.signum() == 0 } }
            fun flat(node: AccountNode): List<AccountNode> = listOf(node) + node.children.flatMap(::flat)
            snapshot.accountNames.roots.flatMap { AccountTree.of(open, it) }.flatMap(::flat)
        }
        val found = remember(nodes, query) { nodes.filter { it.name.contains(query.trim(), ignoreCase = true) } }
        if (found.isEmpty()) {
            NoMatch(stringResource(R.string.no_account_matches))
        }
        SearchResults {
            itemsIndexed(found, key = { _, node -> node.name }) { index, node ->
                val figures = io.github.pintofi.beanbook.core.domain.HeadlineFigures.of(
                    node.subtotal(basis::of).map { snapshot.format.signed(it, node.name) },
                    snapshot.operatingCurrencies,
                    max = if (node.hasChildren) {
                        io.github.pintofi.beanbook.core.domain.HeadlineFigures.DEFAULT_LINES
                    } else {
                        Int.MAX_VALUE
                    },
                )
                LabelAndFigures(
                    modifier = Modifier
                        .fillMaxWidth()
                        .resultRow(index, found.size)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = Measure.snug, vertical = Measure.snug)
                        .semantics(mergeDescendants = true) {},
                    label = {
                        // Read out as written, without the break points the drawn name carries.
                        Text(
                            breakableAccount(node.name),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.semantics { contentDescription = node.name },
                        )
                    },
                    figures = { FigureColumn(figures = figures, format = snapshot.format, style = LedgerType.row) },
                )
            }
        }
    }
}

/**
 * The head of one account tree: its name, what the whole tree holds, and the rule it hangs
 * from.
 *
 * A band rather than a card, and square, because it is data: a heading in a ledger, printed
 * a shade darker than the page. The leading rule is the same 2dp the rest of the app hangs
 * its sections from, so the five trees read as five sections of one page rather than as five
 * grey bars.
 */
@Composable
private fun RootHeader(
    root: String,
    totals: List<Amount>,
    expanded: Boolean,
    onToggle: () -> Unit,
    format: io.github.pintofi.beanbook.core.domain.LedgerFormat,
    operating: List<String>,
) {
    val rule = BeancountTheme.ledger.rule
    // The root's total, double-ruled: the line a bookkeeper draws under a column that is
    // closed. Shown with the sign this ledger asks for: Fava's
    // `invert-income-liabilities-equity` turns income, liabilities and equity the way a person
    // reads them.
    //
    // Three commodities and "+N more": in Units the Assets band listed
    // about twenty, one heading taller than the screen. The rows under it list them all.
    val capped = remember(totals, root, format, operating) {
        io.github.pintofi.beanbook.core.domain.HeadlineFigures.of(
            totals.map { format.signed(it, root) },
            operating,
        )
    }
    LabelAndFigures(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .drawBehind {
                drawRect(
                    color = rule,
                    topLeft = Offset(Measure.gutter.toPx(), 0f),
                    size = Size(width = Measure.rule.toPx(), height = size.height),
                )
            }
            .padding(
                start = Measure.gutter + Measure.rule + Measure.gap,
                end = Measure.gutter,
                top = Measure.gap,
                bottom = Measure.gap,
            )
            .semantics {
                contentDescription =
                    if (expanded) "$root, expanded" else "$root, collapsed"
            },
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DisclosureChevron(expanded, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    root,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = Measure.snug),
                )
            }
        },
        figures = {
            FigureColumn(
                figures = capped,
                format = format,
                style = LedgerType.figure,
                modifier = if (capped.shown.isEmpty()) Modifier else Modifier.totalRule(rule),
            )
        },
    )
}

/**
 * A label and its figures: side by side with a gap between them, or -- at large text, where
 * the two crowded each other into "Opening-Balances51,234.56 PKR" (device audit 2026-10-10) --
 * the figures on their own line under the label, still against the end edge.
 */
@Composable
private fun LabelAndFigures(
    modifier: Modifier,
    label: @Composable () -> Unit,
    figures: @Composable () -> Unit,
) {
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > LARGE_TEXT
    if (large) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Measure.tight)) {
            label()
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd,
            ) { figures() }
        }
    } else {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Measure.gap),
            ) { label() }
            figures()
        }
    }
}

/** The text scale above which a label and its figures stop sharing a line. */
private const val LARGE_TEXT = 1.3f

/**
 * Figures stacked at the end of a row, capped with "+N more", or a dash when there are none --
 * the same dash for an empty root and an empty account, so "nothing here" always looks the same
 * (device audit 2026-10-10: one account showed no figure at all where others showed a dash).
 */
@Composable
private fun FigureColumn(
    figures: io.github.pintofi.beanbook.core.domain.HeadlineFigures,
    format: io.github.pintofi.beanbook.core.domain.LedgerFormat,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.End, modifier = modifier) {
        if (figures.shown.isEmpty()) {
            Text(
                "—",
                style = style.asAmount(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = "No balance" },
            )
        } else {
            figures.shown.forEach { AmountText(it, format = format, style = style) }
            if (figures.more > 0) {
                Text(
                    "+${figures.more} more",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics {
                        contentDescription = if (figures.more == 1) {
                            "and 1 more commodity"
                        } else {
                            "and ${figures.more} more commodities"
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AccountRow(
    node: AccountNode,
    basis: Valuation,
    modifier: Modifier = Modifier,
    expanded: Boolean,
    onToggle: () -> Unit,
    format: io.github.pintofi.beanbook.core.domain.LedgerFormat,
    operating: List<String>,
    /** What this account is a part of, for the length of the line under it. */
    parent: List<Amount>,
) {
    // A parent shows what its whole branch holds, so folding it hides rows rather than
    // money. A leaf shows its own balance, which is the same figure by definition. A parent
    // is capped like a heading (three and "+N more"): its children list the rest. A leaf
    // shows every commodity it holds, because there is nowhere further to look.
    val amounts = node.subtotal(basis::of).map { format.signed(it, node.name) }
    val figures = remember(amounts, operating, node.hasChildren) {
        io.github.pintofi.beanbook.core.domain.HeadlineFigures.of(
            amounts,
            operating,
            max = if (node.hasChildren) {
                io.github.pintofi.beanbook.core.domain.HeadlineFigures.DEFAULT_LINES
            } else {
                Int.MAX_VALUE
            },
        )
    }
    val spoken = buildString {
        append(node.name)
        if (node.hasChildren) {
            append(if (expanded) ", expanded" else ", collapsed")
        }
    }
    LabelAndFigures(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (node.hasChildren) {
                    Modifier.clickable(role = Role.Button, onClick = onToggle)
                } else {
                    Modifier
                }
            )
            .heightIn(min = 48.dp)
            // Indented from the rule its tree hangs from, one step per level, so depth is
            // read off the page rather than off the account name.
            .padding(
                start = Measure.gutter + Measure.rule + Measure.gap + (node.depth * 12).dp,
                end = Measure.gutter,
                top = Measure.snug,
                bottom = Measure.snug,
            )
            .semantics { contentDescription = spoken },
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (node.hasChildren) {
                    // Tinted, not left to the icon default: the default is black, and a
                    // black chevron on the dark and pure-black themes could not be seen at all.
                    DisclosureChevron(expanded, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // The leaf alone. A ledger with both Expenses:Rent and Expenses:Home:Rent used
                // to show two rows called "Rent" with different figures and nothing to tell them
                // apart, because a parent with no balance of its own was not listed and the
                // indent had no row to sit under. Every ancestor is a row now, so the
                // indent says which "Rent" this is. Breakable at its hyphens, so a long leaf
                // wraps between words rather than inside one.
                Text(
                    text = breakableAccount(node.leaf),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = if (node.hasChildren) Measure.tight else 28.dp),
                )
            }
        },
        figures = { FigureColumn(figures = figures, format = format, style = LedgerType.row) },
    )
    val share = shareOfParent(node.subtotal(basis::of), parent, operating.firstOrNull())
    Box(Modifier.padding(start = Measure.gutter + Measure.rule + Measure.gap)) {
        LedgerHairline()
        // Not at the whole: an only child's full line would read as a heavy divider.
        if (share != null && share < java.math.BigDecimal.ONE) {
            Box(Modifier.fillMaxWidth(share.toFloat()).height(Measure.rule).background(BeancountTheme.ledger.rule))
        }
    }
}

