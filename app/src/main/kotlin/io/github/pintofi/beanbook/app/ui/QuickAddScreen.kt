package io.github.pintofi.beanbook.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.domain.AccountSuggestions
import io.github.pintofi.beanbook.core.domain.Amount
import io.github.pintofi.beanbook.core.domain.BeancountText
import io.github.pintofi.beanbook.core.domain.CommodityDetails
import io.github.pintofi.beanbook.core.domain.DraftProblem
import io.github.pintofi.beanbook.core.domain.EntryTemplate
import io.github.pintofi.beanbook.core.domain.FlagChoice
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import io.github.pintofi.beanbook.core.domain.PostingDraft
import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.ShareRules
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import java.time.LocalDate
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Transaction entry: fast for the common case, complete for the rest.
 *
 * **Laid out to be read in three groups, and to show only what is being used.** The form
 * had grown a control for everything a transaction can carry, and all of them were on screen
 * at once: two segmented rows, a cost-or-price button and a detail button under every posting,
 * and the commodity crammed into a box too narrow for its own label. What it does now, and the
 * rules it follows:
 *
 * - **Progressive disclosure, and Hick's law.** Tags, links, details, commodity details and a
 *   scanned document are one line of small actions; a field appears only when asked for. The
 *   common entry -- a payee, a description, two accounts and an amount -- has nothing else on
 *   the screen to choose between.
 * - **Proximity and common region (Gestalt).** Three groups -- when and who, the postings, and
 *   the extras -- with more space between groups than within them, so structure is seen before
 *   it is read.
 * - **One idea per line, and cognitive load.** The account takes the whole row, because an
 *   account name is the longest thing typed; the amount and commodity share the line beneath.
 *   The first posting's amount is the exception: it is the large field at the top of the form,
 *   the one thing every entry is opened to type. Its commodity stays with its account below.
 * - **Fitts's law.** The one primary action, Save, is the full width of the form. Removing a
 *   posting or a detail is a real 48dp button with a visible icon, not a glyph in a text button.
 *
 * The running imbalance is shown as you type, and **the app never balances the transaction
 * for you**: it shows the residual and offers an elided posting, which is how you ask Beancount
 * to compute it (docs/ux.md §4).
 */
@Composable
fun QuickAddScreen(
    vocabulary: LedgerVocabulary,
    /** The open ledger's own rendering and tolerance. */
    format: io.github.pintofi.beanbook.core.domain.LedgerFormat =
        io.github.pintofi.beanbook.core.domain.LedgerFormat.PLAIN,
    /** What this ledger calls its five trees. Kept for callers; the form prefills none. */
    @Suppress("UNUSED_PARAMETER")
    names: io.github.pintofi.beanbook.core.domain.AccountNames =
        io.github.pintofi.beanbook.core.domain.AccountNames.DEFAULT,
    onSave: (TransactionDraft) -> Unit,
    modifier: Modifier = Modifier,
    /** The date the form opens on. Today, on the device's clock, unless a caller says otherwise. */
    today: LocalDate = LocalDate.now(),
    saveState: String? = null,
    /** Entries committed from this form this session: what the save sweep marks. */
    committed: Int = 0,
    /** A draft to start from -- an entry being entered again. Applied once. */
    prefill: TransactionDraft? = null,
    onPrefillApplied: () -> Unit = {},
    /** Which file the entry is written to; null leaves the choice out. Not offered while editing an entry. */
    saveTargets: SaveTargets? = null,
    /** Keeps the entry being typed while the app may be killed; null leaves it out. Not for an entry being edited. */
    entryDraft: EntryDraftHandle? = null,
    /** The project a shared text will be added to, while the form holds that text; null otherwise. */
    sharedInto: SharedInto? = null,
    templates: List<EntryTemplate> = emptyList(),
    onSaveTemplate: (EntryTemplate) -> Unit = {},
    onDeleteTemplate: (String) -> Unit = {},
    /** Photographing a receipt while entering the transaction it belongs to. */
    capture: DocumentCaptureHandle? = null,
    /**
     * Whether anything has been typed that leaving would lose.
     *
     * Reported rather than guarded here: the form does not own the way out -- the close
     * button, the back gesture and the destination bar all do -- so it says what it holds
     * and lets whoever is closing it decide whether to ask.
     */
    onDirtyChange: (Boolean) -> Unit = {},
    /**
     * An entry already in the file, being edited. The same form as Add, field for field:
     * it used to be a dialog of its own with fewer options, and the two drifted apart with
     * every change to one of them. [prefill] carries the entry; this says what saving means.
     */
    editing: EntryEditing? = null,
    /**
     * Opens an account the entry names and the ledger has not opened, without leaving the form.
     * Null where it cannot be done (a remote server), and the buttons are then not shown.
     */
    onOpenAccount: ((io.github.pintofi.beanbook.core.domain.DirectiveDraft) -> Unit)? = null,
    /**
     * An entry of the ledger as its own text writes it, for Use last: an amount left out stays left
     * out, and one written stays written. Null where there is no file to read (a remote server), and
     * Use last then works from the parsed entry.
     */
    entryAsWritten: (suspend (io.github.pintofi.beanbook.core.domain.JournalEntry) ->
        io.github.pintofi.beanbook.core.domain.TransactionDraft?)? = null,
) {
    // The values of the form live in one plain class, so what they write can be tested without a screen. The
    // delegates keep every use below reading and writing them as before.
    val haptics = rememberOutcomeHaptics()
    // The keyboard's Next key walks date, payee, description and then each posting's account and amount; the
    // commodity box and the buttons between are skipped (a person who wants them taps them).
    // Counts Save presses that were refused, so the box that says why is brought into view each time.
    var refusedSaves by remember { mutableIntStateOf(0) }
    val payeeFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val narrationFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val kept = entryDraft?.restored?.takeIf { editing == null && prefill == null }
    var pickedUp by remember { mutableStateOf(kept != null) }
    val form = remember {
        EntryFormState(
            // Today, and intentionally so: almost every entry is for the day it is typed, and the
            // calendar is one tap away for the rest.
            date = today.toString(),
            commodity = vocabulary.defaultCurrency ?: vocabulary.currencies.firstOrNull() ?: "USD",
        ).also { state -> kept?.let(state::restore) }
    }
    if (entryDraft != null && editing == null) {
        // A moment after typing stops, so each key is not a write. The form's own state goes unchanged when
        // the screen goes away; only a save or Discard forgets it.
        // What was last saved from this form is not kept again by a write that was still waiting when it saved.
        var savedAs by remember { mutableStateOf<io.github.pintofi.beanbook.core.data.EntryDraft?>(null) }
        val commits by rememberUpdatedState(committed)
        val commitsAtStart = remember { committed }
        LaunchedEffect(committed) { if (committed > commitsAtStart) savedAs = form.snapshot() }
        LaunchedEffect(form) {
            snapshotFlow { form.snapshot() }.collectLatest { now ->
                kotlinx.coroutines.delay(DRAFT_WAIT_MS)
                if (commits <= commitsAtStart || now != savedAs) entryDraft.onChange(now.takeIf { it.hasContent })
            }
        }
    }
    var date by form::date
    var payee by form::payee
    var narration by form::narration
    var flagChoice by form::flagChoice
    val flag = flagChoice.flag
    val metaRows = form.metaRows
    var headerComment by form::headerComment
    var leadingNotes by form::leadingNotes
    var trailingNotes by form::trailingNotes
    val tagRows = form.tagRows
    val linkRows = form.linkRows
    var commodity by form::commodity
    val rows = form.rows

    val draft = form.draft()
    val problems = draft.validate(format, vocabulary.declaredAccounts, vocabulary.closedOn)
    val unreadableAmounts = form.unreadableAmounts()
    // What is said now: a problem waits until its field has been left, or Save was pressed.
    val shownProblems = problems.filter(form::isShown)

    // What the session had saved when this form opened, so the sweep answers this form's own
    // save rather than running as soon as a second entry is started.
    val committedBefore = remember { committed }

    // Files attached as they are, beside the photographed pages.
    val attachedFiles by (capture?.attachedFiles ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList()) })
        .collectAsState()
    val pageCount = capture?.pages?.pages?.size ?: 0
    val hasDocuments = pageCount > 0 || attachedFiles.isNotEmpty()

    // What counts as something to lose: words typed, a figure entered, a page photographed.
    // Not the date, which the form fills in by itself.
    // What the form said the moment an entry being edited was put into it. Compared with
    // what it says now, so opening an entry and leaving it again asks nothing.
    var baseline by remember { mutableStateOf<String?>(null) }
    var prefilled by remember { mutableStateOf(false) }
    LaunchedEffect(prefilled) { if (prefilled && editing != null) baseline = draft.render() }
    val dirty = if (editing != null) {
        (baseline != null && draft.render() != baseline) || hasDocuments
    } else form.hasTypedContent() || hasDocuments
    LaunchedEffect(dirty) { onDirtyChange(dirty) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onDirtyChange(false) } }
    val residuals = draft.residuals()

    var namingTemplate by remember { mutableStateOf(false) }
    // What the user typed under the pages, if anything. Held here because the Save button is
    // what files them now.
    var documentName by remember { mutableStateOf("") }
    // Scanning straight from the action row: one tap to the camera, with the permission
    // asked for at the moment it is needed, as the document section used to do behind a
    // second button.
    // A file the person already has -- an emailed invoice, a saved picture -- attached as it is.
    // The document picker needs no storage permission.
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) capture?.onAttachFile?.invoke(uri)
    }
    val cameraGranted = rememberCameraPermission()
    var cameraAllowed by remember(cameraGranted) { mutableStateOf(cameraGranted) }
    val askForCamera = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { allowed ->
        cameraAllowed = allowed
        if (allowed) capture?.onStartScanning?.invoke()
    }

    /**
     * Applies a template through the same domain call the tests exercise, so there is one
     * definition of what a template becomes. The date stays as typed when it is a date at
     * all; a half-typed one falls back to today rather than being carried into the form.
     */
    fun applyTemplate(template: EntryTemplate) {
        val applied = template.apply(
            runCatching { LocalDate.parse(date.trim()) }.getOrDefault(today),
        )
        form.everythingReached = true
        date = applied.date
        flagChoice = FlagChoice.of(applied.flag)
        payee = applied.payee.orEmpty()
        narration = applied.narration.orEmpty()
        commodity = template.currency
        rows.clear()
        applied.postings.forEach { posting ->
            // The same fields a clone fills: each leg's own commodity, and its lot or price,
            // so an exchange or a purchase at cost is applied as it was saved.
            rows.add(
                PostingRow(
                    account = posting.account,
                    amount = posting.amount?.number?.toPlainString().orEmpty(),
                    commodity = posting.amount?.currency.orEmpty(),
                    details = posting.details ?: CommodityDetails.textOf(posting.cost, posting.price),
                ).also { row ->
                    posting.metadata.forEach { (key, value) -> row.metadata.add(MetadataRow(key, value)) }
                },
            )
        }
    }

    // Applied once, then reported back so re-entering the tab does not silently overwrite
    // what the user has typed since.
    LaunchedEffect(prefill) {
        prefill?.let { draft ->
            date = draft.date
            flagChoice = FlagChoice.of(draft.flag)
            payee = draft.payee.orEmpty()
            narration = draft.narration.orEmpty()
            tagRows.clear()
            draft.tags.forEach { tagRows.add(WordRow(it)) }
            linkRows.clear()
            draft.links.forEach { linkRows.add(WordRow(it)) }
            // Everything the draft carries goes into a field. A clone arrives without
            // metadata by design; an entry being edited arrives with it, and a detail that
            // was not shown would be dropped by the save.
            metaRows.clear()
            draft.metadata.forEach { (key, value) -> metaRows.add(MetadataRow(key, value, key in draft.bareMetadata)) }
            headerComment = draft.headerComment
            leadingNotes = draft.notes
            trailingNotes = draft.trailingNotes
            draft.postings.firstOrNull()?.amount?.currency?.let { commodity = it }
            form.everythingReached = true
            rows.clear()
            draft.postings.forEach { posting ->
                rows.add(
                    PostingRow(
                        account = posting.account,
                        amount = posting.amount?.number?.toPlainString().orEmpty(),
                        // Each posting says its own commodity in its own box, so what is on
                        // screen is what the preview writes -- the rule "Use last" follows,
                        // and a multi-commodity entry is not quietly redenominated.
                        commodity = posting.amount?.currency.orEmpty(),
                        // A clone of a holding keeps the lot it was held at, so the form shows
                        // the entry it is about to write rather than a stripped one.
                        details = posting.details
                            ?: CommodityDetails.textOf(posting.cost, posting.price),
                    ).also { row ->
                        posting.metadata.forEach { (key, value) ->
                            row.metadata.add(MetadataRow(key, value, key in posting.bareMetadata))
                        }
                        row.comment = posting.comment
                        row.notesBefore = posting.notesBefore
                    },
                )
            }
            while (rows.size < 2) rows.add(PostingRow())
            prefilled = true
            onPrefillApplied()
        }
    }


    // The link the pages will make, shown before the save that makes it. The preview
    // used to leave it out until the moment of saving, so a person who had just scanned a
    // receipt saw an entry with nothing connecting it to one. The name is the real one --
    // a hash of the PDF these pages assemble into, the same bytes the save files.
    val pendingAccount = rows.firstOrNull { it.account.isNotBlank() }?.account?.trim().orEmpty()
    val plannedPaths by androidx.compose.runtime.produceState(
        emptyList<String>(),
        capture?.pages,
        attachedFiles,
        pendingAccount,
        documentName,
    ) {
        value = if (capture == null || !hasDocuments) {
            emptyList()
        } else {
            kotlinx.coroutines.delay(PLANNED_NAME_DEBOUNCE_MS)
            capture.plannedPaths(pendingAccount, documentName.trim().ifBlank { null })
        }
    }
    val previewDraft = withDocuments(draft, plannedPaths)

    // What the form showed at the moment Save was tapped, held until the save is over.
    // Saving files the pages first, and filing empties the capture, so the form
    // recomputed itself with no pages mid-save: the `document:` line left the preview and
    // "Save entry with 1 page" became a greyed "Save entry", as if the pages had been lost.
    var saving by remember { mutableStateOf<SavingForm?>(null) }
    // The preview of the save that just succeeded, kept while the form still holds exactly what was
    // saved. Once the pages are filed the capture is empty, so the live preview loses the
    // `document:` lines they made -- for the moment before the form closes or clears, the entry
    // that had just been written looked as if it had been written without its document.
    var savedPreview by remember { mutableStateOf<String?>(null) }
    var retryable by remember { mutableStateOf(false) }
    LaunchedEffect(saveState) {
        if (saving != null && saveState != null && !saveState.startsWith("Saving")) {
            savedPreview = if (saveState.startsWith("Saved")) saving?.preview else null
            saving = null
            // A save that did not happen can be tried again as it stands. The duplicate
            // guard below is for a save that *did* (invariant 6).
            retryable = !saveState.startsWith("Saved")
        }
    }

    // Invariant 6: a retried write never creates a duplicate entry. `ProjectWriter.append`
    // cannot enforce that on its own, so the guard is the draft itself: once this exact
    // draft has been submitted the button is disabled, and it comes back the moment any
    // field changes.
    var submitted by remember { mutableStateOf<TransactionDraft?>(null) }
    LaunchedEffect(retryable) {
        if (retryable) {
            submitted = null
            retryable = false
        }
    }

    // Pages photographed, or files attached, and not yet filed: filed by
    // saving the entry.
    val documentAccount = rows.firstOrNull { it.account.isNotBlank() }?.account.orEmpty()
    val documentsWord = documentsLabel(pageCount, attachedFiles.size)

    // The form scrolls; its save area does not (FormSaveBar).
    Column(modifier = modifier.fillMaxSize()) {
    Column(
        // No `imePadding()` here: the Scaffold above insets the whole app for the keyboard,
        // and doing it again shrank the scrolling viewport a second time -- a blank band
        // above the keyboard, and a last field that could not be scrolled into view.
        modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Measure.gutter)
            .padding(top = Measure.snug, bottom = Measure.section),
    ) {
        // Said before anything is changed, not after: the entry was written by hand, and
        // saving it through the form lines it up the way the app writes entries.
        if (editing?.reformats == true) {
            Notice(NoticeTone.QUIET, modifier = Modifier.padding(bottom = Measure.gap)) {
                Text(
                    stringResource(R.string.entry_by_hand),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        val keptComments = (if (headerComment != null) 1 else 0) + leadingNotes.size + trailingNotes.size +
            rows.sumOf { it.notesBefore.size + (if (it.comment != null) 1 else 0) }
        if (editing != null && keptComments > 0) {
            Notice(NoticeTone.QUIET, modifier = Modifier.padding(bottom = Measure.gap)) {
                Text(
                    pluralStringResource(R.plurals.entry_comments_kept, keptComments, keptComments),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // Taken once: the prefill is reported as applied at once, and the note stays while the text is edited.
        val sharedNote = remember { sharedInto }
        var ruleOpen by rememberSaveable { mutableStateOf(false) }
        var ruleMade by rememberSaveable { mutableStateOf(false) }
        var layoutOpen by rememberSaveable { mutableStateOf(false) }
        var layoutMade by rememberSaveable { mutableStateOf(false) }
        // Shows the buttons for the rarer extras. One way: a field with something in it is never behind it.
        var moreDetails by rememberSaveable { mutableStateOf(false) }
        if (sharedNote != null) {
            MessageBox(
                if (sharedNote.reminder != null) {
                    androidx.compose.ui.res.stringResource(
                        R.string.reminder_into_project, sharedNote.reminder, sharedNote.project,
                    )
                } else {
                    androidx.compose.ui.res.stringResource(
                        if (sharedNote.captured) R.string.captured_into_project else R.string.shared_into_project,
                        sharedNote.project,
                    ) +
                        sharedNote.ruleNote?.let { " $it" }.orEmpty()
                },
                modifier = Modifier.padding(bottom = 8.dp),
                kind = NoticeKind.INFO,
            )
        }

        if (pickedUp && entryDraft != null) {
            PickedUpNotice(onDiscard = {
                entryDraft.onDiscard()
                form.clearAll(today.toString())
                pickedUp = false
            })
        }

        // Templates come first because that is when they are useful: before anything has
        // been typed. Applying one fills the form and stops there — the entry is still
        // previewed and validated like any other (docs/ux.md 4).
        if (templates.isNotEmpty()) {
            TemplatePicker(templates, onApply = ::applyTemplate, onDelete = onDeleteTemplate, onSave = onSaveTemplate)
            FormGap()
        }

        // ---- How much -------------------------------------------------------------------
        // The first posting's own amount, not a copy of it: the draft, its problems and the kept entry read
        // the row as before. Keyed on the row, since a template or Use last replaces the rows.
        rows.firstOrNull()?.let { first ->
            key(first) {
                AmountField(
                    value = first.amount,
                    onValueChange = { first.amount = it },
                    modifier = Modifier.fillMaxWidth().whenLeft { first.amountLeft = true }
                        .focusRequester(first.amountFocus)
                        .focusProperties {
                            next = rows.getOrNull(1)?.accountFocus?.takeIf { first.account.isNotBlank() }
                                ?: payeeFocus
                        },
                    imeAction = ImeAction.Next,
                    textStyle = MaterialTheme.typography.headlineMedium,
                    suffix = first.commodity.ifBlank { commodity }.trim().takeIf { first.amount.isNotBlank() },
                )
            }
        }
        FormGap()

        // ---- When and who -------------------------------------------------------------
        FormGroup {
            DateField(
                value = date,
                onValueChange = { date = it },
                modifier = Modifier.fillMaxWidth().whenLeft { form.dateLeft = true }
                    .focusProperties { next = payeeFocus },
                today = today,
                imeAction = ImeAction.Next,
            )
            FlagChoiceRow(choice = flagChoice, onChoice = { flagChoice = it })

            SuggestingField(
                value = payee,
                onValueChange = { payee = it },
                label = stringResource(R.string.payee),
                suggestions = vocabulary.payees,
                modifier = Modifier.fillMaxWidth().focusRequester(payeeFocus)
                    .focusProperties { next = narrationFocus },
                imeAction = ImeAction.Next,
            )

            // "Use what you used last time" — offered, never applied silently, because reusing
            // an old amount without being asked is a way to record the wrong number.
            val reuseScope = rememberCoroutineScope()
            // Fills the form from an entry that was parsed. Elided postings read as the amounts
            // Beancount worked out, so only the first keeps its amount; used when the entry's own text
            // cannot be read.
            fun reuseFromEntry(last: io.github.pintofi.beanbook.core.domain.JournalEntry) {
                form.everythingReached = true
                narration = last.narration.orEmpty()
                // Grow to fit: reusing a three-posting entry into two rows would drop
                // a posting silently, which is exactly the quiet loss the app must not do.
                while (rows.size < last.postings.size) rows.add(PostingRow())
                // And shrink back: rows left over from a longer entry would sit under
                // the reused ones as blanks the person has to notice and remove.
                while (rows.size > maxOf(2, last.postings.size) &&
                    rows.last().account.isBlank() && rows.last().amount.isBlank()
                ) {
                    rows.removeAt(rows.lastIndex)
                }
                last.postings.forEachIndexed { index, posting ->
                    val row = rows[index]
                    row.account = posting.account
                    // With its sign. The absolute value was taken here, so a
                    // refund or a transfer out came back as money in, and the preview
                    // wrote the opposite of what was reused.
                    row.amount = posting.amount?.number?.toPlainString().orEmpty()
                    // The commodity goes in the box, not only into the text: the
                    // preview was right because it fell back to the default, while the
                    // field that says what it is stayed empty.
                    row.commodity = posting.amount?.currency.orEmpty()
                    val details = CommodityDetails.textOf(posting.cost, posting.price)
                    row.details = details
                    row.showDetails = details.isNotBlank()
                }
                // Only the first posting keeps an amount; the rest stay elided, so
                // Beancount recomputes them rather than us reusing stale numbers. Their
                // commodity is left empty with the amount: a currency with no amount is not
                // what the entry says, and the preview writes only what is filled in.
                rows.drop(1).forEach {
                    it.amount = ""
                    it.commodity = ""
                }

            }
            // Fills the form from the entry's own text: the same accounts, the same amounts where the
            // text has them and none where it has none, the commodity and lot each posting names, the
            // description, the flag, and the tags and links the line writes. Not the date, which is
            // today's, and not what only that entry is: its details, its comments, its documents.
            fun reuseAsWritten(draft: io.github.pintofi.beanbook.core.domain.TransactionDraft) {
                form.everythingReached = true
                narration = draft.narration.orEmpty()
                flagChoice = FlagChoice.of(draft.flag)
                tagRows.clear()
                draft.tags.forEach { tagRows.add(WordRow(it)) }
                linkRows.clear()
                draft.links.forEach { linkRows.add(WordRow(it)) }
                draft.postings.firstOrNull()?.amount?.currency?.let { commodity = it }
                rows.clear()
                draft.postings.forEach { posting ->
                    rows.add(
                        PostingRow(
                            account = posting.account,
                            amount = posting.amount?.number?.toPlainString().orEmpty(),
                            commodity = posting.amount?.currency.orEmpty(),
                            details = posting.details ?: CommodityDetails.textOf(posting.cost, posting.price),
                        ),
                    )
                }
                while (rows.size < 2) rows.add(PostingRow())
            }

            vocabulary.lastEntryFor(payee.trim())?.let { last ->
                AssistChip(
                    onClick = {
                        reuseScope.launch {
                            val written = entryAsWritten?.invoke(last)
                            if (written != null) reuseAsWritten(written) else reuseFromEntry(last)
                        }
                    },
                    label = { Text("Use last: ${last.postings.firstOrNull()?.account?.substringAfterLast(':')}") },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    border = null,
                    modifier = Modifier.semantics {
                        contentDescription = "Reuse the last entry for ${payee.trim()}"
                    },
                )
            }

            SuggestingField(
                value = narration,
                onValueChange = { narration = it },
                label = stringResource(R.string.description),
                suggestions = vocabulary.narrations,
                modifier = Modifier.fillMaxWidth().focusRequester(narrationFocus)
                    .focusProperties { next = rows.firstOrNull()?.accountFocus ?: FocusRequester.Default },
                imeAction = ImeAction.Next,
            )

            // The entry's own extras, right under the words that describe it. They sat
            // below the postings, where a tag for the whole entry read as belonging to the
            // last posting, and reaching them meant scrolling past every amount. The row stays
            // where it is as fields open beneath it, so the next tap lands where the last did.
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Measure.snug),
                // A gap between lines as well, so a wrapped row does not sit against the one above.
                verticalArrangement = Arrangement.spacedBy(Measure.snug),
            ) {
                SmallAction(
                    text = if (tagRows.isEmpty()) "Tag" else "Another tag",
                    icon = Icons.Filled.Tag,
                    describe = "Add a tag to this transaction",
                    onClick = { tagRows.add(WordRow()) },
                )
                SmallAction(
                    text = if (linkRows.isEmpty()) "Link" else "Another link",
                    icon = Icons.Filled.Link,
                    describe = "Add a link to this transaction",
                    onClick = { linkRows.add(WordRow()) },
                )
                SmallAction(
                    text = if (metaRows.isEmpty()) "Detail" else "Another detail",
                    icon = Icons.AutoMirrored.Filled.Notes,
                    describe = if (metaRows.isEmpty()) {
                        "Add a detail to this transaction"
                    } else {
                        "Add another detail to this transaction"
                    },
                    onClick = { metaRows.add(MetadataRow()) },
                )
                if (!moreDetails) {
                    SmallAction(
                        text = stringResource(R.string.more_details),
                        icon = Icons.Filled.ExpandMore,
                        describe = stringResource(R.string.more_details),
                        onClick = { moreDetails = true },
                    )
                }
                if (sharedNote?.onMakeRule != null && !ruleMade) {
                    SmallAction(
                        text = stringResource(R.string.share_rule_make),
                        icon = Icons.AutoMirrored.Filled.Rule,
                        describe = "Make a rule from this shared message",
                        onClick = { ruleOpen = true },
                    )
                }
                if (sharedNote?.layoutSample != null && !layoutMade) {
                    SmallAction(
                        text = stringResource(R.string.layout_make),
                        icon = Icons.AutoMirrored.Filled.Rule,
                        describe = stringResource(R.string.layout_make_describe),
                        onClick = { layoutOpen = true },
                    )
                }
                if (capture != null && (moreDetails || attachedFiles.isNotEmpty())) {
                    SmallAction(
                        text = if (attachedFiles.isEmpty()) "Attach file" else "Another file",
                        icon = Icons.Filled.AttachFile,
                        describe = "Attach a file to this transaction",
                        onClick = { pickFile.launch(arrayOf("application/pdf", "image/*")) },
                    )
                }
                if (capture != null && capture.pages.isEmpty && moreDetails) {
                    SmallAction(
                        text = stringResource(R.string.scan_document),
                        icon = Icons.Filled.PhotoCamera,
                        describe = "Scan a document for this transaction",
                        onClick = {
                            if (cameraAllowed) {
                                capture.onStartScanning()
                            } else {
                                askForCamera.launch(Manifest.permission.CAMERA)
                            }
                        },
                    )
                }
            }
            if (ruleMade) {
                MessageBox(stringResource(R.string.share_rule_made), kind = NoticeKind.SUCCESS)
            }
            if (layoutMade) {
                MessageBox(stringResource(R.string.layout_made), kind = NoticeKind.SUCCESS)
            }
            if (layoutOpen && sharedNote?.layoutSample != null) {
                LayoutBuilderDialog(
                    sample = sharedNote.layoutSample,
                    accounts = vocabulary.accounts,
                    currency = vocabulary.defaultCurrency ?: vocabulary.currencies.firstOrNull().orEmpty(),
                    onDismiss = { layoutOpen = false },
                    onSave = {
                        sharedNote.onMakeLayout?.invoke(it)
                        layoutMade = true
                        layoutOpen = false
                    },
                )
            }
            if (ruleOpen) {
                RuleDialog(
                    start = ShareRule(
                        payee.ifBlank { narration }.take(ShareRules.MAX_TEXT),
                        rows.firstOrNull()?.account.orEmpty(),
                    ),
                    accounts = vocabulary.accounts,
                    isNew = true,
                    onDismiss = { ruleOpen = false },
                    onSave = {
                        sharedNote?.onMakeRule?.invoke(it)
                        ruleMade = true
                        ruleOpen = false
                    },
                )
            }
            if (tagRows.isNotEmpty()) {
                WordEditor(
                    rows = tagRows,
                    kind = "Tag",
                    sigil = "#",
                    suggestions = vocabulary.tags,
                )
            }
            if (linkRows.isNotEmpty()) {
                WordEditor(
                    rows = linkRows,
                    kind = "Link",
                    sigil = "^",
                    suggestions = vocabulary.links,
                )
            }
            MetadataEditor(
                rows = metaRows,
                label = stringResource(R.string.these_details_are_about_the_whole_transa),
                describe = { "transaction" },
            )
            if (capture != null && hasDocuments) {
                AttachDocumentSection(
                    capture = capture,
                    attached = metaRows.filter { it.key.startsWith("document") }.map { it.value },
                    onNameChange = { documentName = it },
                )
            }
        }

        FormGap()

        // ---- The postings ---------------------------------------------------------------
        LedgerHeading("Postings")
        // The same list for every posting: ranked by use and by the payee, and without the accounts
        // closed before the entry's date, as Fava's entry form offers them.
        val accountOptions = remember(vocabulary, date, payee) { vocabulary.accountsFor(date.trim(), payee) }
        FormGroup {
            rows.forEachIndexed { index, row ->
                if (index > 0) LedgerHairline(Modifier.padding(vertical = Measure.tight))
                PostingEditor(
                    index = index,
                    row = row,
                    vocabulary = vocabulary,
                    accountOptions = accountOptions,
                    defaultCommodity = commodity.trim(),
                    removable = rows.size > 2,
                    nextAccount = rows.getOrNull(index + 1)?.accountFocus,
                    moreDetails = moreDetails,
                    onRemove = { rows.removeAt(index) },
                )
            }
            SmallAction(
                text = stringResource(R.string.add_posting),
                describe = "Add another posting",
                onClick = { rows.add(PostingRow()) },
            )
        }

        // A posting left blank is the normal way to let Beancount finish the arithmetic, so this says what it
        // will write, quietly. An entry that does not balance is a problem, and the box below says so once.
        val inferredBlank = draft.postings.count { it.isElided } == 1
        LedgerReveal(visible = inferredBlank && residuals.isNotEmpty(), label = stringResource(R.string.residual)) {
            // What Beancount writes, which is the leftover rounded by the ledger's own tolerance.
            val inferred = remember(draft, format) { draft.inferredForBlank(format) }
            Notice(NoticeTone.QUIET, modifier = Modifier.padding(top = Measure.gap)) {
                Text(
                    // The residual is what the written postings add up to; the posting left
                    // blank receives its opposite, which is the figure the sentence names
                    // (-300.00 on one side must put 300.00 on the other, not -300.00).
                    text = "Beancount will put ${inferred.joinToString(", ") { format.format(it) }} " +
                        "on the posting with no amount.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // What is wrong, in the scroll beside the boxes it is about; only Save stays pinned. Not before anything
        // has been typed: an empty form is not wrong, it is empty. A refused Save brings the box into view.
        val problemsInView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
        LaunchedEffect(refusedSaves) {
            if (refusedSaves > 0) {
                androidx.compose.runtime.withFrameNanos { }
                problemsInView.bringIntoView()
            }
        }
        FormProblems(
            problems = if (dirty || form.saveAttempted) {
                form.shownUnreadableAmounts() + shownProblems.map { it.describe() }
            } else emptyList(),
            actions = {
            // Only a name the app would write: the reader takes more than Beancount's account rule does.
            val unopened = shownProblems.filterIsInstance<DraftProblem.UnknownAccount>().map { it.account }.distinct()
                .filter { io.github.pintofi.beanbook.core.domain.AccountName.problems(it, names).isEmpty() }
            if (onOpenAccount != null && (dirty || form.saveAttempted)) {
                unopened.forEach { account ->
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            // Opened on the entry's own date, or today when that is later: an account
                            // cannot be used before the day it opens.
                            val day = draft.date.takeIf { DATE_SHAPE.matches(it) } ?: today.toString()
                            onOpenAccount(
                                io.github.pintofi.beanbook.core.domain.DirectiveDraft.Open(
                                    date = minOf(day, today.toString()),
                                    account = account,
                                    currencies = emptyList(),
                                ),
                            )
                        },
                        modifier = Modifier.semantics { contentDescription = "Open the account $account" },
                    ) { Text("Open $account") }
                }
            }
            },
            modifier = Modifier.bringIntoViewRequester(problemsInView).padding(top = Measure.gap),
        )

        FormGap()

        // The promise the form makes, and the one moment in it that looks like the file: the
        // lines about to be written, in the source face, hung from the app's rule.
        RuledColumn {
            LedgerHeading("Will be written as")
            Text(
                // The entry, with the `document:` line its attachments will carry. No separate
                // `document` directive: an attachment belongs to this entry.
                text = saving?.preview
                    ?: savedPreview?.takeIf { draft == submitted }
                    ?: previewDraft.render(),
                style = LedgerType.source,
                // One line per line of the entry, however long: a long account name wrapped
                // under itself and made the preview look different from what is written. The box
                // scrolls sideways instead.
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    // The signature. When a save *commits*, the lines that were written
                    // are swept once by the app's rule. Keyed on the commit count, not on the
                    // message: the message changes to "Saving…" first and again to the
                    // result, and keying on it swept twice and swept refusals too.
                    .filedSweep(
                        key = committed.takeIf { it > committedBefore },
                        colour = BeancountTheme.ledger.rule,
                    )
                    .horizontalScroll(rememberScrollState())
                    .padding(Measure.indent)
                    .semantics { contentDescription = "Preview of the entry to be saved" },
            )
        }

        // Secondary actions stay with the form; Save is on the bar below it.
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.padding(top = Measure.snug),
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
            verticalArrangement = Arrangement.spacedBy(Measure.snug),
        ) {
            OutlinedButton(
                onClick = { namingTemplate = true },
                enabled = rows.any { it.account.isNotBlank() },
                modifier = Modifier.semantics { contentDescription = "Save this entry as a template" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.save_as_template)) }

            // The text editor is still there for an entry being edited: for a layout of one's
            // own, or a change the fields cannot make.
            editing?.let { session ->
                OutlinedButton(
                    onClick = session.onEditAsText,
                    modifier = Modifier.semantics { contentDescription = "Edit this entry as text instead" },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.edit_as_text_instead)) }
            }
        }

        if (editing == null) {
            saveTargets?.let { SaveToPicker(it, TRANSACTION_KIND, Modifier.padding(top = Measure.snug)) }
        }

        if (namingTemplate) {
            TemplateDialog(
                draft = draft,
                fallbackCurrency = commodity.trim(),
                existing = templates,
                onSave = { template ->
                    onSaveTemplate(template)
                    namingTemplate = false
                },
                onDismiss = { namingTemplate = false },
            )
        }
    }

    // Not before anything has been typed: an empty form is not wrong, it is empty, and
    // greeting it with "needs at least two postings" is noise the person did nothing to cause.
    // The button stays disabled either way.
    FormSaveBar(
        // What the write did, arriving beside the button that did it.
        message = saveState,
    ) {
        val save: () -> Unit = onClick@{
                // Pressed with something wrong: say all of it, and write nothing.
                if (problems.isNotEmpty() || unreadableAmounts.isNotEmpty()) {
                    form.saveAttempted = true
                    refusedSaves++
                    haptics.reject()
                    return@onClick
                }
                submitted = draft
                val what = if (editing != null) "Saving changes" else "Saving entry"
                saving = SavingForm(
                    preview = previewDraft.render(),
                    label = (if (hasDocuments) "$what with $documentsWord" else what) + "…",
                )
                // Pages first, then the entry that names them: `fava.plugins.link_documents`
                // reports "Document not found" for an entry whose `document:` metadata has no
                // `document` directive to link to, and a new error rolls the save back.
                if (capture != null && hasDocuments) {
                    capture.onFile(documentAccount, documentName.trim().ifBlank { null }) { paths ->
                        onSave(withDocuments(draft, paths))
                    }
                } else {
                    onSave(draft)
                }
            }
        val canSave = saving == null && draft != submitted
        val label: @Composable () -> Unit = {
            val inFlight = saving
            if (inFlight != null) {
                // Only the words. The working banner above the button already shows the save as it
                // goes, and a second animation on the button said the same thing twice.
                Text(inFlight.label)
            } else {
                val what = if (editing != null) "Save changes" else "Save entry"
                Text(if (hasDocuments) "$what with $documentsWord" else what)
            }
        }
        val targets = saveTargets.takeIf { editing == null }
        // Said beside Save, where it is pressed: the arrow can change it with the picker out of sight.
        targets?.let { SaveTargetLine(it) }
        SaveButton(save, canSave, targets, saving != null, label)
    }
    }
}

@Composable
private fun SaveTargetLine(targets: SaveTargets) {
    val file = targets.selected ?: targets.defaultFor(TRANSACTION_KIND) ?: return
    Text(
        stringResource(R.string.saves_to_file, file),
        modifier = Modifier.padding(bottom = Measure.snug),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis,
    )
}

/** Save, split where there is a choice of file: the second half picks where the entry is written. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SaveButton(
    save: () -> Unit,
    enabled: Boolean,
    targets: SaveTargets?,
    busy: Boolean,
    label: @Composable () -> Unit,
) {
    if (targets == null) {
        Button(
            onClick = save,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shapes = ButtonDefaults.shapes(),
        ) { label() }
        return
    }
    var choosing by remember { mutableStateOf(false) }
    val choose = stringResource(R.string.choose_save_file)
    SplitButtonLayout(
        modifier = Modifier.fillMaxWidth(),
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = save,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { label() }
        },
        trailingButton = {
            Box {
                SplitButtonDefaults.TrailingButton(
                    checked = choosing,
                    onCheckedChange = { choosing = it },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 52.dp).semantics { contentDescription = choose },
                ) { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) }
                SaveToMenu(targets, TRANSACTION_KIND, choosing, onDismiss = { choosing = false })
            }
        },
    )
}

/**
 * What saving means when the form holds an entry that is already in the file.
 *
 * @property original the entry as the form received it.
 * @property reformats whether saving rewrites the entry's spacing into the app's layout.
 * @property onEditAsText leaves the form for the entry's text.
 */
/** Where a shared text goes and, when a rule filled in the entry, the line that says which. */
data class SharedInto(
    val project: String,
    val ruleNote: String? = null,
    /** Keeps a rule made from this form; null where rules do not apply (a remote server). */
    val onMakeRule: ((io.github.pintofi.beanbook.core.domain.ShareRule) -> Unit)? = null,
    /** "Rent, due 1 January 2027" when the entry comes from a reminder rather than a share. */
    val reminder: String? = null,
    /** The shared text no layout fits, and what keeps a layout made from it. */
    val layoutSample: String? = null,
    val onMakeLayout: ((io.github.pintofi.beanbook.core.domain.MessageLayout) -> Unit)? = null,
    /** True when the entry is a bank message a layout already read. */
    val captured: Boolean = false,
)

data class EntryEditing(
    val original: TransactionDraft,
    val reformats: Boolean,
    val onEditAsText: () -> Unit,
)

/**
 * [draft] with a `document:` key for each filed path, by file name: the plugin matches a
 * `document:` value against the basename of each `document` directive.
 */
private fun withDocuments(draft: TransactionDraft, paths: List<String>): TransactionDraft =
    paths.fold(draft) { current, path ->
        val key = BeancountText.nextDocumentKey(current.metadata.keys)
        current.copy(metadata = current.metadata + (key to path.substringAfterLast('/')))
    }

/** "2 pages", "1 file", "1 page and 2 files". */
internal fun documentsLabel(pages: Int, files: Int): String = listOfNotNull(
    pages.takeIf { it > 0 }?.let { "$it page${if (it == 1) "" else "s"}" },
    files.takeIf { it > 0 }?.let { "$it file${if (it == 1) "" else "s"}" },
).joinToString(" and ")

/** Long enough that typing a document's name does not assemble the PDF on every letter. */
private const val PLANNED_NAME_DEBOUNCE_MS = 350L

/** A group of related fields: tight inside, so the group reads as one thing. */
@Composable
private fun FormGroup(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Measure.snug), content = content)
}

/** The space between two groups: wider than inside one, which is what makes them groups. */
@Composable
private fun FormGap() {
    androidx.compose.foundation.layout.Spacer(Modifier.heightIn(min = Measure.section))
}

/**
 * An action on the form: Material's own tonal button with an icon that says what it adds or does (a plus
 * only where it adds a row, as Add posting does), so it reads as something to press without competing with
 * Save, which is filled. It is the same button as on every other page, in the standard size and with the
 * standard icon padding; several sit on one line,
 * so the row that holds them spaces its lines as well as its items.
 */
@Composable
private fun SmallAction(
    text: String,
    describe: String,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Filled.Add,
) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = androidx.compose.material3.ButtonDefaults.ButtonWithIconContentPadding,
        modifier = Modifier.semantics { contentDescription = describe },
        shapes = ButtonDefaults.shapes(),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(androidx.compose.material3.ButtonDefaults.IconSize),
        )
        androidx.compose.foundation.layout.Spacer(
            Modifier.size(androidx.compose.material3.ButtonDefaults.IconSpacing),
        )
        Text(text)
    }
}

/**
 * Explanation for a field or a group of fields, below it and inset to start where the text inside
 * the field starts.
 *
 * One place and one look for every explanation in this form. It had two: Material's own
 * supporting text under the commodity-details field, and a heading above the metadata rows,
 * which sat at different distances from the edge and read as two different kinds of thing.
 */
@Composable
private fun FieldCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 16.dp, top = 4.dp),
    )
}

/**
 * Where a remove button sits beside a text field: the top of the row, pushed down so its centre
 * is the centre of the field's box.
 *
 * A row centred its button on the whole field, and a field with a hint or an error under it is
 * taller than its box, so the button slid down to the middle of box plus hint and no longer lined
 * up with anything. An outlined field is 56dp tall with 8dp above it for the floating label; the
 * button is 48dp, so (8 + 28) - 24 = 12dp puts the two centres together whatever sits below.
 */
private val RemoveButtonInset = 12.dp

/**
 * A remove button that looks like one.
 *
 * It was a "×" typed into a text button: a character the size of the label text, the colour of
 * a link, easy to miss and easy to hit instead of the field beside it. A tonal icon button is
 * the full 48dp target Material asks for, with an icon that reads as removal at a glance.
 */
@Composable
private fun RemoveButton(describe: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.material3.FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = describe },
    ) {
        Icon(
            androidx.compose.material.icons.Icons.Filled.Close,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * One posting: the account on its own line, the amount and commodity beneath it.
 *
 * The three used to share one line, which left the account -- the longest thing typed -- a
 * third of the width and the commodity a box too narrow for its own label. Top to bottom is
 * also how a posting reads in the file: where the money is, then how much of what.
 */
@Composable
private fun PostingEditor(
    index: Int,
    row: PostingRow,
    vocabulary: LedgerVocabulary,
    /** The accounts to offer, in the order to offer them: see [LedgerVocabulary.accountsFor]. */
    accountOptions: List<String>,
    /** What an empty commodity box stands for: the ledger's operating currency, usually. */
    defaultCommodity: String,
    removable: Boolean,
    /** The next posting's account box, which the keyboard's Next key leads to from this amount; null on the last. */
    nextAccount: FocusRequester?,
    /** Whether the buttons that add commodity details and a detail are shown. */
    moreDetails: Boolean,
    onRemove: () -> Unit,
) {
    // The first posting's amount is the large field above the form, so it has none here.
    val ownAmount = index > 0
    // Where Next goes from the account: to the amount still to be typed, else to the next posting.
    val afterAccount = {
        if (!ownAmount && row.amount.isNotBlank() && nextAccount != null) nextAccount else row.amountFocus
    }
    Column(verticalArrangement = Arrangement.spacedBy(Measure.snug)) {
        Row(verticalAlignment = Alignment.Top) {
            SuggestingField(
                value = row.account,
                onValueChange = { row.account = it },
                label = "Account ${index + 1}",
                suggestions = accountOptions,
                describe = "Account for posting ${index + 1}",
                matcher = AccountSuggestions::matching,
                modifier = Modifier.weight(1f).whenLeft { row.accountLeft = true }
                    .focusRequester(row.accountFocus).focusProperties { next = afterAccount() },
                imeAction = ImeAction.Next,
                onPicked = { afterAccount().requestFocus() },
            )
            if (removable) {
                androidx.compose.foundation.layout.Spacer(Modifier.width(Measure.tight))
                RemoveButton("Remove posting ${index + 1}", Modifier.padding(top = RemoveButtonInset), onRemove)
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
            verticalAlignment = Alignment.Top,
        ) {
            if (ownAmount) {
                AmountField(
                    value = row.amount,
                    onValueChange = { row.amount = it },
                    placeholder = "optional",
                    // Even halves: at 3:2 the commodity box was too narrow for "Commodity · PKR",
                    // and the default it falls back to was cut off its own label.
                    modifier = Modifier.weight(1f).whenLeft { row.amountLeft = true }
                        .focusRequester(row.amountFocus)
                        .focusProperties { if (nextAccount != null) next = nextAccount },
                    imeAction = if (nextAccount != null) ImeAction.Next else ImeAction.Done,
                )
            }
            SuggestingField(
                value = row.commodity,
                onValueChange = { row.commodity = it },
                label = stringResource(R.string.commodity),
                suggestions = vocabulary.currencies,
                describe = "Commodity for posting ${index + 1}",
                transform = { it.uppercase().filterNot(Char::isWhitespace) },
                // The commodity an empty box falls back to, shown in it (device audit
                // 2026-10-10: the box was blank although the ledger declares one, so nothing on
                // screen said what the amount would be in).
                placeholder = defaultCommodity.ifBlank { null },
                modifier = Modifier.weight(1f),
            )
        }
        if (row.showDetails) {
            Column {
                Row(verticalAlignment = Alignment.Top) {
                    OutlinedTextField(
                        value = row.details,
                        onValueChange = { row.details = it },
                        label = { Text(stringResource(R.string.commodity_details)) },
                        placeholder = { Text(stringResource(R.string.s_400_00_pkr_120_05_pkr)) },
                        singleLine = true,
                        textStyle = LedgerType.source,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "Commodity details for posting ${index + 1}" },
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.width(Measure.tight))
                    RemoveButton(
                        "Remove commodity details from posting ${index + 1}",
                        Modifier.padding(top = RemoveButtonInset),
                    ) {
                        row.details = ""
                        row.showDetails = false
                    }
                }
                FieldCaption("Written after the amount, as the file writes a lot or price.")
            }
        }
        MetadataEditor(
            rows = row.metadata,
            label = stringResource(R.string.these_details_are_about_this_posting_onl),
            describe = { "posting ${index + 1}" },
            showAddButton = false,
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
        ) {
            if (!row.showDetails && moreDetails) {
                SmallAction(
                    text = stringResource(R.string.commodity_details),
                    icon = Icons.Filled.CurrencyExchange,
                    describe = "Add commodity details to posting ${index + 1}",
                    onClick = { row.showDetails = true },
                )
            }
            if (moreDetails || row.metadata.isNotEmpty()) {
                SmallAction(
                    text = if (row.metadata.isEmpty()) "Detail" else "Another detail",
                    icon = Icons.AutoMirrored.Filled.Notes,
                    describe = if (row.metadata.isEmpty()) {
                        "Add a detail to posting ${index + 1}"
                    } else {
                        "Add another detail to posting ${index + 1}"
                    },
                    onClick = { row.metadata.add(MetadataRow()) },
                )
            }
        }
    }
}

/**
 * Tags or links, one box each.
 *
 * Beancount writes them after the narration -- `#trip-2026` and `^invoice-4411` -- and neither
 * may contain a space, so a space typed here is dropped as it is typed rather than refused at
 * save. The sigil is accepted and stripped, because people type it. Suggestions are the ones
 * the ledger already uses, which is what keeps a tag from being spelled three ways.
 */
@Composable
private fun WordEditor(
    rows: MutableList<WordRow>,
    kind: String,
    sigil: String,
    suggestions: List<String>,
) {
    rows.forEachIndexed { index, word ->
        Row(verticalAlignment = Alignment.Top) {
            SuggestingField(
                value = word.value,
                onValueChange = { word.value = it },
                label = if (rows.size == 1) kind else "$kind ${index + 1}",
                suggestions = suggestions,
                describe = "$kind ${index + 1}",
                transform = { typed -> typed.removePrefix(sigil).filterNot(Char::isWhitespace) },
                trailingIcon = null,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.width(Measure.tight))
            RemoveButton(
                "Remove ${kind.lowercase()} ${index + 1}",
                Modifier.padding(top = RemoveButtonInset),
            ) { rows.removeAt(index) }
        }
    }
}

/**
 * The page editor, over the whole screen, from inside the entry form.
 *
 * It used to be composed straight into the form's scrolling column, so a page you were trying
 * to straighten appeared as a panel a few hundred pixels tall between two text fields --
 * while the same editor opened from Documents took the whole screen. A dialog with the
 * platform's width limit turned off is the ordinary way to give a screen-sized task a screen
 * from a place that is not one.
 */
@Composable
private fun PageEditorOverlay(
    capture: DocumentCaptureHandle,
    startAt: Int,
    onDone: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDone,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        androidx.compose.material3.Surface(modifier = Modifier.fillMaxSize()) {
            PageReviewScreen(
                pages = capture.pages,
                fileFor = capture.fileFor,
                startAt = startAt,
                review = capture.review,
                onDone = onDone,
                onAddPage = { onDone(); capture.onStartScanning() },
            )
        }
    }
}

@Composable
internal fun Suggestions(
    values: List<String>,
    kind: String,
    current: String = "",
    onPick: (String) -> Unit,
) {
    // A suggestion identical to what is already in the field does nothing when tapped, and
    // reads as though the app has not noticed what was typed -- a lone "USD" chip under a
    // currency field already saying USD.
    val offered = values.filter { it != current.trim() }
    if (offered.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // No cap: this row scrolls horizontally, so taking six hid matches the vocabulary had
        // already found rather than saving any space.
        offered.forEach { value ->
            AssistChip(
                onClick = { onPick(value) },
                label = { Text(value.substringAfterLast(':')) },
                modifier = Modifier.semantics { contentDescription = "Use $kind $value" },
            )
        }
    }
}

/**
 * Names a template, and manages the ones already saved.
 *
 * Deleting is here rather than behind a long-press because a destructive action has to name
 * its scope (destructive actions are named and undoable): the row says which template goes, and nothing else in
 * the app is touched — a template is prefill, so removing one cannot affect the ledger.
 */
@Composable
private fun TemplateDialog(
    draft: TransactionDraft,
    fallbackCurrency: String,
    existing: List<EntryTemplate>,
    onSave: (EntryTemplate) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    val replaced = existing.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    // Saving over a template keeps its reminder: the form it was made from knows nothing about one.
    val candidate = EntryTemplate.from(name, draft, fallbackCurrency).copy(repeat = replaced?.repeat)
    val problems = candidate.validate()
    val replaces = replaced != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_as_template)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    stringResource(R.string.template_applied_note),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.template_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (replaces) {
                    Text(
                        "Replaces the template already called \"${name.trim()}\"." +
                            if (replaced?.repeat != null) " ${stringResource(R.string.reminder_kept_note)}" else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                // Shown while typing rather than on save: a template that could never
                // produce a valid entry is refused now, not on the day it is used.
                problems.filterNot { it is DraftProblem.MissingText }.forEach { problem ->
                    MessageBox(problem.describe(), kind = NoticeKind.ERROR)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(
                onClick = { onSave(candidate) },
                enabled = problems.isEmpty(),
            ) { Text(stringResource(R.string.save_template)) }
        },
        dismissButton = { OutlinedButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
}


/**
 * Metadata pairs, on a transaction or on one posting.
 *
 * Collapsed until asked for. Almost no entry carries metadata, and a pair of empty fields on
 * every posting would make the common case worse to serve the rare one.
 *
 * Keys are validated by `TransactionDraft.validate`, so a key Beancount cannot parse is
 * reported beside the others rather than written into the file and discovered on the next
 * load.
 */
@Composable
private fun MetadataEditor(
    rows: MutableList<MetadataRow>,
    label: String,
    describe: () -> String,
    /** Whether this editor draws its own add button, or the form's action row does. */
    showAddButton: Boolean = false,
) {
    if (rows.isEmpty()) {
        if (showAddButton) {
            SmallAction(
                text = stringResource(R.string.detail),
                icon = Icons.AutoMirrored.Filled.Notes,
                describe = "Add a detail to ${describe()}",
                onClick = { rows.add(MetadataRow()) },
            )
        }
        return
    }

    rows.forEachIndexed { index, meta ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
            verticalAlignment = Alignment.Top,
        ) {
            OutlinedTextField(
                value = meta.key,
                onValueChange = { meta.key = it },
                label = { Text(stringResource(R.string.key)) },
                singleLine = true,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = "Detail ${index + 1} key for ${describe()}"
                },
            )
            OutlinedTextField(
                value = meta.value,
                onValueChange = { meta.value = it },
                label = { Text(stringResource(R.string.value)) },
                singleLine = true,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = "Detail ${index + 1} value for ${describe()}"
                },
            )
            RemoveButton(
                "Remove detail ${index + 1} from ${describe()}",
                Modifier.padding(top = RemoveButtonInset),
            ) { rows.removeAt(index) }
        }
    }
    FieldCaption(label)
}

/**
 * Photograph a receipt while entering the transaction it belongs to.
 *
 * The pages are filed as soon as the user says so, before the transaction is saved, so the
 * ledger never names a file that is not there yet (invariant 5). The cost is that abandoning
 * the entry leaves the PDF on disk — visible in Organize as an unfiled document, where it can
 * be filed or deleted, rather than lost.
 */
@Composable
private fun AttachDocumentSection(
    capture: DocumentCaptureHandle,
    attached: List<String>,
    onNameChange: (String) -> Unit,
) {

    // What to call it, if the user wants to.
    var documentName by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(documentName) { onNameChange(documentName) }
    var editingPages by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        attached.forEach { path ->
            Text(
                "Attached: ${path.substringAfterLast('/')}",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Straight into the scanner. The permission is requested here, at the moment the
        // camera is actually wanted, rather than being assumed from a screen the user may
        // never have opened -- attaching a photo from entry used to fail silently on a device
        // that had never visited Documents.
        val cameraGranted = rememberCameraPermission()
        var granted by remember(cameraGranted) { mutableStateOf(cameraGranted) }
        val askForCamera = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { allowed ->
            granted = allowed
            if (allowed) capture.onStartScanning()
        }

        // An action, drawn as one. Text that happens to respond to a tap reads as a
        // label until somebody guesses; an outlined button says what it is before it is
        // touched, which is what Material means by an affordance.
        OutlinedButton(
            onClick = {
                if (granted) capture.onStartScanning()
                else askForCamera.launch(Manifest.permission.CAMERA)
            },
            modifier = Modifier.semantics {
                contentDescription = "Scan a document for this transaction"
            },
            shapes = ButtonDefaults.shapes(),
        ) {
            Icon(
                Icons.Filled.PhotoCamera,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(stringResource(R.string.scan_a_document))
        }

        // Attached files, each with its own way out.
        val files by capture.attachedFiles.collectAsState()
        val pictures by capture.attachedPictures.collectAsState()
        // A tidied picture becomes a page; it is opened in the page editor once it is one, to be checked.
        var openLastPage by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(openLastPage, capture.pages.size) {
            if (openLastPage && capture.pages.size > 0) {
                editingPages = capture.pages.size - 1
                openLastPage = false
            }
        }
        files.forEachIndexed { index, name ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis,
                    modifier = Modifier.weight(1f),
                )
                if (pictures.getOrNull(index) == true) {
                    val tidy = stringResource(R.string.tidy_file_description, name)
                    OutlinedButton(
                        onClick = { capture.onTidyFile(index) { openLastPage = true } },
                        modifier = Modifier.padding(end = 4.dp).semantics { contentDescription = tidy },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.tidy_as_a_scan)) }
                }
                RemoveButton("Remove the attached file $name") { capture.onRemoveFile(index) }
            }
        }

        if (!capture.pages.isEmpty || files.isNotEmpty()) {
            run {
                // One row of thumbnails and one way in, rather than four text buttons under
                // every page: tapping a page opens the editor at it, where rotating,
                // cropping and re-rendering are done on the page itself.
                if (!capture.pages.isEmpty) Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    capture.pages.pages.forEachIndexed { index, page ->
                        androidx.compose.material3.Surface(
                            onClick = { editingPages = index },
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.semantics {
                                contentDescription = "Edit page ${index + 1} of ${capture.pages.size}"
                            },
                        ) {
                            PageThumbnail(
                                file = capture.fileFor(page.source),
                                label = "Page ${index + 1}",
                                page = page,
                            )
                        }
                    }
                }
                if (!capture.pages.isEmpty) {
                    Text(
                        pluralStringResource(R.plurals.pages_note, capture.pages.size, capture.pages.size),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                OutlinedTextField(
                    value = documentName,
                    onValueChange = { documentName = it },
                    label = { Text(stringResource(R.string.name_optional)) },
                    placeholder = { Text(stringResource(R.string.grocery_receipt)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "What to call this document" },
                )
                // No button. Filing is part of saving the entry: a receipt photographed
                // *for this transaction* belongs to it, and asking the user to press a second
                // button to make that true was a step whose only possible outcome, if they
                // missed it, was a page filed under nothing.
                Text(
                    "${documentsLabel(capture.pages.size, files.size).replaceFirstChar { it.uppercase() }} " +
                        "will be saved with this entry and linked from it when you save.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    editingPages?.let { index ->
        PageEditorOverlay(capture, index) { editingPages = null }
    }
}

/** The preview and button label the form showed when Save was tapped. */
private data class SavingForm(val preview: String, val label: String)

private val DATE_SHAPE = Regex("""\d{4}-\d{2}-\d{2}""")

/** How long typing must pause before the entry is kept. */
private const val DRAFT_WAIT_MS = 300L
