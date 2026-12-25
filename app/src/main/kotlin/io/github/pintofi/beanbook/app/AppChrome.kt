package io.github.pintofi.beanbook.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.ui.Notice
import io.github.pintofi.beanbook.app.ui.NoticeTone
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.RuledColumn
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import io.github.pintofi.beanbook.core.engine.EngineStatus
import kotlinx.coroutines.launch
// The smaller pieces the shell is built from: the rail and top bar, the banners, and the
// states a surface falls back to. Split out of MainActivity.kt; see LedgerApp.kt.
/**
 * Why the remote reports are not on screen.
 *
 * A WebView that refuses a load shows a blank white page, which is indistinguishable from a
 * server with nothing to say. This is the difference.
 */
@Composable
internal fun RemoteReportProblem(message: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.material3.Text(
            "Reports could not be loaded",
            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
        )
        androidx.compose.material3.Text(
            message,
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Which of the three layouts in docs/ux.md §7 the current window calls for. */
internal enum class PaneLayout { COMPACT, MEDIUM, EXPANDED }

/**
 * The app bar: whose ledger this is, and whether it is healthy.
 *
 * ux.md §2 asks for project name and health here, and the reason is that neither was
 * anywhere before — the open project's name appeared only inside the Projects screen, so
 * anyone with two ledgers had no way to tell at a glance which one they were adding an
 * entry to.
 *
 * Inside More it doubles as a section header with a back arrow, because a list you cannot
 * get back to is a list you visit once.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerTopBar(
    projectName: String,
    health: String?,
    sectionTitle: String?,
    onBack: () -> Unit,
    onSwitchProject: () -> Unit,
    /**
     * Whether the entry form is what is on screen.
     *
     * The form is a task, not a destination: it is opened by the action button, it has no
     * place in the bar of destinations, and the way out of it is a close, not a step back
     * through a hierarchy. Material calls this a full-screen dialog, and the difference from
     * a section is exactly the icon in this corner -- a cross closes something you opened,
     * an arrow walks back through where you have been.
     */
    adding: Boolean = false,
    /** The form is open on an entry already in the file. */
    editing: Boolean = false,
    /** Whether the rule beside the name says "in balance" ([ledgerHealthy]). */
    healthy: Boolean = health?.contains("no errors") == true,
    /** The guide page for what is on screen, or null where there is none. */
    help: io.github.pintofi.beanbook.app.about.HelpLink? = null,
    /** Set on a page whose name is set large and folds into the bar as the page scrolls ([hasLargeTitle]). */
    largeTitle: androidx.compose.material3.TopAppBarScrollBehavior? = null,
) {
    if (largeTitle != null) {
        val ledger = listOfNotNull(projectName, health).joinToString(" · ")
        LargeTitleBar(sectionTitle, ledger, onBack, help, largeTitle) {
            val switch = "Switch ledger. Currently open: $projectName"
            IconButton(
                onClick = onSwitchProject,
                modifier = Modifier.semantics { contentDescription = switch },
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.Filled.ExpandMore, contentDescription = null) }
        }
        return
    }
    androidx.compose.material3.TopAppBar(
        // The band: a tint one step off the paper, so the chrome reads as a strip laid over
        // the page rather than as more page. The rule below starts here and continues
        // down the surface, which is what ties the chrome to the ledger under it.
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        title = {
            // The name of the open ledger *is* the control that switches it. A separate
            // "Switch" button said the same thing twice -- the name, and a word meaning
            // "change the name" -- and spent the right-hand corner of every screen on it.
            // The caret is what says the title is a control; the description says what
            // tapping it does, so nothing depends on noticing the caret.
            val switchable = !adding && sectionTitle == null
            Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                modifier = if (switchable) {
                    Modifier
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable(role = Role.Button, onClick = onSwitchProject)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Switch ledger. Currently open: $projectName"
                        }
                } else {
                    Modifier
                },
            ) {
                // The rule, in the chrome. Two rules where the ledger is healthy and one
                // where it is not: the same vocabulary as the mark beside an entry, so the
                // shape says "in balance" before the words under it are read.
                if (switchable) {
                    HealthRule(healthy = healthy)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
                }
                // Shrinks to leave the caret and the Help button their room: at large text the
                // lines end in an ellipsis rather than squeezing the caret away.
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    // The title changes when the app moves, and it changes *as* the app
                    // moves: a section's name rises into place and the project's name settles
                    // back, so the bar and the page are telling the same story.
                    io.github.pintofi.beanbook.app.ui.LedgerContent(
                        targetState = when {
                            editing -> "Edit entry"
                            adding -> "New entry"
                            sectionTitle != null -> sectionTitle
                            else -> projectName
                        },
                        label = stringResource(R.string.title),
                        move = { _, _ ->
                            io.github.pintofi.beanbook.app.ui.Move.label(deeper = !switchable)
                        },
                    ) { title ->
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    io.github.pintofi.beanbook.app.ui.LedgerReveal(
                        visible = switchable && health != null,
                        label = stringResource(R.string.health),
                    ) {
                        val shown = remember(health) { health }
                        // Ends in an ellipsis rather than a cut word at large text: "1 error
                        // · 2" read as a different count. A screen reader still gets the whole
                        // line: the row merges it.
                        Text(
                            shown.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
                if (switchable) {
                    Icon(
                        Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        },
        navigationIcon = {
            // The corner changes with the page rather than a frame before it: a cross for a
            // form you opened, an arrow for a section you walked into, and nothing at the top
            // level. Cross-fades in place, because the two icons mean different things and
            // sliding one into the other would imply they were the same control.
            io.github.pintofi.beanbook.app.ui.LedgerContent(
                targetState = when {
                    adding -> NavigationAffordance.CLOSE
                    sectionTitle != null -> NavigationAffordance.BACK
                    else -> NavigationAffordance.NONE
                },
                label = stringResource(R.string.navigationicon),
                move = { _, _ -> io.github.pintofi.beanbook.app.ui.Move.none },
            ) { affordance ->
                when (affordance) {
                    NavigationAffordance.CLOSE -> IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics {
                            contentDescription = "Close the entry form"
                        },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null)
                    }

                    // An arrow, which is what a person expects in this corner. AutoMirrored,
                    // so it points the other way in a right-to-left layout.
                    NavigationAffordance.BACK -> BackToMore(onBack)

                    NavigationAffordance.NONE -> Unit
                }
            }
        },
        actions = { help?.let { HelpAction(it) } },
    )
}

@Composable
private fun BackToMore(onBack: () -> Unit) {
    IconButton(
        onClick = onBack,
        modifier = Modifier.semantics { contentDescription = "Back to More" },
        shapes = IconButtonDefaults.shapes(),
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
    }
}

/** The bar of More itself, with the open [ledger] under the title, and of the More pages that are read. */
@Composable
private fun LargeTitleBar(
    sectionTitle: String?,
    ledger: String,
    onBack: () -> Unit,
    help: io.github.pintofi.beanbook.app.about.HelpLink?,
    scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior,
    /** Offered on More itself, where the bar is the only way to switch without opening Ledgers. */
    switcher: @Composable () -> Unit,
) {
    val band = MaterialTheme.colorScheme.surfaceContainerLow
    val oneLine: @Composable (String) -> Unit = {
        Text(it, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
    androidx.compose.material3.MediumFlexibleTopAppBar(
        title = { oneLine(sectionTitle ?: io.github.pintofi.beanbook.app.Surface.MORE.label) },
        subtitle = if (sectionTitle == null) ({ oneLine(ledger) }) else null,
        navigationIcon = { if (sectionTitle != null) BackToMore(onBack) },
        actions = {
            if (sectionTitle == null) switcher()
            help?.let { HelpAction(it) }
        },
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = band,
            scrolledContainerColor = band,
        ),
        scrollBehavior = scrollBehavior,
    )
}

/** Opens the guide page for the screen in the browser. Nothing is fetched until it is tapped. */
@Composable
internal fun HelpAction(
    help: io.github.pintofi.beanbook.app.about.HelpLink,
    description: String = stringResource(R.string.help_for, help.topic),
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    IconButton(
        onClick = {
            orLog("open the help page") {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(help.url)),
                )
            }
        },
        modifier = Modifier.semantics { contentDescription = description },
        shapes = IconButtonDefaults.shapes(),
    ) {
        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null)
    }
}

/**
 * The two rules from the launcher icon, at the size of a glyph, saying whether the open
 * ledger parses.
 *
 * Equal rules means every entry balanced and the file loaded. A short second rule means
 * Beancount had something to say about it. The line of text beside this says the same thing
 * in words and in numbers -- this is the glance version, and it is why the app's own mark is
 * a pair of rules in the first place.
 */
@Composable
private fun HealthRule(healthy: Boolean) {
    val ledger = io.github.pintofi.beanbook.app.ui.theme.BeancountTheme.ledger
    val colour = if (healthy) ledger.rule else ledger.pending
    androidx.compose.foundation.Canvas(
        modifier = Modifier
            .width(14.dp)
            .androidHeight()
            .semantics {
                contentDescription = if (healthy) "In balance" else "Needs attention"
            },
    ) {
        val thickness = 2.5.dp.toPx()
        val gap = 6.dp.toPx()
        val top = (size.height - (thickness * 2 + gap)) / 2f
        drawRect(
            color = colour,
            topLeft = androidx.compose.ui.geometry.Offset(0f, top),
            size = androidx.compose.ui.geometry.Size(size.width, thickness),
        )
        drawRect(
            color = colour,
            topLeft = androidx.compose.ui.geometry.Offset(0f, top + thickness + gap),
            size = androidx.compose.ui.geometry.Size(
                if (healthy) size.width else size.width * 0.45f,
                thickness,
            ),
        )
    }
}

/** The glyph's own height: tall enough to carry two rules and their gap, no taller. */
private fun Modifier.androidHeight(): Modifier = this.then(Modifier.height(20.dp))

/**
 * One line saying whether the ledger is in good order.
 *
 * Parse errors are an ordinary state for a plain-text ledger, not a failure — you get them
 * halfway through typing an entry in the raw editor — so they are reported as a count, in
 * the same quiet line as everything else, and never as an error screen (docs/ux.md §2).
 */
internal fun ledgerHealth(status: EngineStatus, ledger: LedgerSnapshot?): String? = when {
    ledger == null && status is EngineStatus.Failed -> "Could not read the ledger"
    ledger == null -> "Loading…"
    else -> listOfNotNull(
        // Beancount calls every directive an entry, so the total included each open and balance line. The
        // Journal lists transactions, and that is what people count.
        ledger.entryCounts["Transaction"].let { n -> if (n == 1) "1 transaction" else "${n ?: 0} transactions" },
        when (ledger.errors.size) {
            0 -> "no errors"
            1 -> "1 error"
            else -> "${ledger.errors.size} errors"
        },
        // A report extension that does not import is not in Beancount's list, so the count
        // above was one short of Fava's Errors page (found in a device audit).
        when (ledger.extensionFailures) {
            0 -> null
            1 -> "1 extension failed"
            else -> "${ledger.extensionFailures} extensions failed"
        },
    ).joinToString(" · ")
}

/**
 * Whether the header's rule says "in balance": no ledger errors *and* every report extension
 * imports. Decided from the ledger, not by reading [ledgerHealth]'s words, which can say
 * "no errors" beside "1 extension failed".
 */
internal fun ledgerHealthy(ledger: LedgerSnapshot?): Boolean =
    ledger != null && ledger.errors.isEmpty() && ledger.extensionFailures == 0

/**
 * The sections behind More, as a list.
 *
 * Each carries a line of explanation: "Mirror" and "Remote" mean nothing on their own, and a
 * list of bare nouns makes people open things to find out what they are.
 */
@Composable
internal fun MoreMenu(
    onOpen: (MoreSection) -> Unit,
    /** Ends the engine and the app and opens it again. */
    onRestartApp: () -> Unit = {},
    /** The section shown beside the menu; null where the menu is on its own. */
    open: MoreSection? = null,
) {
    var confirmingRestart by remember { androidx.compose.runtime.mutableStateOf(false) }
    var touring by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (touring) io.github.pintofi.beanbook.app.about.TourSheet(onClose = { touring = false })
    val context = androidx.compose.ui.platform.LocalContext.current
    val descriptions = mapOf(
        MoreSection.PROJECTS to "Open, create, import or delete a ledger",
        MoreSection.FILES to "Read and edit the ledger files themselves",
        MoreSection.ACCOUNTS to "Open an account, close one you no longer use",
        MoreSection.ENTRY_FILES to "Which file each kind of entry is saved to",
        MoreSection.DOCUMENTS to "Receipts and statements filed against entries",
        MoreSection.BACKUP to "Write a backup, restore one, or schedule them",
        MoreSection.MIRROR to "Keep a copy in a folder you choose, kept in step",
        MoreSection.REMOTE to "Use a Fava server you host yourself",
        MoreSection.SHARING to "Open your Reports from another device on this Wi-Fi",
        MoreSection.PLUGINS to "Add checks, entries and report pages to your ledger",
        MoreSection.APPEARANCE to "Theme, dark mode and colours",
        MoreSection.SCRIPTS to "Run a Python script once against the open ledger",
        MoreSection.LICENCES to "This app's licence, and everything it is built on",
        MoreSection.DIAGNOSTICS to "What the app recorded, for reporting a problem",
        MoreSection.ABOUT to "Version, licence and contact",
    )

    // Every section is in both editions. Updates used to be the exception -- the Play build
    // has no self-update anything, by policy, so the entry would have been a dead end -- but
    // neither edition self-updates now, and both have a version worth showing.
    val sections = MoreSection.entries

    // Grouped by what a person came to do: thirteen rows of two-line text
    // read as one block, and the row you wanted was found by reading every label. Each group is
    // a folio; each row a target with its icon on a badge, the anchor the eye finds first.
    val groups = listOf(
        "Your ledger" to listOf(
            MoreSection.PROJECTS,
            MoreSection.ACCOUNTS,
            MoreSection.ENTRY_FILES,
            MoreSection.FILES,
            MoreSection.DOCUMENTS,
        ),
        "Keep it safe" to listOf(MoreSection.BACKUP, MoreSection.MIRROR),
        "Reach it from elsewhere" to listOf(MoreSection.REMOTE, MoreSection.SHARING),
        "Add to it" to listOf(MoreSection.PLUGINS, MoreSection.SCRIPTS),
        "This app" to listOf(
            MoreSection.APPEARANCE,
            MoreSection.DIAGNOSTICS,
            MoreSection.LICENCES,
            MoreSection.ABOUT,
        ),
    )
    // Every section is listed exactly once, so a section added to the enum and forgotten here
    // still appears -- at the end of "This app" -- rather than becoming unreachable.
    val grouped = groups.flatMap { it.second }.toSet()
    val leftOver = sections.filterNot { it in grouped }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        // What this edition is, and what the other one adds. Said in More, where people
        // go looking for what the app can do, rather than over their ledger.
        io.github.pintofi.beanbook.app.about.EditionNotice()
        io.github.pintofi.beanbook.app.ui.FolioPage(modifier = Modifier.readableMeasureCentred()) {
            groups.forEachIndexed { group, (heading, members) ->
                val badge = io.github.pintofi.beanbook.app.ui.groupBadgeShape(group)
                val rows = if (heading == "This app") members + leftOver else members
                io.github.pintofi.beanbook.app.ui.FolioHeading(heading)
                io.github.pintofi.beanbook.app.ui.FolioGroup {
                    if (heading == "This app") {
                        item {
                            io.github.pintofi.beanbook.app.ui.FolioRow(
                                title = stringResource(R.string.help),
                                detail = stringResource(R.string.help_detail),
                                icon = Icons.AutoMirrored.Filled.HelpOutline,
                                badgeShape = badge,
                                onClick = {
                                    orLog("open the help page") {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                android.net.Uri.parse(
                                                    io.github.pintofi.beanbook.app.about.HELP_URL,
                                                ),
                                            ),
                                        )
                                    }
                                },
                                describe = stringResource(R.string.help_describe),
                            )
                        }
                        item {
                            io.github.pintofi.beanbook.app.ui.FolioRow(
                                title = stringResource(R.string.tour_row),
                                detail = stringResource(R.string.tour_row_detail),
                                icon = Icons.AutoMirrored.Filled.HelpOutline,
                                badgeShape = badge,
                                onClick = { touring = true },
                            )
                        }
                    }
                    rows.forEach { entry ->
                        item {
                            io.github.pintofi.beanbook.app.ui.FolioRow(
                                title = entry.label,
                                detail = descriptions[entry],
                                icon = iconFor(entry),
                                badgeShape = badge,
                                modifier = Modifier.semantics { if (open != null) selected = entry == open },
                                tone = if (entry == (open ?: MoreSection.PROJECTS)) {
                                    io.github.pintofi.beanbook.app.ui.FolioTone.ACCENT
                                } else {
                                    io.github.pintofi.beanbook.app.ui.FolioTone.PLAIN
                                },
                                opens = true,
                                onClick = { onOpen(entry) },
                                describe = "${entry.label}. ${descriptions[entry].orEmpty()}",
                            )
                        }
                    }
                }
            }
            // Last, and an action rather than a section: it does not open a screen, it starts
            // the app again.
            androidx.compose.foundation.layout.Spacer(Modifier.height(Measure.gap))
            io.github.pintofi.beanbook.app.ui.FolioGroup {
                item {
                    io.github.pintofi.beanbook.app.ui.FolioRow(
                        title = stringResource(R.string.restart_the_app),
                        detail = "Close Beanbook and open it again, reading your files afresh",
                        icon = Icons.Filled.RestartAlt,
                        onClick = { confirmingRestart = true },
                        describe = "Restart the app. Closes Beanbook and opens it again",
                    )
                }
            }
        }
    }

    if (confirmingRestart) {
        androidx.compose.material3.AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = { confirmingRestart = false },
            icon = { androidx.compose.material3.Icon(Icons.Filled.RestartAlt, contentDescription = null) },
            title = { Text(stringResource(R.string.restart_the_app_2)) },
            text = {
                Text(stringResource(R.string.restart_body))
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        confirmingRestart = false
                        onRestartApp()
                    },
                    modifier = Modifier.semantics { contentDescription = "Restart the app now" },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.restart)) }
            },
            dismissButton = {
                TonalButton(onClick = { confirmingRestart = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** What the top-left corner offers: nothing, a way back, or a way out of a form. */
private enum class NavigationAffordance { NONE, BACK, CLOSE }

/**
 * Something had to be put right before the app could start, and the user is told what.
 *
 * Dismissible, and only ever shown when something actually happened: a banner that appears
 * on every launch is a banner nobody reads. It is not a dialog either — the app has already
 * recovered by the time this is on screen, so there is nothing to decide.
 */
@Composable
internal fun RecoveryBanner(message: String, onDismiss: () -> Unit) {
    Notice(
        NoticeTone.ATTENTION,
        modifier = Modifier.padding(horizontal = Measure.gutter, vertical = Measure.snug),
    ) {
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics {
                contentDescription = "$message"
            },
        )
        TonalButton(
            onClick = onDismiss,
            modifier = Modifier.semantics { contentDescription = "Dismiss this notice" },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.dismiss)) }
    }
}

@Composable
internal fun LoadingOrError(
    status: EngineStatus,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    // No edition line here: which edition this is belongs on More, not on a screen that
    // is only waiting for the ledger.
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Measure.gutter, vertical = Measure.chapter),
        verticalArrangement = Arrangement.spacedBy(Measure.section),
    ) {
        when (status) {
            is EngineStatus.Failed -> {
                io.github.pintofi.beanbook.app.ui.ShapedGround(Modifier.align(Alignment.CenterHorizontally)) {
                    io.github.pintofi.beanbook.app.ui.EmptyIllustration(
                        io.github.pintofi.beanbook.app.ui.EmptyArt.SHEET,
                    )
                }
                val (headline, detail) = engineFailure(status.message)
                Notice(NoticeTone.PROBLEM) {
                    Text(headline, style = MaterialTheme.typography.titleSmall)
                    Text(detail, style = MaterialTheme.typography.bodyMedium)
                }
                androidx.compose.material3.Button(
                    onClick = onRetry,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.try_again)) }
            }
            else -> {
                // The page has nothing else on it, so the wait is the page's subject. A ledger
                // already on screen keeps the bar (LedgerProgressRule).
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Measure.chapter),
                    verticalArrangement = Arrangement.spacedBy(Measure.gutter),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                ) {
                    io.github.pintofi.beanbook.app.ui.PageLoadingIndicator()
                    Text(
                        // Starting is the engine coming up; after it, Beancount reads the files.
                        stringResource(
                            if (status is EngineStatus.Starting) R.string.engine_starting else R.string.engine_reading,
                        ),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                }
            }
        }
    }
}

/**
 * What to tell a person when the engine did not start: what happened, why, what to do.
 *
 * The raw message was shown as it came -- "RuntimeError: engine already started; call stop()
 * first", "Transaction failed on small parcel; remote process probably died" -- which names
 * the app's internals and asks the reader to act on them. When the cause is the engine's
 * process going away, that is said in words and the fix is Try again. When Beancount could
 * not open the ledger itself, its own message is the useful part and is kept.
 */
internal fun engineFailure(message: String): Pair<String, String> {
    val processTrouble = listOf(
        "already started", "remote process", "binder", "DeadObject", "engine unavailable",
        "did not report", "not available",
    ).any { message.contains(it, ignoreCase = true) }
    return if (processTrouble) {
        "Could not open your ledger" to
            "Android stopped the part of Beanbook that reads your ledger, usually to save memory. Your files are fine."
    } else {
        "Could not open your ledger" to
            "Beancount could not read it: $message. Fix the file it names, then try again."
    }
}

/** One icon per More section. Chosen to be recognisable rather than clever. */
internal fun iconFor(section: MoreSection): ImageVector = when (section) {
    MoreSection.PROJECTS -> Icons.Filled.FolderOpen
    MoreSection.FILES -> Icons.Filled.Description
    MoreSection.ACCOUNTS -> Icons.Filled.AccountBalance
    MoreSection.ENTRY_FILES -> Icons.Filled.Folder
    MoreSection.DOCUMENTS -> Icons.Filled.PhotoLibrary
    MoreSection.BACKUP -> Icons.Filled.Backup
    MoreSection.MIRROR -> Icons.Filled.Sync
    MoreSection.REMOTE -> Icons.Filled.Dns
    MoreSection.SHARING -> Icons.Filled.Wifi
    MoreSection.PLUGINS -> Icons.Filled.Extension
    MoreSection.APPEARANCE -> Icons.Filled.Palette
    MoreSection.SCRIPTS -> Icons.Filled.Terminal
    MoreSection.LICENCES -> Icons.Filled.Gavel
    MoreSection.DIAGNOSTICS -> Icons.Filled.BugReport
    MoreSection.ABOUT -> Icons.Filled.Info
}
