package io.github.pintofi.beanbook.app.ui.onboarding

import androidx.compose.foundation.layout.Box
import io.github.pintofi.beanbook.app.opensPage
import io.github.pintofi.beanbook.app.PageStack
import io.github.pintofi.beanbook.app.LocalPeeked
import io.github.pintofi.beanbook.app.LocalSetupOverApp
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pintofi.beanbook.app.HelpAction
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.about.HelpLink
import io.github.pintofi.beanbook.app.about.LOCALE_FORMATS_URL
import io.github.pintofi.beanbook.app.onboarding.Creation
import io.github.pintofi.beanbook.app.onboarding.NewLedgerSetup
import io.github.pintofi.beanbook.app.onboarding.SetupDraft
import io.github.pintofi.beanbook.app.onboarding.SetupStep
import io.github.pintofi.beanbook.app.ui.FolioBody
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioHeading
import io.github.pintofi.beanbook.app.ui.FolioNote
import io.github.pintofi.beanbook.app.ui.FolioPage
import io.github.pintofi.beanbook.app.ui.FolioRow
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.OutlinedTextField
import io.github.pintofi.beanbook.app.ui.ProjectTrash
import io.github.pintofi.beanbook.app.ui.StatusLine
import io.github.pintofi.beanbook.app.ui.TrashSection
import io.github.pintofi.beanbook.app.ui.WhatThisIs
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.app.ui.theme.ThemeChoice
import io.github.pintofi.beanbook.app.ui.theme.motionSpec
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred

/** What the setup needs from the app around it, so the pages stay plain. */
class SetupActions(
    val onCreate: () -> Unit,
    val onCreateWithDefaults: () -> Unit,
    val onOpenFolder: () -> Unit,
    val onOpenArchive: () -> Unit,
    val onPickMirrorFolder: () -> Unit,
    val onAskNotifications: () -> Unit,
    val onThemeChoice: (ThemeChoice) -> Unit,
    /** Leaves the setup for the new ledger; true opens the entry form straight away. */
    val onFinish: (projectId: String, addEntry: Boolean) -> Unit,
    /** Back out of adding a ledger to the project that is open; null on the first run, which has none. */
    val onCancel: (() -> Unit)? = null,
    /** Saves a Fava server's address and credentials and connects to it. */
    val onRemoteConnect: (String, String?, CharArray?) -> Unit = { _, _, _ -> },
)

/**
 * First run: welcome, the ways in, then three steps (basics, accounts, get set) and a last page
 * that creates the ledger. Back is one step back with the answers kept; nothing is written under
 * `projects/` before the last page.
 */
@Composable
fun OnboardingFlow(
    setup: NewLedgerSetup,
    actions: SetupActions,
    themeChoice: ThemeChoice,
    modifier: Modifier = Modifier,
    busyMessage: String? = null,
    trash: ProjectTrash = ProjectTrash(),
    /** What the server connection is doing, in words; null before anything was tried. */
    remoteNote: String? = null,
) {
    val draft by setup.draft.collectAsState()
    val creation by setup.creation.collectAsState()
    val notificationsGranted by setup.notificationsGranted.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(draft.step) { if (notificationsAllowed(context)) setup.notificationsGranted.value = true }
    val update = setup::update
    // Held here, above the steps, so the rules fill on from the step before instead of starting full.
    val filled by animateFloatAsState(
        targetValue = when (draft.step) {
            SetupStep.WELCOME, SetupStep.WAYS_IN -> 0f
            SetupStep.BASICS -> 1f
            SetupStep.ACCOUNTS -> 2f
            SetupStep.GET_SET, SetupStep.FINISH -> 3f
        },
        animationSpec = motionSpec { MotionRole.local() },
        label = "steps",
    )
    // Whether the introduction is open over the welcome. Kept across rotation and a killed process by saved
    // state (the pager keeps its own page) and never written to the setup draft, so reading a page is not taken
    // for a setup in progress.
    var introducing by rememberSaveable { mutableStateOf(false) }
    val toWays = {
        introducing = false
        setup.go(SetupStep.WAYS_IN)
    }
    // Each step is a page over the one before, so Back undoes it the way it came.
    val first = if (actions.onCancel == null) SetupStep.WELCOME else SetupStep.WAYS_IN
    val pages: List<Any> = if (draft.step == SetupStep.WELCOME) {
        listOfNotNull(INTRODUCTION.takeIf { introducing })
    } else {
        SetupStep.entries.filter { it > first && it <= draft.step }
    }
    // Held while the ledger is being made, or once it is.
    val held = draft.step == SetupStep.FINISH && (creation is Creation.Working || creation is Creation.Done)
    val step: @Composable (Any) -> Unit = { shown ->
        when (shown) {
            INTRODUCTION -> IntroductionPages(
                stringResource(R.string.set_up_a_ledger), onDone = toWays, onLeave = { introducing = false },
                modifier = Modifier, skipLabel = stringResource(R.string.skip_to_setup), onSkip = toWays,
            )
            SetupStep.WELCOME -> WelcomePage(
                resumable = setup.resumable,
                onContinue = { if (setup.resumable) toWays() else introducing = true },
                onAlreadyKeepOne = toWays,
                modifier = Modifier,
            )
            SetupStep.WAYS_IN -> WaysInPage(
                draft = draft,
                onName = { name -> update { it.copy(name = name) } },
                onLocale = { value -> update { it.copy(locale = value.trim()) } },
                onFiscalYearEnd = { value -> update { it.copy(fiscalYearEnd = value.trim().ifEmpty { null }) } },
                onBack = actions.onCancel ?: { setup.go(SetupStep.WELCOME) },
                backLabel = if (actions.onCancel != null) "Back to my ledgers" else "Back to the welcome",
                onSetUp = { setup.go(SetupStep.BASICS) },
                actions = actions,
                modifier = Modifier,
                busyMessage = busyMessage,
                trash = trash,
                remoteNote = remoteNote,
            )
            SetupStep.BASICS -> SetupPage(
                step = 1, title = stringResource(R.string.the_basics),
                onBack = { setup.go(SetupStep.WAYS_IN) },
                primaryLabel = "Next",
                onPrimary = { setup.go(SetupStep.ACCOUNTS) },
                primaryEnabled = draft.basicsReady(),
                modifier = Modifier,
                filled = { filled },
            ) { BasicsStep(draft, update) }
            SetupStep.ACCOUNTS -> SetupPage(
                step = 2, title = stringResource(R.string.accounts),
                onBack = { setup.go(SetupStep.BASICS) },
                primaryLabel = "Next",
                onPrimary = { setup.go(SetupStep.GET_SET) },
                primaryEnabled = draft.accountsReady(),
                modifier = Modifier,
                filled = { filled },
            ) { AccountsStep(draft, update) }
            SetupStep.GET_SET -> SetupPage(
                step = 3, title = stringResource(R.string.get_set),
                onBack = { setup.go(SetupStep.ACCOUNTS) },
                primaryLabel = "Create my ledger",
                onPrimary = { setup.go(SetupStep.FINISH); actions.onCreate() },
                primaryEnabled = draft.unreadableOpening.isEmpty(),
                modifier = Modifier,
                filled = { filled },
            ) { GetSetStep(draft, update, themeChoice, actions, notificationsGranted) }
            SetupStep.FINISH -> FinishPage(
                creation = creation,
                onBack = { if (!held) setup.go(SetupStep.GET_SET) },
                onRetry = actions.onCreate,
                onDefaults = actions.onCreateWithDefaults,
                onFinish = actions.onFinish,
                modifier = Modifier,
            )
        }
    }
    Box(modifier) {
        PageStack(
            pages = pages,
            onBack = { left ->
                when (left) {
                    INTRODUCTION -> introducing = false
                    SetupStep.FINISH -> if (!held) setup.go(SetupStep.GET_SET)
                    else -> setup.go(SetupStep.entries[(left as SetupStep).ordinal - 1])
                }
            },
            preview = { it != SetupStep.FINISH || !held },
            base = { step(first) },
            page = step,
            sideways = true,
        )
    }
}

private fun SetupDraft.basicsReady() = name.isNotBlank() && fiscalYearEndReadable && localeReadable &&
    tolerancesReadable &&
    io.github.pintofi.beanbook.core.domain.CommodityName.isValid(mainCurrency.trim().uppercase())

private fun SetupDraft.accountsReady() = accounts.any { it.on && it.name.startsWith("Assets:") }

/** One way into the app: a title, a line under it, and an arrow. The whole row is the button. */
@Composable
private fun WelcomeRow(title: String, detail: String, description: String, onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .opensPage(MaterialTheme.colorScheme.surfaceContainer, 16.dp)
            .fillMaxWidth()
            .semantics { contentDescription = description },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
        }
    }
}

@Composable
private fun WelcomePage(
    resumable: Boolean,
    onContinue: () -> Unit,
    onAlreadyKeepOne: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            // Only for a setup left part way; a new person chooses one of the rows below.
            if (resumable) {
                val pickUpDescription = stringResource(R.string.pick_up_where_i_left_off_description)
                ExtendedFloatingActionButton(
                    onClick = onContinue,
                    icon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                    text = { Text(stringResource(R.string.pick_up_where_i_left_off)) },
                    modifier = Modifier.semantics { contentDescription = pickUpDescription },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .readableMeasureCentred()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ArrivingMark()
            // The name fits its line at any text size rather than breaking inside the word.
            Text(
                stringResource(R.string.beanbook),
                style = MaterialTheme.typography.displayMediumEmphasized,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 20.sp,
                    maxFontSize = MaterialTheme.typography.displayMediumEmphasized.fontSize,
                    stepSize = 1.sp,
                ),
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.welcome_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            WelcomeExample()
            WhatThisIs()
            if (!resumable) {
                WelcomeRow(
                    stringResource(R.string.welcome_new_title),
                    stringResource(R.string.welcome_new_detail),
                    "Get started. Opens a short introduction to double-entry and plain-text accounting.",
                    onContinue,
                )
                WelcomeRow(
                    stringResource(R.string.i_already_keep_a_beancount_ledger),
                    "Bring your files in. They are copied as they are.",
                    "I already keep a Beancount ledger",
                    onAlreadyKeepOne,
                )
                WelcomeRow(
                    "I run Fava on a server",
                    "Connect to it on the next page.",
                    "I run Fava on a server",
                    onAlreadyKeepOne,
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 56.dp))
        }
    }
}

@Composable
private fun WaysInPage(
    draft: SetupDraft,
    onName: (String) -> Unit,
    onLocale: (String) -> Unit,
    onFiscalYearEnd: (String) -> Unit,
    onBack: () -> Unit,
    backLabel: String,
    onSetUp: () -> Unit,
    actions: SetupActions,
    modifier: Modifier = Modifier,
    busyMessage: String? = null,
    trash: ProjectTrash = ProjectTrash(),
    remoteNote: String? = null,
) {
    // With ledgers already this is the first page, so Back leaves setup; otherwise the page it sits on takes it.
    BackHandler(enabled = actions.onCancel != null && !LocalPeeked.current && !LocalSetupOverApp.current) { onBack() }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = backLabel },
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
            Text(stringResource(R.string.add_a_ledger), style = MaterialTheme.typography.titleLarge)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .readableMeasureCentred(),
        ) {
            val askedAnswered = draft.name.isNotBlank() && draft.localeReadable && draft.fiscalYearEndReadable
            // The same folios as the project list, which has the same three jobs: start one,
            // bring one in, and (here) connect a server.
            FolioPage {
                FolioHeading("Start a new ledger")
                FolioGroup {
                    item {
                        FolioBody {
                            OutlinedTextField(
                                value = draft.name,
                                onValueChange = onName,
                                label = { Text(stringResource(R.string.name)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(stringResource(R.string.hint_ledger_name)) },
                            )
                            OutlinedTextField(
                                value = draft.locale,
                                onValueChange = onLocale,
                                label = { Text(stringResource(R.string.setup_locale)) },
                                singleLine = true,
                                isError = !draft.localeReadable,
                                supportingText = { Text(stringResource(R.string.setup_locale_hint)) },
                                trailingIcon = {
                                    HelpAction(
                                        HelpLink(LOCALE_FORMATS_URL, topic = ""),
                                        stringResource(R.string.help_locale_describe),
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(stringResource(R.string.hint_locale)) },
                            )
                            OutlinedTextField(
                                value = draft.fiscalYearEnd.orEmpty(),
                                onValueChange = onFiscalYearEnd,
                                label = { Text(stringResource(R.string.financial_year_ends_mm_dd)) },
                                singleLine = true,
                                isError = !draft.fiscalYearEndReadable,
                                supportingText = { Text(stringResource(R.string.setup_fiscal_hint)) },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(stringResource(R.string.hint_year_end)) },
                            )
                            Hint(
                                "Three short steps: currency and dates, accounts, and a few preferences. " +
                                    "You can change all of it later by editing the files.",
                            )
                            // Both start the same setup; the plain one skips the questions. Side by side where
                            // both labels fit at the current text size, one above the other where they do not.
                            val least = with(LocalDensity.current) { 136.sp.toDp() }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val size = Modifier
                                    .weight(1f)
                                    .widthIn(min = least)
                                    .heightIn(min = ButtonDefaults.MediumContainerHeight)
                                Button(
                                    onClick = onSetUp,
                                    enabled = askedAnswered,
                                    modifier = size,
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(stringResource(R.string.set_it_up)) }
                                FilledTonalButton(
                                    onClick = actions.onCreateWithDefaults,
                                    enabled = askedAnswered,
                                    modifier = size,
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(stringResource(R.string.create_with_defaults), textAlign = TextAlign.Center) }
                            }
                        }
                    }
                }
                FolioNote(
                    "Defaults: your device's currency, a short list of everyday accounts, and the usual checks. " +
                        "Language and year end are the two above.",
                )

                FolioHeading("Open an existing ledger")
                FolioGroup {
                    item {
                        FolioRow(
                            title = stringResource(R.string.select_your_beancount_file),
                            detail = stringResource(R.string.import_row_detail),
                            icon = androidx.compose.material.icons.Icons.Outlined.DriveFolderUpload,
                            onClick = actions.onOpenFolder,
                            opens = true,
                        )
                    }
                    item {
                        FolioRow(
                            title = stringResource(R.string.restore_a_backup_bcaz),
                            detail = "A Beanbook backup you made earlier",
                            icon = androidx.compose.material.icons.Icons.Outlined.FolderZip,
                            onClick = actions.onOpenArchive,
                            opens = true,
                        )
                    }
                }
                busyMessage?.let { StatusLine(it, modifier = Modifier.padding(horizontal = Measure.indent)) }

                RemoteCard(onConnect = actions.onRemoteConnect, note = remoteNote)
                TrashSection(trash)
            }
        }
    }
}

/** Whether notifications may be shown already: always before Android 13, which has no prompt. */
private fun notificationsAllowed(context: android.content.Context): Boolean =
    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

private const val INTRODUCTION = "introduction"
