package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.onboarding.Hint
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import io.github.pintofi.beanbook.core.domain.AccountBalance
import io.github.pintofi.beanbook.core.domain.AccountName
import io.github.pintofi.beanbook.core.domain.AccountNames
import io.github.pintofi.beanbook.core.domain.BeancountText
import io.github.pintofi.beanbook.core.domain.DirectiveDraft
import io.github.pintofi.beanbook.core.domain.LedgerFormat
import java.time.LocalDate

/**
 * Saves the details of an open account: the account, what its details should now be, and the
 * currencies it should allow, or null when those were not changed.
 */
typealias EditAccountDetails = (AccountBalance, Map<String, String>, List<String>?) -> Unit

/**
 * The ledger's accounts: the open ones by tree, a form to open one, and a way to close one that
 * is empty. Closed accounts stay listed under their own heading, since Beancount keeps them and
 * old entries still point at them.
 *
 * Opening and closing write one line to `files/accounts.beancount` (or the main file when the
 * ledger does not read that one), and Beancount reads the ledger again before it is kept.
 */
@Composable
fun AccountsScreen(
    accounts: List<AccountBalance>,
    names: AccountNames,
    onSave: ((DirectiveDraft) -> Unit)?,
    message: String?,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    /** Saves the details of an account that is already open; null where the ledger cannot be written. */
    onEditDetails: EditAccountDetails? = null,
    /** How the ledger writes its figures: its places and separators, as on every other screen. */
    format: LedgerFormat = LedgerFormat.PLAIN,
    /** The open project, so which groups are collapsed is remembered for this one and not for another. */
    projectKey: String = "",
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var editDetails by rememberSaveable { mutableStateOf("") }
    var editCurrencies by rememberSaveable { mutableStateOf("") }
    val startEditing = { account: AccountBalance ->
        editDetails = DetailRows.encode(account.metadata.toList())
        editCurrencies = account.allowed.joinToString(", ")
        editing = account.name
    }
    var closing by rememberSaveable { mutableStateOf<String?>(null) }
    var closeDate by rememberSaveable { mutableStateOf(today.toString()) }
    var query by rememberSaveable { mutableStateOf("") }
    // The groups the person closed, kept for this project while the app runs: it survives a rotation and a
    // killed process, and is not a preference. One text with a line per group, because a set does not save.
    var collapsedGroups by rememberSaveable(projectKey) { mutableStateOf("") }
    var opening by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Null until the person opens or closes the form: with no account yet, opening one is what the page is for.
    var formChoice by rememberSaveable { mutableStateOf<Boolean?>(null) }
    // Opened for a field of the entry form: ready to type, and able to hand the new account back.
    val wanted = LocalAccountRequest.current
    val formShown = formChoice ?: (wanted != null || accounts.all { it.isClosed })
    val before = rememberSaveable { accounts.joinToString("\n") { it.name } }
    val opened = remember(accounts, before) {
        val had = before.split('\n').toSet()
        accounts.firstOrNull { !it.isClosed && it.name !in had }?.name
    }
    // Keeps what was typed while the form is folded away.
    val formState = rememberSaveableStateHolder()
    val collapsed = collapsedGroups.split('\n').filter { it.isNotEmpty() }.toSet()
    val (closed, open) = accounts.filter { it.matchesQuery(query) }.partition { it.isClosed }
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        FolioPage(modifier = Modifier.readableMeasureCentred()) {
            // While an account is being opened the answer is beside the button that asked, where it cannot be
            // scrolled out of sight; success is said by the Undo bar.
            if (!opening || !formShown) {
                message?.takeUnless(::saidByUndoBar)?.let {
                    StatusLine(it, modifier = Modifier.padding(horizontal = Measure.indent))
                }
            }

            if (wanted != null && opened != null) {
                TonalButton(
                    onClick = { wanted.use(opened) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Measure.indent),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.use_in_entry, opened)) }
            }

            // Opening an account comes first, then the search, then the accounts by kind.
            if (onSave != null) {
                FolioToggleHeading(
                    text = "Open an account",
                    count = "",
                    expanded = formShown,
                    onToggle = { formChoice = !formShown },
                )
                Unfold(formShown) {
                    formState.SaveableStateProvider("form") {
                        FolioGroup {
                            item {
                                FolioBody {
                                    OpenAccountForm(names, accounts.map { it.name }, today, onSave, message, opening) {
                                        opening = it
                                        // Opening the first account must not fold the form before it has answered.
                                        formChoice = true
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (accounts.isNotEmpty()) {
                FolioGroup {
                    item {
                        FolioBody {
                            AccountSearchField(query, onChange = { query = it })
                        }
                    }
                }
            }
            if (accounts.none { !it.isClosed }) FolioNote("No account is open yet.")
            if (query.isNotBlank() && open.isEmpty() && closed.isEmpty()) {
                FolioNote("No account matches \"${query.trim()}\".")
            }
            val searching = query.isNotBlank()
            val toggle = { group: String ->
                collapsedGroups = (if (group in collapsed) collapsed - group else collapsed + group)
                    .joinToString("\n")
            }
            names.roots.forEach { root ->
                val rows = open.filter { it.name.substringBefore(':') == root }
                if (rows.isEmpty()) return@forEach
                val all = accounts.count { !it.isClosed && it.name.substringBefore(':') == root }
                // A search shows every group that has a match, without changing what was collapsed:
                // clearing the search brings the person's own choices back.
                val shown = searching || root !in collapsed
                FolioToggleHeading(
                    text = root,
                    count = if (searching) "${rows.size} of $all" else "$all",
                    expanded = shown,
                    onToggle = { toggle(root) },
                )
                Unfold(shown) {
                    FolioGroup {
                        rows.forEach { account ->
                            item {
                                AccountRow(
                                    account,
                                    format = format,
                                    canClose = onSave != null,
                                    onClose = {
                                        closeDate = today.toString()
                                        closing = account.name
                                    },
                                    onEdit = if (onEditDetails != null && account.canEditDetails) {
                                        { startEditing(account) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (closed.isNotEmpty()) {
                val shown = searching || CLOSED_GROUP !in collapsed
                val all = accounts.count { it.isClosed }
                FolioToggleHeading(
                    text = CLOSED_GROUP,
                    count = if (searching) "${closed.size} of $all" else "$all",
                    expanded = shown,
                    onToggle = { toggle(CLOSED_GROUP) },
                )
                Unfold(shown) {
                    Column {
                        FolioGroup {
                            closed.forEach { account ->
                                item {
                                    FolioRow(
                                        title = account.name,
                                        detail = "Closed on ${account.closed}" + detailsNote(account),
                                        onClick = if (onEditDetails != null && account.canEditDetails) {
                                            { startEditing(account) }
                                        } else {
                                            null
                                        },
                                        opens = onEditDetails != null && account.canEditDetails,
                                    )
                                }
                            }
                        }
                        FolioNote("Beancount keeps a closed account, and old entries still point at it.")
                    }
                }
            }
        }
    }
    editing?.let { name ->
        val account = accounts.firstOrNull { it.name == name }
        if (account == null || onEditDetails == null) {
            editing = null
        } else {
            val rows = DetailRows.parse(editDetails)
            val edited = rows.filter { it.first.isNotBlank() }.associate { it.first.trim() to it.second }
            val badKey = edited.filterValues { it.isNotBlank() }.keys.firstOrNull { !DirectiveDraft.isMetadataKey(it) }
            val currencies = editCurrencies.split(',', ' ')
                .map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct()
            val badCurrency = currencies.firstOrNull { !BeancountText.CURRENCY.matches(it) }
            FormSheet(
                title = "Details of ${account.name}",
                dirty = editDetails != DetailRows.encode(account.metadata.toList()) ||
                    editCurrencies != account.allowed.joinToString(", "),
                onDismiss = { editing = null },
                confirm = {
                    Button(
                        onClick = {
                            // Only a changed list is sent, so a line the person did not touch is not rewritten.
                            onEditDetails(account, edited, currencies.takeIf { it != account.allowed })
                            editing = null
                        },
                        enabled = badKey == null && badCurrency == null,
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.save_details)) }
                },
            ) {
                OutlinedTextField(
                    value = editCurrencies,
                    onValueChange = { editCurrencies = it },
                    label = { Text(stringResource(R.string.currencies_it_allows)) },
                    supportingText = { Text(
                        stringResource(R.string.separate_with_commas_leave_empty_to_allo),
                    ) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Currencies the account allows" },
                    placeholder = { Text(stringResource(R.string.hint_currencies)) },
                )
                badCurrency?.let { Hint("\"$it\" is not a currency name. Use capital letters, like USD.") }
                DetailsFields(editDetails) { editDetails = it }
                badKey?.let { Hint("\"$it\" is not a valid name. Use lower-case letters, digits, - and _.") }
            }
        }
    }
    closing?.let { name ->
        val closeDraft = DirectiveDraft.Close(closeDate.trim(), name)
        val closeProblems = closeDraft.validate()
        AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = { closing = null },
            title = { Text("Close $name?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.beancount_will_refuse_new_entries_to_it))
                    DateField(
                        value = closeDate,
                        onValueChange = { closeDate = it },
                        label = stringResource(R.string.close_on),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    closeProblems.firstOrNull()?.let { Hint(it.describe()) }
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        onSave?.invoke(closeDraft)
                        closing = null
                    },
                    enabled = closeProblems.isEmpty(),
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.close_it)) }
            },
            dismissButton = { TonalButton(onClick = { closing = null }, shapes = ButtonDefaults.shapes()) { Text(
                stringResource(R.string.keep_it_open),
            ) } },
        )
    }
}

/** The box that narrows the list to the accounts whose name has every word typed. */
@Composable
private fun AccountSearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.search_accounts)) },
        singleLine = true,
        leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                androidx.compose.material3.IconButton(
                    onClick = { onChange("") },
                    modifier = Modifier.semantics { contentDescription = "Clear the account search" },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    androidx.compose.material3.Icon(Icons.Filled.Close, null)
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Search accounts by name" },
    )
}

@Composable
private fun AccountRow(
    account: AccountBalance,
    format: LedgerFormat,
    canClose: Boolean,
    onClose: () -> Unit,
    onEdit: (() -> Unit)?,
) {
    val empty = account.positions.all { it.number.signum() == 0 }
    val held = account.positions.filter { it.number.signum() != 0 }
    val detail = buildString {
        append(if (held.isEmpty()) "Empty" else held.joinToString(", ") { format.format(it) })
        if (account.allowed.isNotEmpty()) append(" · only ${account.allowed.joinToString(", ")}")
        append(detailsNote(account))
    }
    FolioRow(
        title = account.name,
        detail = detail,
        onClick = onEdit,
        describe = if (onEdit != null) "${account.name}. Edit its details" else null,
    ) {
        if (canClose && empty && account.opened != null) {
            TonalButton(
                onClick = onClose,
                modifier = Modifier.semantics { contentDescription = "Close the account ${account.name}" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.close)) }
        }
    }
}

@Composable
private fun OpenAccountForm(
    names: AccountNames,
    existing: List<String>,
    today: LocalDate,
    onSave: (DirectiveDraft) -> Unit,
    /** What the last write said, and whether it was this form that asked for it. */
    message: String?,
    opening: Boolean,
    onOpening: (Boolean) -> Unit,
) {
    val wanted = LocalAccountRequest.current
    var root by rememberSaveable { mutableStateOf(wanted?.root?.takeIf { it in names.roots } ?: names.roots.first()) }
    var typed by rememberSaveable { mutableStateOf("") }
    var currencies by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(wanted?.date ?: today.toString()) }
    // A form kept over midnight moves to the new day, unless the date was changed by hand.
    var defaulted by rememberSaveable { mutableStateOf(today.toString()) }
    androidx.compose.runtime.LaunchedEffect(today) {
        if (date == defaulted) date = today.toString()
        defaulted = today.toString()
    }
    // Key and value pairs, kept as one saved string so they survive rotation.
    var details by rememberSaveable { mutableStateOf("") }
    val rows = DetailRows.parse(details)
    // What was typed stays until the account is opened: a refusal used to take it away with the fields cleared
    // at the tap.
    androidx.compose.runtime.LaunchedEffect(message) {
        if (opening && message?.startsWith("Opened ") == true) {
            typed = ""
            currencies = ""
            details = ""
            onOpening(false)
        }
    }
    // Three to a row, so the names stay whole on a phone.
    names.roots.chunked(3).forEach { few ->
        ConnectedChoiceRow(
            options = few,
            selected = root,
            onSelect = { root = it },
            label = { it },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    OutlinedTextField(
        value = typed,
        onValueChange = {
            typed = it
            onOpening(false)
        },
        label = { Text("Name under $root") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.hint_sub_account)) },
    )
    val full = "$root:${AccountName.normalise(typed)}"
    val problems = if (typed.isBlank()) emptyList()
    else AccountName.problems(full, names, existing).map { it.describe(names) }
    if (typed.isNotBlank()) Hint(problems.firstOrNull() ?: "Will be opened as $full", isError = problems.isNotEmpty())
    OutlinedTextField(
        value = currencies,
        onValueChange = { currencies = it },
        label = { Text(stringResource(R.string.currencies_optional)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.hint_currencies)) },
    )
    Hint("Leave empty to accept any. Otherwise Beancount refuses other currencies in this account.")
    DateField(
        value = date,
        onValueChange = { date = it },
        label = stringResource(R.string.open_from),
        modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(R.string.details_optional), style = MaterialTheme.typography.titleSmall)
    Hint("Anything you want to keep with the account, such as the bank or the last digits of its number.")
    DetailsFields(details) { details = it }
    val codes = currencies.split(',', ' ', ';').map { it.trim().uppercase() }.filter { it.isNotEmpty() }
    val draft = DirectiveDraft.Open(
        date = date,
        account = full,
        currencies = codes,
        metadata = rows.filter { it.first.isNotBlank() }.associate { it.first.trim() to it.second },
    )
    val invalid = draft.validate().map { it.describe() }
    if (typed.isNotBlank() && problems.isEmpty() && invalid.isNotEmpty()) Hint(invalid.first(), isError = true)
    Button(
        onClick = {
            onOpening(true)
            onSave(draft)
        },
        enabled = typed.isNotBlank() && problems.isEmpty() && invalid.isEmpty(),
        modifier = Modifier.fillMaxWidth(),
        shapes = ButtonDefaults.shapes(),
    ) { Text(stringResource(R.string.open_account)) }
    if (opening) message?.let { StatusLine(it) }
}

private fun List<Pair<String, String>>.replaced(index: Int, row: Pair<String, String>) =
    mapIndexed { i, old -> if (i == index) row else old }

/** The rows of name and value fields, kept in one string so a rotation does not lose them. */
private object DetailRows {
    private const val ROW = '\u0002'
    private const val FIELD = '\u0001'

    fun parse(text: String): List<Pair<String, String>> =
        if (text.isEmpty()) {
            emptyList()
        } else {
            text.split(ROW).map { it.substringBefore(FIELD) to it.substringAfter(FIELD, "") }
        }

    fun encode(rows: List<Pair<String, String>>): String =
        rows.joinToString(ROW.toString()) { (key, value) -> clean(key) + FIELD + clean(value) }

    private fun clean(text: String) = text.replace(ROW, ' ').replace(FIELD, ' ')
}

/** The name and value fields for an account's details, with a way to add and remove them. */
@Composable
private fun DetailsFields(details: String, onChange: (String) -> Unit) {
    val rows = DetailRows.parse(details)
    rows.forEachIndexed { index, (key, value) ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { onChange(DetailRows.encode(rows.replaced(index, it to value))) },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Detail name ${index + 1}" },
                    placeholder = { Text(stringResource(R.string.hint_detail_name)) },
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { onChange(DetailRows.encode(rows.replaced(index, key to it))) },
                    label = { Text(stringResource(R.string.value)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Detail value ${index + 1}" },
                    placeholder = { Text(stringResource(R.string.hint_detail_value)) },
                )
            }
            TonalButton(colors = destructiveButtonColors(),
                onClick = { onChange(DetailRows.encode(rows.filterIndexed { i, _ -> i != index })) },
                modifier = Modifier
                    .align(Alignment.End)
                    .semantics { contentDescription = "Remove detail ${index + 1}" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.remove)) }
        }
    }
    TonalButton(
        onClick = { onChange(DetailRows.encode(rows + ("" to ""))) },
        shapes = ButtonDefaults.shapes(),
    ) { Text(
        stringResource(R.string.add_a_detail),
    ) }
    val repeated = rows.map { it.first.trim() }.filter { it.isNotEmpty() }
        .groupBy { it }.filterValues { it.size > 1 }.keys
    if (repeated.isNotEmpty()) Hint("\"${repeated.first()}\" is used twice. Only the last value is kept.")
}

private val AccountBalance.canEditDetails: Boolean get() = openedFile != null && openedLine != null

private fun detailsNote(account: AccountBalance): String = when (account.metadata.size) {
    0 -> ""
    1 -> " · 1 detail"
    else -> " · ${account.metadata.size} details"
}

/** The key of the closed accounts group among the collapsed ones; no account root is called this. */
private const val CLOSED_GROUP = "Closed accounts"
