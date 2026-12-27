package io.github.pintofi.beanbook.app

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.about.helpLink
import io.github.pintofi.beanbook.app.ui.AppDataUi
import io.github.pintofi.beanbook.app.ui.DocumentCaptureHandle
import io.github.pintofi.beanbook.app.ui.EditAccountDetails
import io.github.pintofi.beanbook.app.ui.EditableFile
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.ScannerScreen
import io.github.pintofi.beanbook.app.ui.ScheduleEncryption
import io.github.pintofi.beanbook.app.web.AllowlistWebViewClient
import io.github.pintofi.beanbook.core.data.MirrorAction
import io.github.pintofi.beanbook.core.data.ProjectSummary
import io.github.pintofi.beanbook.core.data.RestoreStaged
import io.github.pintofi.beanbook.core.domain.CapturedPages
import io.github.pintofi.beanbook.core.domain.DirectiveDraft
import io.github.pintofi.beanbook.core.domain.DocumentRow
import io.github.pintofi.beanbook.core.domain.EntryTemplate
import io.github.pintofi.beanbook.core.domain.JournalEntry
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import io.github.pintofi.beanbook.core.engine.EngineStatus
import java.io.File as JavaFile
import java.time.LocalDate
// The app shell: the destinations, and the scaffold that holds them.
//
// Split out of MainActivity.kt, which had grown to 2088 lines holding an activity and every
// composable in the app. Nothing moved here changed except visibility: a top-level `private`
// is file-scoped in Kotlin, so what these files share had to become `internal`.
/** How More's menu and the page beside it share a wide window. */
private const val MENU_PANE = 0.4f
private const val SECTION_PANE = 0.6f

/** The sections of the More hub. Projects first: it is the one people look for. */
internal enum class MoreSection(val label: String) {
    PROJECTS("Ledgers"),
    FILES("Files"),
    ACCOUNTS("Accounts"),
    ENTRY_FILES("Entry files"),
    DOCUMENTS("Documents"),
    BACKUP("Backup"),
    MIRROR("Mirror"),
    REMOTE("Remote"),
    SHARING("Share on Wi-Fi"),
    PLUGINS("Plugins"),
    APPEARANCE("Appearance"),
    SCRIPTS("Scripts"),
    LICENCES("Licences"),
    DIAGNOSTICS("Diagnostics"),
    ABOUT("About"),
}

/**
 * Everything the Reports surface needs to show a *remote* Fava instead of the embedded one.
 *
 * Non-null exactly when a remote server is connected, so the Reports tab does not have to
 * reason about connection state — if this is here, remote is what the user is looking at.
 */
class RemoteReports(
    val url: String,
    val origins: Set<String>,
    val auth: () -> AllowlistWebViewClient.HttpAuth?,
)


/**
 * Whether the add button belongs on screen.
 *
 * **This takes no layout, and that is the point.** The condition once included
 * `layout == PaneLayout.COMPACT`, copied from the bottom bar without thinking, and since Add
 * had stopped being a destination when it became this button, gating the button by screen
 * width left a tablet with no way to add an entry at all. Every test passed: they render
 * composables at one width, and none of them asks whether the app can reach its own primary
 * action.
 *
 * Keeping the decision here, with no width to consult, is what stops that being written
 * again — a test would only catch it afterwards.
 *
 * Add appears on the surfaces that show the ledger. Not on More, where it covered a row of
 * the list; not on Reports, which is a Fava page whose layout is not ours to float things
 * over; not while the form is already open, where a button that opens it is noise; and not
 * before there is a ledger to add to.
 */
internal fun showsAddAction(selected: Surface, adding: Boolean, hasLedger: Boolean, reading: Boolean = false): Boolean =
    !adding &&
        !reading &&
        hasLedger &&
        selected in setOf(Surface.HOME, Surface.JOURNAL, Surface.BALANCES)

/**
 * The places the app can be. Adding an entry is deliberately not one of them: it is an
 * action, and Material puts an action of the highest importance in a FAB rather than in the
 * navigation bar, which is for destinations. Removing it is also what brings the bar to the
 * five destinations Material asks for.
 */
internal enum class Surface(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME("Home", Icons.Outlined.Home),
    JOURNAL("Journal", Icons.AutoMirrored.Outlined.List),
    BALANCES("Balances", Icons.Outlined.AccountBalance),
    REPORTS("Reports", Icons.Outlined.BarChart),
    // The hub docs/ux.md 2 asks for: documents now, backup and settings as they arrive.
    // Projects lives here rather than in the bar so six destinations still fit a phone.
    MORE("More", Icons.Outlined.MoreHoriz),
}

/**
 * How one place in the app becomes another.
 *
 * Three cases, in the order they take precedence. Opening or closing the entry form is
 * hierarchical whatever else changes, because the form is a thing on top of a destination.
 * Entering or leaving a More section is hierarchical too. Everything else is a move between
 * peers, and its direction is which way along the bar the destination sits -- so Home to
 * Reports travels the same way as Home to Journal, only further.
 */
internal fun surfaceMove(
    from: Triple<Surface, Boolean, MoreSection?>,
    to: Triple<Surface, Boolean, MoreSection?>,
): io.github.pintofi.beanbook.app.ui.Move {
    val (fromSurface, fromAdding, fromSection) = from
    val (toSurface, toAdding, toSection) = to
    return when {
        // The form comes out of the button that opened it and goes back into it.
        fromAdding != toAdding ->
            if (toAdding) {
                io.github.pintofi.beanbook.app.ui.Move.outOf(io.github.pintofi.beanbook.app.ui.Move.action)
            } else {
                io.github.pintofi.beanbook.app.ui.Move.backInto(io.github.pintofi.beanbook.app.ui.Move.action)
            }

        fromSection != toSection && (fromSection == null || toSection == null) ->
            if (toSection != null) {
                io.github.pintofi.beanbook.app.ui.Move.deeper()
            } else {
                io.github.pintofi.beanbook.app.ui.Move.back()
            }

        // Reports is Fava's own page in a WebView. Sliding a browser window costs a
        // full-screen layer for every frame of the transition and says nothing the
        // destination bar has not already said, so that one move is a cut.
        fromSurface == Surface.REPORTS || toSurface == Surface.REPORTS ->
            io.github.pintofi.beanbook.app.ui.Move.instant

        fromSurface != toSurface ->
            io.github.pintofi.beanbook.app.ui.Move.peer(forward = toSurface.ordinal > fromSurface.ordinal)

        // One More section replacing another, or nothing anyone can see: no axis, because
        // nothing about the two says which is to the left of the other.
        else -> io.github.pintofi.beanbook.app.ui.Move.none
    }
}

@Composable
internal fun LedgerApp(
    engineStatus: EngineStatus,
    ledger: LedgerSnapshot?,
    token: String?,
    /** The surface a launching widget asked for, if any. */
    openOn: String? = null,
    /** Counts requests to open the entry form; it only ever opens it, so a form already open is left as it is. */
    addRequest: Int = 0,
    sharedEntry: SharedPrefill? = null,
    onSharedApplied: (used: Boolean) -> Unit = {},
    debuggingAllowed: Boolean,
    onOpenExternally: (Uri) -> Unit,
    onSaveEntry: (TransactionDraft) -> Unit,
    onEditEntry: (JournalEntry) -> Unit = {},
    onDeleteEntry: (JournalEntry) -> Unit = {},
    templates: List<EntryTemplate>,
    onSaveTemplate: (EntryTemplate) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    documentCapture: DocumentCaptureHandle,
    documents: List<DocumentRow>,
    diagnostics: io.github.pintofi.beanbook.app.ui.DiagnosticsUi,
    backup: io.github.pintofi.beanbook.app.ui.BackupUi,
    mirror: io.github.pintofi.beanbook.app.ui.MirrorUi,
    remote: io.github.pintofi.beanbook.app.ui.RemoteUi,
    themeChoice: io.github.pintofi.beanbook.app.ui.theme.ThemeChoice,
    dynamicColour: Boolean,
    onThemeChoice: (io.github.pintofi.beanbook.app.ui.theme.ThemeChoice) -> Unit,
    onDynamicColour: (Boolean) -> Unit,
    hideWidgetAmounts: Boolean,
    onHideWidgetAmounts: (Boolean) -> Unit,
    plugins: io.github.pintofi.beanbook.app.ui.PluginsUi,
    /** Modules the open ledger names, and the way to add or remove one. */
    recoveryNotice: String?,
    onDismissRecovery: () -> Unit,
    onSaveDirective: (io.github.pintofi.beanbook.core.domain.DirectiveDraft) -> Unit,
    saveTargets: io.github.pintofi.beanbook.app.ui.SaveTargets? = null,
    entryFiles: io.github.pintofi.beanbook.app.ui.EntryFilesSettings? = null,
    entryDraft: io.github.pintofi.beanbook.app.ui.EntryDraftHandle? = null,
    onOpenAccount: ((io.github.pintofi.beanbook.core.domain.DirectiveDraft) -> Unit)? = null,
    entryAsWritten: (suspend (io.github.pintofi.beanbook.core.domain.JournalEntry) ->
        io.github.pintofi.beanbook.core.domain.TransactionDraft?)? = null,
    onEditAccountDetails: EditAccountDetails? = null,
    saveState: String?,
    /** Entries committed from the form this session; a change closes the form. */
    entryCommits: Int = 0,
    /** An entry already in the file, open in the entry form; null when none is. */
    editSession: EntryEditSession? = null,
    /** Ends the engine and the app and opens it again. */
    onRestartApp: () -> Unit = {},
    onEngineRetry: () -> Unit = {},
    onDeleteEntries: (List<io.github.pintofi.beanbook.core.domain.JournalEntry>) -> Unit = {},
    onEngineUnreachable: () -> Unit = {},
    projects: List<ProjectSummary>,
    projectsUi: io.github.pintofi.beanbook.app.ui.ProjectsUi,
    editor: io.github.pintofi.beanbook.app.ui.EditorUi,
    documentsUi: io.github.pintofi.beanbook.app.ui.DocumentsUi,
    activeProjectId: String?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Seeded from the widget that launched the app, when one did. Keyed on `openOn` so a
    // second widget tap while the app is already alive still lands where it asked.
    // `openOn` is a surface, or `MORE:SECTION` for a page inside More, with a `#serial` after it when it
    // is a request to move again to the same place.
    val request = openOn?.substringBefore('#')
    var selected by remember(openOn) {
        mutableStateOf(Surface.entries.firstOrNull { it.name == request?.substringBefore(':') } ?: Surface.HOME)
    }
    // The add form, shown over whichever destination is open. The widget's Quick Add tile
    // still asks for "ADD" by name, and that has to keep working now that it is no longer a
    // destination -- landing on Home instead of the form would be a silent regression.
    var adding by remember { mutableStateOf(addRequest > 0) }
    // Asking for another page still closes the form, as it did; asking for the form never closes or resets it.
    androidx.compose.runtime.LaunchedEffect(openOn) { adding = false }
    // A file chosen in the form is for that entry only, not for the next one of another kind.
    androidx.compose.runtime.LaunchedEffect(adding) { if (!adding) saveTargets?.onSelect(null) }
    androidx.compose.runtime.LaunchedEffect(addRequest) { if (addRequest > 0) adding = true }

    // Whether anything has been typed into the open form, and what to do once the user has
    // decided. Leaving a half-written entry by tapping a destination is one tap away
    // now that the bar works while the form is open, so it asks first -- nothing is written
    // to the ledger either way, but retyping an entry is the user's time.
    var addDirty by remember { mutableStateOf(false) }
    var confirmingLeave by remember { mutableStateOf<(() -> Unit)?>(null) }

    /** Leaves the entry form, asking first when there is something to lose. */
    fun leavingAdd(then: () -> Unit) {
        if (adding && addDirty) confirmingLeave = then else then()
    }

    // Where the user stands inside More: empty is the list of sections, and each further
    // entry is a section opened from the one before it -- About, then Licences from About.
    // A stack rather than one section, so Back goes up one page instead of all the way out,
    // and so tapping the More tab can put the user back at its list.
    var moreStack by remember(openOn) {
        val named = request?.substringAfter(':', "")
        mutableStateOf(listOfNotNull(MoreSection.entries.firstOrNull { it.name == named }))
    }
    // The Journal entry being read, by [entryId]. Saved, so turning the phone keeps the page open.
    var openEntry by rememberSaveable(openOn) { mutableStateOf<String?>(null) }
    val moreSection = moreStack.lastOrNull()
    // Opening the section already open would stack it twice; `null` closes the top one.
    fun openSection(section: MoreSection?) {
        moreStack = when {
            section == null -> moreStack.dropLast(1)
            moreStack.lastOrNull() == section -> moreStack
            else -> moreStack + section
        }
    }
    // A save that committed closes the form and shows the entry where it now lives. The
    // form stayed open after every save and still counted as holding something, so closing
    // it asked whether to discard an entry that was already in the file.
    //
    // Keyed on the count of commits, never on the message: "Saving…" and a refusal both change
    // the message, and neither is a reason to leave. The only wait is the signature sweep over
    // the lines just written -- the write is already durable and re-parsed by the time this
    // runs, so the pause is choreography after the fact, not a guess about I/O -- and there is
    // no wait at all when the user has turned animation off.
    val motion = io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled.current
    var seenCommits by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(entryCommits) }
    androidx.compose.runtime.LaunchedEffect(entryCommits) {
        if (entryCommits == seenCommits) return@LaunchedEffect
        seenCommits = entryCommits
        if (!adding) return@LaunchedEffect
        if (motion) {
            kotlinx.coroutines.delay(io.github.pintofi.beanbook.app.ui.theme.Motion.SAVE_ACKNOWLEDGE_MS.toLong())
        }
        addDirty = false
        confirmingLeave = null
        adding = false
        moreStack = emptyList()
        openEntry = null
        selected = Surface.JOURNAL
    }

    // Editing opens the entry form, the same one Add uses, and leaving the form -- by
    // saving, discarding, Back or a destination -- ends the edit.
    var editOpen by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(editSession?.editing?.original) {
        if (editSession != null) {
            adding = true
            editOpen = true
        } else if (editOpen) {
            // The edit ended somewhere else -- "Edit as text instead" -- so the form goes too.
            editOpen = false
            adding = false
        }
    }
    androidx.compose.runtime.LaunchedEffect(adding) {
        if (!adding) editSession?.onClose?.invoke()
    }

    // An entry being entered again. Held here because applying it means switching to
    // the Add surface, which this composable owns; cleared once the form has taken it.
    var pendingClone by remember { mutableStateOf<TransactionDraft?>(null) }
    // A share never replaces an entry being typed or one kept from before: it would be lost without a word.
    val shareFits = !addDirty && entryDraft?.restored == null && editSession == null
    val context = androidx.compose.ui.platform.LocalContext.current
    val shareNotUsed = androidx.compose.ui.res.stringResource(R.string.share_not_used)
    androidx.compose.runtime.LaunchedEffect(sharedEntry) {
        if (sharedEntry != null && !shareFits) {
            android.widget.Toast.makeText(
                context,
                sharedEntry.notUsed ?: shareNotUsed,
                android.widget.Toast.LENGTH_LONG,
            ).show()
            onSharedApplied(false)
        }
    }

    // A destination tap goes to that destination's own root. Leaving More and coming back to
    // a section opened minutes ago is not where anybody means to arrive.
    fun goTo(surface: Surface) {
        adding = false
        moreStack = emptyList()
        openEntry = null
        selected = surface
    }

    // Back walks out the way the user came in, rather than leaving the app from wherever
    // they happen to be standing. One handler over one stack: this was four handlers
    // whose `enabled` conditions each repeated every condition above them, so opening a
    // fifth thing meant editing the other four -- and forgetting one silently broke Back,
    // which is what happened when the add form became a button.
    //
    // Disabled once the stack has nothing left, so the system takes Back and the app closes
    // from Home. That is what the platform expects of a top-level destination, and what
    // predictive back animates against.
    //
    // One handler whether or not the form holds something: swapping two would register the new one
    // last, ahead of the handlers inside the page. Only the preview under the finger is switched off,
    // for a changed form and for Fava's WebView.
    val stack = Backstack(
        tab = selected,
        overlays = buildList {
            moreStack.forEach { add(Overlay.Section(it)) }
            if (openEntry != null && selected == Surface.JOURNAL) add(Overlay.Entry)
            if (adding) add(Overlay.AddEntry)
        },
    )
    // Breakpoints from docs/ux.md §7. Measured from the window, not the device: a phone in
    // landscape, a foldable half-open and a freeform window are all "how wide is the window
    // right now", and asking the device instead gets every one of them wrong.
    val windowWidth = LocalConfiguration.current.screenWidthDp
    val layout = when {
        windowWidth < 600 -> PaneLayout.COMPACT
        windowWidth < 840 -> PaneLayout.MEDIUM
        else -> PaneLayout.EXPANDED
    }
    // With two panes, More's pages and an open entry stay beside their list; narrower, each is a page over the app.
    val wide = layout == PaneLayout.EXPANDED
    var panes by remember { mutableStateOf(wide) }
    // A section moving between its page and the pane beside the menu is in neither for one frame,
    // so what it saves on the way out is there to be read on the way in.
    val turning = wide != panes
    androidx.compose.runtime.LaunchedEffect(wide) { panes = wide }
    val arrangement = panes to turning
    /** Opens a page of More from anywhere; with two panes it is shown inside the More destination. */
    fun showSection(section: MoreSection?) {
        if (section != null && panes) selected = Surface.MORE
        openSection(section)
    }
    androidx.compose.runtime.LaunchedEffect(panes) {
        if (panes && moreStack.isNotEmpty()) selected = Surface.MORE
    }
    // Accounts, opened from the entry form and back to it.
    val dropMessage = { (context.applicationContext as? BeancountApplication)?.dropActivityMessage?.invoke() ?: Unit }
    var wanted by remember { mutableStateOf<io.github.pintofi.beanbook.app.ui.AccountRequest?>(null) }
    val overForm = wanted != null
    androidx.compose.runtime.LaunchedEffect(adding) { if (!adding) wanted = null }
    val formCount = remember { intArrayOf(0) }
    val formSerial = remember(adding) { if (adding) ++formCount[0] else formCount[0] }
    // An entry that is no longer in the ledger has no page. Not while the ledger is being read again.
    androidx.compose.runtime.LaunchedEffect(ledger, openEntry) {
        if (ledger != null && openEntry != null && ledger.journal.none { entryId(it) == openEntry }) openEntry = null
    }
    val openPages = buildList {
        if (!panes) {
            if (!turning) moreStack.forEach { add(Shown.Section(it)) }
            openEntry?.takeIf { selected == Surface.JOURNAL }?.let { add(Shown.Entry(it)) }
        }
        if (adding) add(Shown.Form(formSerial))
        if (adding && overForm) add(Shown.Section(MoreSection.ACCOUNTS, overForm = true))
    }
    fun closePage(shown: Shown) {
        when (shown) {
            is Shown.Form -> leavingAdd { adding = false }
            is Shown.Entry -> openEntry = null
            is Shown.Section -> if (shown.overForm) {
                wanted = null
                dropMessage()
            } else {
                openSection(null)
            }
        }
    }

    // Pages handle their own Back; this is for what has no page: another tab, and the panes of a wide window.
    val backProgress = ledgerBack(
        enabled = openPages.isEmpty() && stack.back() != null,
        preview = selected != Surface.REPORTS,
    ) {
        leavingAdd {
            stack.back()?.let { previous ->
                adding = previous.isAdding
                if (Overlay.Entry !in previous.overlays) openEntry = null
                moreStack = previous.overlays.filterIsInstance<Overlay.Section>().map { it.section }
                selected = previous.tab
            }
        }
    }

    // Scanning takes the whole window, above the rail, the bars and the navigation. It is a
    // mode rather than a destination: you enter it, shoot a stack of pages, and leave, and
    // chrome around the viewfinder would make it look like a form with a camera in it.
    //
    // Drawn *over* the app rather than instead of it. Returning early took the entry
    // form out of composition, and everything typed into it went with it: fill in a payee
    // and two postings, scan the receipt, and come back to an empty form holding one page.
    // Underneath, the app stays composed and keeps its state; it is hidden from accessibility
    // services while the scanner is up, so a screen reader does not wander into a form the
    // camera is covering.
    val scanning = documentCapture.scanning
    // The add button steps aside while the page is read downwards. Reset
    // on every move, so a destination always opens with its button in view.
    val actionScroll = remember { ActionScroll() }
    var actionHeld by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(selected, ledger) { actionScroll.reset() }
    // Beside the list, an open entry leaves the rail's add button where it is.
    val addBesideEntry = layout == PaneLayout.EXPANDED && railHoldsAdd()
    val reading = panes && openEntry != null && selected == Surface.JOURNAL && !addBesideEntry
    // Pages cover the whole window, so what is under them does not change when one opens.
    val addable = showsAddAction(selected, adding = false, hasLedger = ledger != null, reading = reading)
    // What the form's save bar says: only what happened since this form opened. The
    // message is shared with deletes and document filing, and a refused delete from the
    // Journal used to greet the next new entry in red on its sticky bar.
    val staleMessage = remember(adding, editSession) { saveState }
    val formMessage = saveState.takeIf { it != staleMessage }
    // A tap on empty page lets go of the field being typed in, as platform text fields
    // do: the keyboard and the suggestions under the field go with it. It sees only taps no
    // control took -- a button, a field or a row consumes its own -- so it never steals one.
    // Whether the open ledger went from errors to none while the app was running, for
    // the stamp in the top bar. Watched here, above the destinations,, because the last error is usually fixed
    // somewhere else -- the file editor, a plugin install -- and Home is not on screen then.
    // Not in SurfaceContent: each destination gets its own, so leaving Home forgot what it had
    // seen. Per project: opening a clean ledger after a broken one is not fixing anything.
    // Not keyed on the project: while the engine restarts -- after a plugin install, the very
    // moment this is for -- there is briefly no project and no ledger, and a keyed state would
    // forget the errors it had seen. Gaps are skipped; only a different project resets it.
    var watchedProject by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var lastErrors by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    var balancedAgain by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val errorCount = ledger?.errors?.size
    androidx.compose.runtime.LaunchedEffect(activeProjectId, errorCount) {
        val project = activeProjectId ?: return@LaunchedEffect
        if (errorCount == null) return@LaunchedEffect
        if (project != watchedProject) {
            watchedProject = project
            lastErrors = errorCount
            balancedAgain = false
            return@LaunchedEffect
        }
        val before = lastErrors
        if (before != null && before > 0 && errorCount == 0) balancedAgain = true
        if (errorCount > 0) balancedAgain = false
        lastErrors = errorCount
    }
    // Shown on Home, in the line that says nothing needs attention: it takes no row of its
    // own and covers no figure. Leaving Home, opening the form or a new error takes it away.
    var stampShowing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(balancedAgain, selected, adding, moreStack, errorCount) {
        val onHome = selected == Surface.HOME && !adding && moreStack.isEmpty()
        if (balancedAgain && onHome && errorCount == 0) {
            stampShowing = true
            balancedAgain = false
        }
        if (!onHome || (errorCount ?: 0) > 0) stampShowing = false
    }
    val reportsPage = androidx.compose.runtime.remember { io.github.pintofi.beanbook.app.web.RetainedWebView() }
    // Each page keeps where it was while it is on the stack: back from a More
    // section lands on More scrolled where it was left, and a destination keeps its
    // place between tab switches. A section's state goes when the section leaves the
    // stack, so opening it again starts at its top, as a fresh page does; the entry
    // form keeps none, so a closed form never comes back with its old words in it.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var stackBefore by remember { mutableStateOf(moreStack) }
    androidx.compose.runtime.LaunchedEffect(moreStack) {
        (stackBefore - moreStack.toSet()).forEach {
            pages.removeState(pageKey(Surface.MORE, it))
            val app = context.applicationContext as? BeancountApplication
            app?.endVisit(it)
            if (it == MoreSection.ACCOUNTS || it == MoreSection.DIAGNOSTICS) app?.dropActivityMessage?.invoke()
        }
        stackBefore = moreStack
    }
    val surface: @Composable (Surface, Boolean, MoreSection?, PageNavigation, EntryEditSession?) -> Unit =
        { shownSurface, shownAdding, shownSection, navigation, session ->
            SurfaceContent(
                stamped = stampShowing,
                selected = shownSurface,
                adding = shownAdding,
                moreSection = shownSection,
                onMoreSection = { showSection(it) },
                navigation = navigation,
                twoPane = panes,
                documentCapture = documentCapture,
                documents = documents,
                diagnostics = diagnostics,
                backup = backup,
                mirror = mirror,
                remote = remote,
                themeChoice = themeChoice,
                dynamicColour = dynamicColour,
                onThemeChoice = onThemeChoice,
                onDynamicColour = onDynamicColour,
                hideWidgetAmounts = hideWidgetAmounts,
                // Shared text is the same kind of prefill a clone is. Passed from the first composition, so a
                // kept entry is not put back first and announced as picked up.
                prefill = pendingClone ?: sharedEntry?.draft.takeIf { shareFits },
                onPrefillApplied = {
                    pendingClone = null
                    onSharedApplied(true)
                },
                onEnterAgain = { entry ->
                    if (entryDraft?.restored != null) {
                        // The form would start from this entry and the kept one would be written over unseen.
                        android.widget.Toast.makeText(
                            context,
                            "An entry you kept is waiting. Finish or discard it, then enter this one again.",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    } else {
                        pendingClone = TransactionDraft.cloneOf(entry, LocalDate.now().toString())
                    }
                    adding = true
                },
                onEditEntry = onEditEntry,
                onDeleteEntry = onDeleteEntry,
                onHideWidgetAmounts = onHideWidgetAmounts,
                plugins = plugins,
                onSaveEntry = onSaveEntry,
                templates = templates,
                onSaveTemplate = onSaveTemplate,
                onDeleteTemplate = onDeleteTemplate,
                onSaveDirective = onSaveDirective,
                saveTargets = saveTargets,
                entryFiles = entryFiles,
                entryDraft = entryDraft,
                sharedInto = (
                    if (remote.status is EngineStatus.Serving) {
                        "the ledger on ${remote.savedAddress ?: "your server"}"
                    } else {
                        projects.firstOrNull { it.id == activeProjectId }?.title ?: ledger?.title
                    }
                    )?.let {
                        io.github.pintofi.beanbook.app.ui.SharedInto(
                            it, sharedEntry?.ruleNote, sharedEntry?.onMakeRule, sharedEntry?.reminder,
                            sharedEntry?.layoutSample, sharedEntry?.onMakeLayout, sharedEntry?.captured == true,
                        )
                    }
                    .takeIf { pendingClone == null && sharedEntry != null },
                onOpenAccount = onOpenAccount,
                entryAsWritten = entryAsWritten,
                onEditAccountDetails = onEditAccountDetails,
                saveState = formMessage,
                entryCommits = entryCommits,
                editSession = session,
                projects = projects,
                projectsUi = projectsUi,
                editor = editor,
                documentsUi = documentsUi,
                activeProjectId = activeProjectId,
                engineStatus = engineStatus,
                ledger = ledger,
                token = token,
                debuggingAllowed = debuggingAllowed,
                onOpenExternally = onOpenExternally,
                refreshing = refreshing,
                onRefresh = onRefresh,
                onAddDirtyChange = { addDirty = it },
                onRestartApp = onRestartApp,
                onEngineRetry = onEngineRetry,
                onDeleteEntries = onDeleteEntries,
                onEngineUnreachable = onEngineUnreachable,
            )
        }
    fun navigation(entryPage: Boolean = false, entry: String? = openEntry) = PageNavigation(
        onSelectSurface = { leavingAdd { goTo(it) } },
        openEntry = entry,
        onOpenEntry = { openEntry = it },
        onAdd = { adding = true },
        entryPage = entryPage,
    )
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    Box(modifier = modifier.releaseFocusOnBlankTap { focusManager.clearFocus() }) {
    // A section is drawn as a page or beside More's menu, as the window's width has it. Movable content gives it
    // one identity in both places, so what it saved in one is found in the other.
    val latestSurface by androidx.compose.runtime.rememberUpdatedState(surface)
    val sectionPages = remember(pages) {
        MoreSection.entries.associateWith { section ->
            androidx.compose.runtime.movableContentOf<PageNavigation> { navigation ->
                KeptPage(pages, key = pageKey(Surface.MORE, section)) {
                    latestSurface(Surface.MORE, false, section, navigation, null)
                }
            }
        }
    }
    // A form closed over Accounts starts that page afresh the next time.
    androidx.compose.runtime.LaunchedEffect(overForm) {
        if (!overForm) pages.removeState(pageKey(Surface.MORE, MoreSection.ACCOUNTS) + ":over")
    }
    val newAccount: ((io.github.pintofi.beanbook.app.ui.AccountRequest) -> Unit)? = onOpenAccount?.let {
        { request ->
            val today = java.time.LocalDate.now().toString()
            val day = request.date.takeIf { text -> text.length == 10 } ?: today
            wanted = io.github.pintofi.beanbook.app.ui.AccountRequest(request.root, minOf(day, today)) { name ->
                request.use(name)
                wanted = null
                // "Opened …" was said over Accounts; the form does not say it again.
                dropMessage()
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalPageSource provides remember { PageSource() },
        io.github.pintofi.beanbook.app.web.LocalReportsPage provides reportsPage,
        io.github.pintofi.beanbook.app.ui.LocalHoldAction provides { actionHeld = it },
    ) {
        Box(if (scanning) Modifier.clearAndSetSemantics {} else Modifier) {
            PageStack(
                pages = openPages,
                onBack = ::closePage,
                arrangement = arrangement,
                // A changed form holds still and asks.
                preview = { !(it is Shown.Form && addDirty) },
                base = {
                    val rootSection = moreSection.takeIf { panes && !turning }
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (scanning) Modifier.clearAndSetSemantics {} else Modifier),
                    ) {
                        if (layout != PaneLayout.COMPACT) {
                            LedgerNavigationRail(
                                selected = selected,
                                adding = false,
                                showAdd = addable && railHoldsAdd(),
                                onAdd = { adding = true },
                                onSelect = { leavingAdd { goTo(it) } },
                            )
                        }

                    val largeTitle = if (hasLargeTitle(selected, false, rootSection)) {
                        // Keyed by page, so a page opens with its title at full size.
                        androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
                            androidx.compose.runtime.key(rootSection) {
                                androidx.compose.material3.rememberTopAppBarState()
                            },
                        )
                    } else {
                        null
                    }
                    Scaffold(
                        // The keyboard is handled once, here, for every screen inside. Each form used
                        // to apply `imePadding()` itself while the Scaffold went on reserving space for a
                        // bottom bar the keyboard had covered, so the inset was counted twice: a band of
                        // empty screen the height of the navigation bar sat above the keyboard, and the last
                        // field of a form could not be scrolled into it. Insetting the whole Scaffold lifts
                        // the bar and the content together, which is what Material describes.
                        // Not resized while covered: the page over it takes the keyboard.
                        modifier = Modifier
                            .weight(1f)
                            .then(if (openPages.isEmpty()) Modifier.keyboardPadding() else Modifier),
                        // The keyboard's height is applied once, by `imePadding` above. `Scaffold`'s
                        // default content insets are `safeDrawing`, which *includes* the IME, so the content
                        // was being pushed up by the keyboard twice: once by the modifier and again by the
                        // padding the Scaffold handed its content. The second copy is the blank band that
                        // appeared under the form -- roughly the height of the keyboard, left behind when the
                        // keyboard went away and the animation settled.
                        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.ime),
                        // Undo, over any screen, above the bar and under the lifted add button. Not while the entry
                        // form is open: it says "Saved." beside its own button, and the bar would say it twice. The
                        // offer waits in the controller and shows when the form closes.
                        snackbarHost = { if (openPages.isEmpty()) UndoBar() },
                        topBar = {
                            LedgerTopBar(
                                projectName = projects.firstOrNull { it.id == activeProjectId }?.title
                                    ?: ledger?.title
                                    ?: "Beanbook",
                                health = ledgerHealth(engineStatus, ledger),
                                healthy = ledgerHealthy(ledger),
                                sectionTitle = if (selected == Surface.MORE) rootSection?.label else null,
                                help = helpLink(selected, rootSection.takeIf { selected == Surface.MORE }, false),
                                largeTitle = largeTitle,
                                onBack = { openSection(null) },
                                onSwitchProject = { showSection(MoreSection.PROJECTS) },
                            )
                        },
                        floatingActionButton = {
                            // The button grows in and shrinks back out rather than blinking: it disappears
                            // whenever the form opens, and a control that vanishes between frames reads as a
                            // glitch rather than as the thing that became the page in front of you.
                            // On the rail layout it lives in the rail's header instead;
                            // here it also steps aside while the keyboard is up, where it sat between the list and the
                            // keys covering rows.
                            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                            val keyboard = WindowInsets.isImeVisible
                            io.github.pintofi.beanbook.app.ui.LedgerAction(
                                visible = addable &&
                                    (layout == PaneLayout.COMPACT || !railHoldsAdd()) &&
                                    !keyboard &&
                                    !actionHeld,
                            ) {
                                Box(Modifier.opensPage()) {
                                    AddEntryButton(onClick = { adding = true }, collapsed = actionScroll.readingOn)
                                }
                            }
                        },
                        bottomBar = {
                            if (layout != PaneLayout.COMPACT) return@Scaffold
                            // Gone while the keyboard is up. A destination bar above an open keyboard
                            // is a row nobody can reach without dismissing the keyboard first, and it costs
                            // a form the one thing it is short of on a phone: height.
                            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                            if (androidx.compose.foundation.layout.WindowInsets.isImeVisible) return@Scaffold
                            // One bar at every text size. At 200% it used to become a
                            // scrolling row of words with the icons gone and "More" cut to "M"; the labels now
                            // stop growing at 150% and shrink to fit their item, and every icon stays.
                            //
                            // Five destinations is still load-bearing: a sixth leaves each item too narrow for
                            // "Balances" even shrunk. Adding one means moving another into More.
                            LedgerBottomBar(
                                selected = selected,
                                adding = false,
                                onSelect = { surface -> leavingAdd { goTo(surface) } },
                            )
                        },
                    ) { padding ->
                        Column(
                            modifier = Modifier
                                .padding(padding)
                                .nestedScroll(actionScroll)
                                .then(largeTitle?.let { Modifier.nestedScroll(it.nestedScrollConnection) } ?: Modifier),
                        ) {
                            // The banner makes room for itself rather than appearing in place, so the page
                            // under it is pushed down by something arriving instead of being covered by
                            // something that was always there.
                            io.github.pintofi.beanbook.app.ui.LedgerReveal(
                                visible = recoveryNotice != null,
                                label = stringResource(R.string.recovery),
                            ) {
                                // Held while it collapses, so the text does not vanish a frame before the
                                // space it occupied does.
                                val shown = androidx.compose.runtime.remember(recoveryNotice) { recoveryNotice }
                                shown?.let { notice -> RecoveryBanner(notice, onDismiss = onDismissRecovery) }
                            }
                            // Where the app is: the destination, whether the form is over it, and which More
                            // section is open. Peer destinations slide along the horizontal axis in the
                            // direction of travel; the form and a More section rise from the page and sink
                            // back into it. The pair being animated between is what decides that, so an
                            // interrupted transition is still going the right way.
                            // Reports is not reloaded when a file changes on disk. Fava watches the
                            // ledger itself and redraws the open report when it changes; reloading the page
                            // from here as well threw the editor's "Leave this page?" guard every time its own
                            // Save wrote the file, because the save is itself a change on disk.
                            androidx.compose.runtime.CompositionLocalProvider(
                                io.github.pintofi.beanbook.app.web.LocalReportsPage provides reportsPage,
                                io.github.pintofi.beanbook.app.ui.LocalHoldAction provides { actionHeld = it },
                            ) {
                            // Wide windows keep More's menu beside the page it opened. Outside the page's own
                            // transition, so a page keeps its place and what is typed in it when the window crosses
                            // the width. Files has two panes of its own and takes the whole width.
                            val menuBeside = panes && selected == Surface.MORE && rootSection != MoreSection.FILES
                            Row {
                            if (menuBeside) {
                                Box(Modifier.weight(MENU_PANE).background(MaterialTheme.colorScheme.background)) {
                                    MoreMenu(
                                        // Picking from the menu replaces the page beside it;
                                        // Back returns to the menu alone.
                                        onOpen = { moreStack = listOf(it) },
                                        onRestartApp = onRestartApp,
                                        open = rootSection,
                                    )
                                }
                                androidx.compose.material3.VerticalDivider()
                            }
                            // What Back would show, drawn beneath while the gesture lasts. Not when the pane would
                            // change width.
                            val behind = stack.back()?.let { previous ->
                                val under = previous.overlays.filterIsInstance<Overlay.Section>().lastOrNull()
                                previous.tab to under?.section
                                    ?.takeIf { panes }
                            }?.takeIf { it != selected to rootSection }?.takeIf { (tab, section) ->
                                openPages.isEmpty() &&
                                    menuBeside == (panes && tab == Surface.MORE && section != MoreSection.FILES)
                            }
                            // Without an outgoing copy when the panes come or go, for the same reason as the pages.
                            androidx.compose.runtime.key(arrangement) {
                                val destination: @Composable (Pair<Surface, MoreSection?>) -> Unit =
                                    { (shownSurface, shownSection) ->
                                // Painted on the app's own paper. Without a background the page being left shows
                                // through the page arriving for the length of the transition, which on a screen
                                // of figures reads as two ledgers at once.
                                androidx.compose.foundation.layout.Box(
                                    Modifier.background(MaterialTheme.colorScheme.background),
                                ) {
                                // Beside the menu, More itself is only the invitation to pick from it.
                                val pickASection = panes && shownSurface == Surface.MORE && shownSection == null
                                if (pickASection) {
                                    PickFromMenu()
                                } else if (shownSurface == Surface.MORE && shownSection != null) {
                                    sectionPages.getValue(shownSection)(navigation())
                                } else {
                                KeptPage(pages, key = pageKey(shownSurface, shownSection)) {
                                surface(
                                    shownSurface,
                                    false,
                                    shownSection,
                                    // With one pane an open entry is a page over the list, which stays as it was.
                                    navigation(entry = openEntry.takeIf { panes }),
                                    null,
                                )
                                }
                            }
                            }
                                }
                                val move = { from: Pair<Surface, MoreSection?>, to: Pair<Surface, MoreSection?> ->
                                    surfaceMove(
                                        Triple(from.first, false, from.second),
                                        Triple(to.first, false, to.second),
                                    )
                                }
                                // Beside its menu, More's sections move up and down, not along the bar.
                                if (menuBeside) {
                                    BackContent(
                                        drag = backProgress,
                                        back = behind?.let { Back(it) },
                                        targetState = selected to rootSection,
                                        label = stringResource(R.string.destination),
                                        modifier = Modifier.weight(SECTION_PANE),
                                        move = move,
                                    ) { destination(it) }
                                } else {
                                    TabPages(
                                        drag = backProgress,
                                        back = behind?.let { Back(it) },
                                        target = selected to rootSection,
                                        forward = { from, to ->
                                            move(from, to)
                                                .takeIf { it.axis == io.github.pintofi.beanbook.app.ui.MotionAxis.PEER }
                                                ?.let { it.direction > 0 }
                                        },
                                        modifier = Modifier.weight(SECTION_PANE),
                                        content = destination,
                                    )
                                }
                            }
                            }
                        }
                    }
                    }
                    }
                },
                page = { shown ->
                    // Account fields get their picker on the form, and Accounts over it knows who asked.
                    androidx.compose.runtime.CompositionLocalProvider(
                        io.github.pintofi.beanbook.app.ui.LocalNewAccount provides
                            newAccount.takeIf { shown is Shown.Form },
                        io.github.pintofi.beanbook.app.ui.LocalAccountRequest provides
                            wanted.takeIf { shown is Shown.Section && shown.overForm },
                    ) {
                        ShellPage(
                            shown = shown,
                            current = shown is Shown.Form && adding && shown.serial == formSerial,
                            editSession = editSession.takeUnless { it == null && editOpen },
                            ledger = ledger,
                            onClose = { closePage(shown) },
                        ) { session ->
                            when (shown) {
                                is Shown.Form -> surface(selected, true, null, navigation(), session)
                                is Shown.Entry -> surface(
                                    Surface.JOURNAL, false, null, navigation(entryPage = true, entry = shown.id), null,
                                )
                                is Shown.Section -> if (shown.overForm) {
                                    // Its own saved state: the same section may be beside the menu underneath.
                                    KeptPage(pages, key = pageKey(Surface.MORE, shown.section) + ":over") {
                                        surface(Surface.MORE, false, shown.section, navigation(), null)
                                    }
                                } else {
                                    sectionPages.getValue(shown.section)(navigation())
                                }
                            }
                        }
                    }
                },
            )
        }
    }
    // Over the form or Documents, whichever asked for it.
    PageStack(
        pages = if (scanning) listOf(Unit) else emptyList(),
        onBack = { documentCapture.onStopScanning() },
        preview = { true },
        base = {},
    ) {
        ScannerScreen(
            pages = documentCapture.pages.pages,
            fileFor = documentCapture.fileFor,
            captureFile = documentCapture.captureFile,
            onCaptured = documentCapture.onScanned,
            onRemovePage = documentCapture.onRemovePage,
            onDone = documentCapture.onStopScanning,
            onCancel = documentCapture.onStopScanning,
            review = documentCapture.review,
            batch = documentCapture.pages,
            onMovePage = documentCapture.onMove,
            modifier = Modifier.fillMaxSize(),
        )
    }
    }

    confirmingLeave?.let { leave ->
        androidx.compose.material3.AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = { confirmingLeave = null },
            title = { Text(if (editSession != null) "Discard your changes?" else "Discard this entry?") },
            text = {
                Text(
                    if (editSession != null) {
                        stringResource(R.string.leave_edit_discards)
                    } else {
                        stringResource(R.string.leave_new_discards)
                    },
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        confirmingLeave = null
                        addDirty = false
                        // The pages go with the words. They live in the capture session,
                        // not in the form, so discarding the entry left them behind -- and the
                        // next Add opened already holding the receipt for the entry thrown away.
                        if (!documentCapture.pages.isEmpty) documentsUi.onDiscardPages()
                        if (editSession == null) entryDraft?.onDiscard?.invoke()
                        leave()
                    },
                    modifier = Modifier.semantics {
                        contentDescription = if (editSession != null) {
                            "Discard your changes and leave the form"
                        } else {
                            "Discard the entry and leave the form"
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.discard)) }
            },
            dismissButton = {
                TonalButton(
                    onClick = { confirmingLeave = null },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.keep_editing)) }
            },
        )
    }
}

/** What stands beside More's menu before a page is picked. */
@Composable
private fun PickFromMenu() {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Text(
            stringResource(R.string.pick_a_page),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The keyboard's height, applied only while the keyboard is actually showing.
 *
 * `imePadding()` follows the keyboard's *animated* inset, frame by frame. When that animation
 * does not reach its end -- the keyboard shown and hidden quickly across several fields, a
 * layout change landing mid-animation as the destination bar comes back -- the animated value
 * can stay where it stopped, and the app was left with a band the keyboard's size, or half of
 * it, painted in the window's own colour until the process was killed. That is the black area
 * people saw after tapping between fields.
 *
 * Whether the keyboard is visible comes from the final insets the window was given, not from
 * the animation. So the padding is taken from the animated inset while the keyboard is visible,
 * and is simply absent when it is not: a stuck animation cannot leave space behind, because the
 * moment the window says the keyboard is gone the padding goes with it. The same flag already
 * decides whether the destination bar is shown, so the two can no longer disagree for a frame
 * and float the bar in the middle of the screen.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun Modifier.keyboardPadding(): Modifier =
    if (WindowInsets.isImeVisible) this.imePadding() else this

/**
 * An entry being edited in the entry form.
 *
 * @property editing what the form needs to know: the entry, and whether saving reformats it.
 * @property onSave writes the edited entry over the original.
 * @property onClose ends the edit, whether it was saved or not.
 */
data class EntryEditSession(
    val editing: io.github.pintofi.beanbook.app.ui.EntryEditing,
    val onSave: (TransactionDraft) -> Unit,
    val onClose: () -> Unit,
)
