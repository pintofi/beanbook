package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.packages.PackagesStatus
import io.github.pintofi.beanbook.app.packages.PackagesUi
import io.github.pintofi.beanbook.app.plugins.PluginRow
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import io.github.pintofi.beanbook.core.data.PluginIntegrity
import io.github.pintofi.beanbook.core.data.UpstreamRef
import io.github.pintofi.beanbook.core.domain.PluginPolicy

/**
 * Installed plugins: what is here, where it came from, and whether it runs.
 *
 * The screen's job is to be honest about one thing above all. A plugin is somebody else's
 * program running with this app's permissions — it can read and change the ledger, and
 * reach the network if the app can. Android offers no way to isolate it and still let Fava
 * use it in-process, so the app does not claim safety (docs/dev/threat-model.md §3.2). That
 * warning sits above the list, not behind a link.
 *
 * Built from folios like every other page of controls; every installed
 * plugin has a status line, filled from [status] (PluginStatus).
 */
@Composable
fun PluginsScreen(
    rows: List<PluginRow>,
    safeMode: Boolean,
    policy: PluginPolicy,
    onInstall: () -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onSetSafeMode: (Boolean) -> Unit,
    packages: PackagesUi,
    modifier: Modifier = Modifier,
    message: String? = null,
    /**
     * Whether each installed plugin loaded, by plugin id. Unknown until the caller can say
     * (the engine's and Fava's load errors name the module that failed); unknown draws nothing.
     */
    status: (String) -> PluginStatus = { PluginStatus.Unknown },
    /** What the open ledger brought with it and may not run yet. */
    heldCode: List<String> = emptyList(),
    onAllowCode: () -> String? = { null },
    ledgerKey: String? = null,
) {
    // Replacing an added plugin picks its own file, so the card needs no wiring through the
    // activity: the state is the application's, like the other self-contained screens.
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as? io.github.pintofi.beanbook.app.BeancountApplication
    var replacingId by remember { mutableStateOf<String?>(null) }
    val found by (app?.pluginsState?.found ?: kotlinx.coroutines.flow.MutableStateFlow(emptyMap()))
        .collectAsStateWithLifecycle()
    val working by (app?.pluginsState?.working ?: kotlinx.coroutines.flow.MutableStateFlow(null))
        .collectAsStateWithLifecycle()
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val id = replacingId
        replacingId = null
        if (uri != null && id != null) app?.pluginsState?.replaceFrom(id, uri, displayNameOf(context, uri))
    }
    Column(modifier = modifier.scrollsWithBar()) {
    FolioPage(modifier = Modifier.readableMeasureCentred()) {

        UnsandboxedWarning(policy)
        // Named here even when the ledger's text names none: this card is how their switches are freed.
        val waiting = rows.filter { it.held }.map { it.plugin.name }
        CodeHeldNotice((heldCode + waiting).distinct(), ledgerKey, onAllowCode)
        LaunchedEffect(Unit) { app?.pluginsState?.refresh() }

        // Adding a plugin from a file is only for the edition that cannot download one:
        // in Expert the list below installs everything it offers, and the file route was
        // noise beside it.
        if (!packages.catalogue.canInstall) {
            Button(
                onClick = onInstall,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .semantics { contentDescription = "Install a plugin from a file" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.install_from_a_file)) }
        }

        message?.let {
            StatusLine(it, onDismissError = rememberClear { a -> a.pluginsState.clearMessage() })
        }

        CatalogueSection(packages.catalogue, status)

        // Plugins added from a file, which only the list above used to lack a route for.
        if (rows.isNotEmpty()) {
            FolioHeading("Added from a file")
            FolioGroup {
                rows.forEach { row ->
                    item {
                        PluginCard(
                            row = row,
                            dimmed = safeMode,
                            onSetEnabled = onSetEnabled,
                            onRemove = onRemove,
                            onReplace = { id -> replacingId = id; picker.launch(arrayOf("*/*")) },
                            onGoBack = { id -> app?.pluginsState?.goBack(id) },
                            source = app?.pluginsState?.let { state ->
                                PluginSourceControls(
                                    available = state.canCheckSources,
                                    found = found[row.plugin.id]?.version,
                                    working = working == row.plugin.id,
                                    onAttach = { project -> state.attachSource(row.plugin.id, project) },
                                    onForget = { state.forgetSource(row.plugin.id) },
                                    onCheck = { state.checkSource(row.plugin.id) },
                                    onReplace = { state.replaceFromSource(row.plugin.id) },
                                )
                            },
                            status = status(row.plugin.id),
                        )
                    }
                }
            }
        }

        PackagesSection(policy, packages, noPluginsLeft = rows.isEmpty() && packages.catalogue.installed.isEmpty())

        // Last, because it is the way out when a plugin breaks loading, not something set
        // on every visit. The whole row toggles, not just the switch at its edge.
        FolioHeading("When a plugin stops the ledger opening")
        FolioGroup {
            item {
                FolioSwitchRow(
                    title = stringResource(R.string.safe_mode),
                    detail = "Load the ledger with no plugins, for when one stops it from opening.",
                    checked = safeMode,
                    onCheckedChange = onSetSafeMode,
                    icon = Icons.Outlined.HealthAndSafety,
                    describe = "Safe mode: hold every plugin back",
                )
            }
        }
    }
    }
}

/**
 * Says what running a plugin actually means, before the user does it.
 *
 * Worded in terms of what the code can reach, not as a security abstraction, and it does not
 * differ between editions in substance — the Play restrictions are policy compliance, not a
 * sandbox, and implying otherwise would be the one genuinely dishonest thing this screen
 * could do. In the attention tone: always on screen, so a risk that is read, not an alarm.
 */
@Composable
private fun UnsandboxedWarning(policy: PluginPolicy) {
    Notice(
        NoticeTone.ATTENTION,
        modifier = Modifier.semantics { contentDescription = "What running a plugin means" },
    ) {
        Text(
            stringResource(R.string.a_plugin_is_a_program_you_are_trusting),
            style = MaterialTheme.typography.titleSmallEmphasized,
        )
        Text(
            stringResource(R.string.plugins_trust_warning),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (!policy.allowsAndroidBridge) {
            Text(
                stringResource(R.string.plugins_no_bridge),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * The status line under an installed plugin's name: a mark and words, never colour alone.
 * Nothing at all while the status is unknown -- the card does not claim what nobody has said.
 */
@Composable
internal fun PluginStatusLine(status: PluginStatus) {
    when (status) {
        PluginStatus.Unknown -> Unit
        PluginStatus.Checking -> Text(
            "Checking…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        )
        PluginStatus.Loaded -> Row(verticalAlignment = Alignment.CenterVertically) {
            StampMark(LedgerMark.CLEARED, decorative = true, modifier = Modifier.padding(end = Measure.snug))
            Text(
                "Loaded with your ledger",
                style = MaterialTheme.typography.bodySmall,
                color = BeancountTheme.ledger.rule,
            )
        }
        is PluginStatus.Failed -> MessageBox("Did not load: ${status.reason}", kind = NoticeKind.ERROR)
    }
}

@Composable
private fun PluginCard(
    row: PluginRow,
    dimmed: Boolean,
    onSetEnabled: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onReplace: (String) -> Unit,
    onGoBack: (String) -> Unit,
    source: PluginSourceControls? = null,
    status: PluginStatus = PluginStatus.Unknown,
) {
    var confirming by remember(row.plugin.id) { mutableStateOf(false) }
    var replacing by remember(row.plugin.id) { mutableStateOf(false) }
    val plugin = row.plugin

    Column {
        FolioSwitchRow(
            title = plugin.name,
            detail = if (row.held) stringResource(R.string.code_held_switch) else null,
            checked = plugin.enabled && !row.held,
            enabled = !row.held,
            onCheckedChange = { onSetEnabled(plugin.id, it) },
            icon = Icons.Outlined.Extension,
            describe = "Load ${plugin.name}",
        )
        FolioBody(modifier = Modifier.padding(top = 0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PluginStatusLine(status) }
                if (!confirming && !replacing) {
                    PluginCardMenu(
                        row,
                        onReplace = { replacing = true },
                        onGoBack = { onGoBack(plugin.id) },
                        onRemove = { confirming = true },
                    )
                }
            }
            if (dimmed && plugin.enabled) {
                Text(
                    stringResource(R.string.held_back_while_safe_mode_is_on),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            when (row.integrity) {
                PluginIntegrity.Unchanged -> Unit
                is PluginIntegrity.Changed -> Warning(
                    stringResource(R.string.plugin_changed),
                )
                PluginIntegrity.Missing -> Warning("Its files are gone, so it is not loaded. Remove it.")
            }
            if (confirming) {
                Text(
                    "Remove ${plugin.name}? Your ledger is not changed.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(colors = destructiveButtonColors(),
                        onClick = { confirming = false; onRemove(plugin.id) },
                        modifier = Modifier.semantics { contentDescription = "Confirm removing ${plugin.name}" },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.remove)) }
                    TonalButton(
                        onClick = { confirming = false },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.cancel)) }
                }
            } else if (replacing) {
                Text(
                    stringResource(R.string.plugin_replace_note),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { replacing = false; onReplace(plugin.id) },
                        modifier = Modifier.semantics {
                            contentDescription = "Choose the file to replace ${plugin.name}"
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.choose_file)) }
                    TonalButton(
                        onClick = { replacing = false },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.cancel)) }
                }
            } else if (source?.available == true) {
                PluginSource(plugin, source)
            }
        }
    }
}

/** The rarer things a plugin added from a file can do. Replacing and removing still ask first. */
@Composable
private fun PluginCardMenu(row: PluginRow, onReplace: () -> Unit, onGoBack: () -> Unit, onRemove: () -> Unit) {
    val name = row.plugin.name
    OverflowMenu(
        stringResource(R.string.files_actions_for, name),
        listOfNotNull(
            MenuAction(
                stringResource(R.string.replace_with_a_file), "Replace $name with a file",
                Icons.Outlined.FileOpen, onClick = onReplace,
            ),
            if (row.previous != null) {
                MenuAction(
                    stringResource(R.string.go_back_to_the_earlier_copy), "Go back to the earlier copy of $name",
                    Icons.Outlined.History, onClick = onGoBack,
                )
            } else {
                null
            },
            MenuAction(
                stringResource(R.string.remove), "Remove $name", Icons.Outlined.Delete,
                removes = true, onClick = onRemove,
            ),
        ),
    )
}

@Composable
private fun Warning(text: String) {
    Notice(NoticeTone.PROBLEM) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Extra Python packages, fetched when the user asks (docs/on-demand-packages.md).
 *
 * This is the only place in the app that reaches the network in local mode, so it says so,
 * and it says what it will cost before it costs anything. The order is deliberate:
 * the user types a name, the app resolves the closure and *stops*, showing how many packages
 * and how many megabytes; only then is there a button that downloads. A confirmation that
 * appears after the download has started is not a confirmation.
 *
 * Absent entirely in the Play edition, which cannot fetch — but the enforcement is that
 * edition's `WheelFetcher` refusing, not this composable being hidden.
 */
@Composable
private fun PackagesSection(
    policy: PluginPolicy,
    packages: PackagesUi,
    noPluginsLeft: Boolean,
) {
    val installed = packages.installed
    val status = packages.status
    val message = packages.message
    val onRequest = packages.onRequest
    val onConfirm = packages.onConfirm
    val onCancel = packages.onCancel
    val onRemoveAll = packages.onRemoveAll

    FolioHeading("Extra Python packages")

    if (!policy.allowsPackageDownload) {
        FolioNote(
            stringResource(R.string.packages_none_here),
        )
        return
    }

    var wanted by remember { mutableStateOf("") }

    if (installed.isNotEmpty() || packages.canGoBack) PackageUpdates(packages)
    if (packages.canCheck && installed.isNotEmpty()) PackageAutoInstall()

    FolioGroup {
        item {
            FolioBody {
                when (status) {
                    is PackagesStatus.Resolving -> StatusLine("Working out what ${status.request} needs…")

                    is PackagesStatus.Fetching -> StatusLine("Downloading ${status.request}…")

                    is PackagesStatus.Working -> StatusLine(status.text)

                    is PackagesStatus.Confirming -> Notice(
                        NoticeTone.ATTENTION,
                        modifier = Modifier.semantics {
                            contentDescription = "What fetching would download"
                        },
                    ) {
                        val resolution = status.resolution
                        run {
                            Text(
                                pluralStringResource(
                                    R.plurals.packages_to_download, resolution.wheels.size, resolution.wheels.size,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                resolution.wheels.joinToString(", ") { "${it.name} ${it.version}" },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            // Said here because it is the number people are short of. Wheels are
                            // compressed, so what unpacks onto the device is several times what
                            // crosses the network, and quoting only the download would understate it.
                            Text(
                                stringResource(R.string.packages_unpacked),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (resolution.unavailable.isNotEmpty()) {
                                Text(
                                    "Not available for this device: " +
                                        resolution.unavailable.joinToString(", ") +
                                        ". Anything that needs one of those will fail with its name " +
                                        "rather than silently.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Text(
                                stringResource(R.string.packages_source_warning),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onConfirm,
                                    modifier = Modifier.semantics {
                                        contentDescription = "Download these packages"
                                    },
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(stringResource(R.string.download)) }
                                TonalButton(
                                    onClick = onCancel,
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(stringResource(R.string.not_now)) }
                            }
                        }
                    }

                    PackagesStatus.Idle -> {
                        OutlinedTextField(
                            value = wanted,
                            onValueChange = { wanted = it },
                            label = { Text(stringResource(R.string.package_name)) },
                            placeholder = { Text(stringResource(R.string.beangrow)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Name of a package to fetch" },
                        )
                        Button(
                            onClick = { onRequest(wanted); wanted = "" },
                            enabled = wanted.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "See what this would download" },
                            shapes = ButtonDefaults.shapes(),
                        ) { Text(stringResource(R.string.see_what_it_needs)) }
                    }
                }
                message?.let { StatusLine(it, onDismissError = rememberClear { a -> a.packagesState.clearMessage() }) }
            }
        }
    }
    FolioNote(
        stringResource(R.string.packages_network_note),
    )

    if (installed.isNotEmpty()) {
        // One row per package, and one per *package*, not per folder (device audit
        // 2026-10-10): `numpy`, `numpy-2.1.3.dist-info` and `numpy.libs` are one thing to a
        // person, "numpy 2.1.3".
        val grouped = remember(installed) { groupFetched(installed) }
        FolioHeading("Fetched and available to plugins")
        val fetchedLabel = pluralStringResource(R.plurals.fetched_packages, grouped.size, grouped.size)
        FolioGroup(
            modifier = Modifier.semantics { contentDescription = fetchedLabel },
        ) {
            grouped.forEach { pkg ->
                item {
                    Column {
                        val newer = packages.updates.firstOrNull { it.name == UpstreamRef.normalise(pkg.name) }
                        val alsoAdds = if (newer == null) emptyList() else packages.updates.filter { it.from == null }
                        val version = pkg.version?.let { stringResource(R.string.package_version, it) }
                        val update = newer?.let { stringResource(R.string.package_update_available, it.to) }
                        val adds = alsoAdds.takeIf { it.isNotEmpty() }
                            ?.let { stringResource(R.string.package_also_adds, it.joinToString { a -> a.name }) }
                        FolioRow(
                            title = pkg.name,
                            detail = listOfNotNull(version, update, adds).joinToString("\n").ifEmpty { null },
                            icon = Icons.Outlined.Inventory2,
                        )
                        // The version this package had before it was last updated, kept for this button.
                        packages.kept[UpstreamRef.normalise(pkg.name)]?.let { earlier ->
                            val spoken = stringResource(R.string.go_back_to_version_of, earlier, pkg.name)
                            FolioBody {
                                TonalButton(
                                    onClick = { packages.onGoBackOne(UpstreamRef.normalise(pkg.name)) },
                                    enabled = status is PackagesStatus.Idle,
                                    modifier = Modifier.semantics { contentDescription = spoken },
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(stringResource(R.string.go_back_to_version, earlier)) }
                            }
                        }
                    }
                }
            }
        }
        if (noPluginsLeft) {
            // As far as this can honestly go: a package is fetched by
            // name because the user asked for it, not declared by a plugin, so the app
            // has no dependency graph to work out which packages a removed plugin was the
            // only user of. What it can say truthfully is that nothing is left to use
            // them, and offer the removal that already exists.
            FolioNote("No plugins are installed any more, and these are only useful to plugins.")
        }
        var confirmingRemoval by remember { mutableStateOf(false) }
        if (confirmingRemoval) {
            ConfirmRemoval(
                title = stringResource(R.string.remove_every_fetched_package),
                body = pluralStringResource(R.plurals.remove_fetched_body, grouped.size, grouped.size),
                action = "Remove",
                onConfirm = onRemoveAll,
                onDismiss = { confirmingRemoval = false },
            )
        }
        TonalButton(colors = destructiveButtonColors(),
            onClick = { confirmingRemoval = true },
            modifier = Modifier.semantics {
                contentDescription = "Remove every fetched package"
            },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.remove_fetched_packages)) }
    }
}

/**
 * The curated catalogue: every plugin on awesome-beancount, with one button each.
 *
 * A row says what the plugin is for and nothing else: licence, test status and download
 * source were detail nobody choosing a plugin needed, and they buried the one line that
 * mattered. Installing is one tap; the only thing shown after it is the outcome.
 */
@Composable
internal fun CatalogueSection(
    catalogue: io.github.pintofi.beanbook.app.plugins.CatalogueUi,
    status: (String) -> PluginStatus = { PluginStatus.Unknown },
) {
    if (catalogue.entries.isEmpty()) return
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(PluginKind.ALL) }
    // The whole catalogue is longer than anybody scrolls through to reach the settings under
    // it, so it opens at five and the rest is one tap away. Searching or filtering is
    // already a narrowing, so the list starts short again whenever either changes.
    var expanded by remember(query, kind) { mutableStateOf(false) }

    // What is installed has a section of its own, above the list to choose from. Sorting
    // installed plugins to the top of the whole catalogue mixed "what I have" with "what I
    // could add", and a search or a filter could hide an installed plugin altogether.
    val installed = catalogue.entries.filter { it.id in catalogue.installed }
    if (installed.isNotEmpty()) {
        FolioHeading("Installed plugins")
        if (catalogue.canCheck) {
            CheckForUpdates(catalogue)
            AutomaticChecks(pluginSwitch = true)
        }
        FolioGroup {
            installed.forEach { entry -> item { CatalogueRow(entry, catalogue, status(entry.id)) } }
        }
    }

    FolioHeading(if (catalogue.canInstall) "Plugins you can install" else "Plugins people use")
    if (!catalogue.canInstall) {
        FolioNote(
            stringResource(R.string.plugins_no_download),
        )
    }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text(stringResource(R.string.search_plugins)) },
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        modifier = Modifier.fillMaxWidth(),
    )
    ConnectedChoiceRow(
        options = PluginKind.entries,
        selected = kind,
        onSelect = { kind = it },
        label = { it.label },
        describe = { "Show ${it.described}" },
        maxLines = 1,
        modifier = Modifier.fillMaxWidth(),
    )
    catalogue.message?.let {
        StatusLine(it, onDismissError = rememberClear { a -> a.catalogueState.clearMessage() })
    }
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val shown = catalogue.entries
        .filter { it.id !in catalogue.installed }
        .filter { kind.includes(it.kind) }
        .filter { entry ->
            val text = "${entry.name} ${entry.description}".lowercase()
            words.all { it in text }
        }
    if (shown.isEmpty()) {
        FolioNote("No plugin matches.")
    }
    val visible = if (expanded) shown else shown.take(CATALOGUE_PREVIEW)
    FolioGroup {
        visible.forEach { entry -> item { CatalogueRow(entry, catalogue, PluginStatus.Unknown) } }
    }
    val hidden = shown.size - visible.size
    if (hidden > 0) {
        TonalButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics {
                contentDescription = "Show the other $hidden plugins"
            },
            shapes = ButtonDefaults.shapes(),
        ) { Text("Show more ($hidden)") }
    } else if (expanded && shown.size > CATALOGUE_PREVIEW) {
        TonalButton(
            onClick = { expanded = false },
            modifier = Modifier.semantics { contentDescription = "Show fewer plugins" },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.show_fewer)) }
    }
}

/** How many plugins the list shows before "Show more". */
private const val CATALOGUE_PREVIEW = 5

/** The three ways to narrow the plugin list. */
internal enum class PluginKind(val label: String, val described: String) {
    ALL("All", "all plugins"),
    BEANCOUNT("Beancount", "plugins that change how the ledger loads"),
    FAVA("Fava", "plugins that add pages to Reports"),
    ;

    fun includes(kind: String): Boolean = when (this) {
        ALL -> true
        BEANCOUNT -> kind != "fava-extension"
        FAVA -> kind == "fava-extension"
    }
}

@Composable
private fun CatalogueRow(
    entry: io.github.pintofi.beanbook.core.data.PluginCatalogue.Entry,
    catalogue: io.github.pintofi.beanbook.app.plugins.CatalogueUi,
    status: PluginStatus,
) {
    val installed = entry.id in catalogue.installed
    val installedVersion = catalogue.installed[entry.id].orEmpty()
    val upstreamVersion = catalogue.updates[entry.id]
    val updatable = installed && (upstreamVersion != null || entry.updatesFrom(installedVersion))
    val updateTo = upstreamVersion ?: entry.install?.version
    val working = catalogue.status
    val busy = (working as? io.github.pintofi.beanbook.app.plugins.CatalogueStatus.Installing)?.id == entry.id
    FolioBody {
        Row(verticalAlignment = Alignment.Top) {
            FolioBadge(
                Icons.Outlined.Extension,
                tone = if (installed) FolioTone.ACCENT else FolioTone.PLAIN,
                modifier = Modifier.padding(end = Measure.indent),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Measure.tight),
            ) {
                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                if (installed) PluginStatusLine(status)
                Text(
                    entry.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // The one exception to "what it does": a plugin known not to run here says so,
                // so nobody installs it to find out.
                if (entry.status == "unsupported") {
                    Text(
                        "Does not work on Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (updatable) {
                    Text(
                        "Update available: $installedVersion → $updateTo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (installed && !busy) CatalogueMenu(entry, catalogue)
        }
        when {
            busy -> StatusLine(if (updatable) "Updating…" else "Installing…")
            installed && updatable && catalogue.canInstall -> FilledTonalButton(
                onClick = { catalogue.onUpdate(entry.id) },
                enabled = working is io.github.pintofi.beanbook.app.plugins.CatalogueStatus.Idle,
                modifier = Modifier.semantics { contentDescription = "Update ${entry.name}" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.update)) }
            installed -> Unit
            catalogue.canInstall && entry.install != null && entry.status != "unsupported" -> FilledTonalButton(
                onClick = { catalogue.onInstall(entry.id) },
                enabled = working is io.github.pintofi.beanbook.app.plugins.CatalogueStatus.Idle,
                modifier = Modifier.semantics { contentDescription = "Install ${entry.name}" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.install)) }
            else -> Unit
        }
    }
}

/** Going back a version and removing, for an installed catalogue plugin. */
@Composable
private fun CatalogueMenu(
    entry: io.github.pintofi.beanbook.core.data.PluginCatalogue.Entry,
    catalogue: io.github.pintofi.beanbook.app.plugins.CatalogueUi,
) {
    val idle = catalogue.status is io.github.pintofi.beanbook.app.plugins.CatalogueStatus.Idle
    OverflowMenu(
        stringResource(R.string.files_actions_for, entry.name),
        listOfNotNull(
            catalogue.previous[entry.id]?.let { earlier ->
                MenuAction(
                    stringResource(R.string.go_back_to_version, earlier),
                    stringResource(R.string.go_back_to_version_of, earlier, entry.name),
                    Icons.Outlined.History,
                    enabled = idle,
                    onClick = { catalogue.onRollback(entry.id) },
                )
            },
            MenuAction(
                stringResource(R.string.remove), "Remove ${entry.name}", Icons.Outlined.Delete,
                enabled = idle, removes = true, onClick = { catalogue.onRemove(entry.id) },
            ),
        ),
    )
}

/** What the card of a plugin added from a file can do about where its newer versions come from. */
internal class PluginSourceControls(
    val available: Boolean,
    /** The newer version the last check found. */
    val found: String?,
    val working: Boolean,
    val onAttach: (String) -> Unit,
    val onForget: () -> Unit,
    val onCheck: () -> Unit,
    val onReplace: () -> Unit,
)

/**
 * A source for a plugin added from a file: the name of a project on PyPI, which a check asks for its
 * newest version. Expert only. Nothing is asked until the person taps Check, and what it finds was not
 * tested with this app, which the card says; replacing keeps the copy that is there.
 */
@Composable
private fun PluginSource(plugin: io.github.pintofi.beanbook.core.data.InstalledPlugin, source: PluginSourceControls) {
    var editing by remember(plugin.id) { mutableStateOf(false) }
    var project by remember(plugin.id) { mutableStateOf("") }
    if (editing) {
        OutlinedTextField(
            value = project,
            onValueChange = { project = it },
            label = { Text(stringResource(R.string.name_of_the_project_on_pypi)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.hint_pypi_name)) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { editing = false; source.onAttach(project) },
                enabled = project.isNotBlank(),
                modifier = Modifier.semantics { contentDescription = "Save the source of ${plugin.name}" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.save)) }
            TonalButton(
                onClick = { editing = false },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.cancel)) }
        }
        return
    }
    val upstream = plugin.upstream
    if (upstream == null) {
        TonalButton(
            onClick = { editing = true },
            modifier = Modifier.semantics { contentDescription = "Set where ${plugin.name} comes from" },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.set_where_it_comes_from)) }
        return
    }
    Text(
        "Source: $upstream on PyPI. Newer versions are not tested with this app.",
        style = MaterialTheme.typography.bodySmall,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TonalButton(
            onClick = source.onCheck,
            enabled = !source.working,
            modifier = Modifier.semantics { contentDescription = "Check ${plugin.name} for a newer version" },
            shapes = ButtonDefaults.shapes(),
        ) { Text(if (source.working) "Checking…" else "Check for a newer version") }
        TonalButton(colors = destructiveButtonColors(),
            onClick = source.onForget,
            modifier = Modifier.semantics { contentDescription = "Forget the source of ${plugin.name}" },
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.forget_source)) }
    }
    source.found?.let { version ->
        Button(
            onClick = source.onReplace,
            enabled = !source.working,
            modifier = Modifier.semantics { contentDescription = "Replace ${plugin.name} with version $version" },
            shapes = ButtonDefaults.shapes(),
        ) { Text("Replace with $version") }
    }
}

/**
 * Whether the packages that were fetched have newer versions, asked of PyPI and Chaquopy's index when
 * the person taps; the update, with the earlier packages kept; and the way back.
 */
@Composable
private fun PackageUpdates(packages: PackagesUi) {
    val idle = packages.status is PackagesStatus.Idle
    val last = packages.lastChecked?.let {
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(it))
    }
    FolioBody {
        if (packages.canCheck && packages.installed.isNotEmpty()) {
            TonalButton(
                onClick = packages.onCheck,
                enabled = idle && !packages.checking,
                modifier = Modifier.semantics { contentDescription = "Check the fetched packages for updates" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(if (packages.checking) "Checking…" else "Check for package updates") }
            Text(
                last?.let { stringResource(R.string.last_checked, it) } ?: stringResource(R.string.not_checked_yet),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (packages.updates.isNotEmpty()) {
            Notice(
                NoticeTone.ATTENTION,
                modifier = Modifier.semantics { contentDescription = "Package updates available" },
            ) {
                Text(
                    packages.updates.joinToString("\n") {
                        if (it.from == null) "${it.name} ${it.to} (new, needed by the update)"
                        else "${it.name} ${it.from} → ${it.to}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.packages_update_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            packages.updates.filter { it.from != null }.forEach { update ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        "${update.name} ${update.from} → ${update.to}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    val describe = stringResource(R.string.update_one_package, update.name)
                    FilledTonalButton(
                        onClick = { packages.onUpdateOne(update.name) },
                        enabled = idle,
                        modifier = Modifier.semantics { contentDescription = describe },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.update)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = packages.onUpdate,
                    enabled = idle,
                    modifier = Modifier.semantics { contentDescription = "Update the fetched packages" },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.update_packages)) }
                TonalButton(
                    onClick = packages.onDismissUpdates,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.not_now)) }
            }
        }
        if (packages.canGoBack) {
            TonalButton(
                onClick = packages.onGoBack,
                enabled = idle,
                modifier = Modifier.semantics { contentDescription = "Go back to the earlier packages" },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.go_back_to_the_earlier_packages)) }
        }
    }
}

/**
 * Asks where each installed plugin came from whether there is a newer version. Only on a tap, and it
 * says which hosts it will ask; nothing checks on its own.
 */
@Composable
private fun CheckForUpdates(catalogue: io.github.pintofi.beanbook.app.plugins.CatalogueUi) {
    val last = catalogue.lastChecked?.let {
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            .format(java.util.Date(it))
    }
    FolioBody {
        TonalButton(
            onClick = catalogue.onCheck,
            enabled = !catalogue.checking &&
                catalogue.status is io.github.pintofi.beanbook.app.plugins.CatalogueStatus.Idle,
            modifier = Modifier.semantics { contentDescription = "Check installed plugins for updates" },
            shapes = ButtonDefaults.shapes(),
        ) { Text(if (catalogue.checking) "Checking…" else "Check for updates") }
        Text(
            last?.let { stringResource(R.string.last_checked, it) } ?: stringResource(R.string.not_checked_yet),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * How often Beanbook may look for newer plugins and packages by itself, and what that means: it asks the same
 * hosts as the button, and only tells you. Off until chosen. A notice that was posted and then the app was
 * stopped is followed by a check when this screen opens, so what it announced is listed here.
 */
@Composable
internal fun AutomaticChecks(pluginSwitch: Boolean, notificationsOn: Boolean? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as? io.github.pintofi.beanbook.app.BeancountApplication ?: return
    val settings = app.updateSettings
    val interval = settings.interval
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val none = app.catalogueState.updates.value.isEmpty() && app.packagesState.updates.value.isEmpty()
        if (settings.notified().isNotEmpty() && none) {
            app.catalogueState.checkForUpdates()
            app.packagesState.checkForUpdates()
        }
    }
    val names = io.github.pintofi.beanbook.app.plugins.UpdateInterval.entries.associateWith {
        stringResource(
            when (it) {
                io.github.pintofi.beanbook.app.plugins.UpdateInterval.OFF -> R.string.interval_off
                io.github.pintofi.beanbook.app.plugins.UpdateInterval.DAILY -> R.string.interval_daily
                io.github.pintofi.beanbook.app.plugins.UpdateInterval.WEEKLY -> R.string.interval_weekly
                io.github.pintofi.beanbook.app.plugins.UpdateInterval.MONTHLY -> R.string.interval_monthly
            },
        )
    }
    FolioBody {
        Text(stringResource(R.string.update_check_interval), style = MaterialTheme.typography.titleSmall)
        ConnectedChoiceRow(
            options = io.github.pintofi.beanbook.app.plugins.UpdateInterval.entries,
            selected = interval,
            onSelect = { choice ->
                orLog("save the check interval") { settings.saveInterval(choice) }
                io.github.pintofi.beanbook.app.plugins.UpdateWorker.apply(context, settings)
                val off = !io.github.pintofi.beanbook.app.reminders.ReminderNotice.notificationsOn(context)
                if (choice != io.github.pintofi.beanbook.app.plugins.UpdateInterval.OFF && off &&
                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                ) {
                    ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            label = { names.getValue(it) },
            describe = { "Check for updates ${names.getValue(it).lowercase()}" },
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(
                when (interval) {
                    io.github.pintofi.beanbook.app.plugins.UpdateInterval.OFF -> R.string.update_check_note_off
                    io.github.pintofi.beanbook.app.plugins.UpdateInterval.DAILY -> R.string.update_check_note_daily
                    io.github.pintofi.beanbook.app.plugins.UpdateInterval.WEEKLY -> R.string.update_check_note_weekly
                    io.github.pintofi.beanbook.app.plugins.UpdateInterval.MONTHLY -> R.string.update_check_note_monthly
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (interval != io.github.pintofi.beanbook.app.plugins.UpdateInterval.OFF &&
            !(notificationsOn ?: io.github.pintofi.beanbook.app.reminders.ReminderNotice.notificationsOn(context))
        ) {
            Text(
                stringResource(R.string.updates_notifications_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TonalButton(onClick = {
                orLog("open notification settings") {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }
            },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.updates_notifications_settings))
            }
        }
    }
    if (pluginSwitch && interval != io.github.pintofi.beanbook.app.plugins.UpdateInterval.OFF) {
        AutoInstallSwitch(
            title = stringResource(R.string.auto_install_plugins_title),
            detail = stringResource(R.string.auto_install_plugins_detail),
            confirmText = stringResource(R.string.auto_install_plugins_confirm),
            checked = settings.autoPlugins,
            onChange = {
                orLog("save the plugin update choice") { settings.saveAutoPlugins(it) }
                applyUpdateWork(context, settings)
            },
        )
    }
}

private fun applyUpdateWork(
    context: android.content.Context,
    settings: io.github.pintofi.beanbook.app.plugins.UpdateSettings,
) = io.github.pintofi.beanbook.app.plugins.UpdateWorker.apply(context, settings)

/** The name the provider gives a picked document, for the label shown against the plugin. */
private fun displayNameOf(context: android.content.Context, uri: android.net.Uri): String =
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val column = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()

/** The switch for package updates, shown once checks are on. */
@Composable
private fun PackageAutoInstall() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as? io.github.pintofi.beanbook.app.BeancountApplication ?: return
    val settings = app.updateSettings
    // The interval is chosen under Installed plugins; with no plugin installed that section is not there, so
    // it is offered here, and packages can be checked and updated on their own.
    val pluginsInstalled by app.catalogueState.installed.collectAsStateWithLifecycle()
    if (pluginsInstalled.isEmpty()) AutomaticChecks(pluginSwitch = false)
    if (settings.interval == io.github.pintofi.beanbook.app.plugins.UpdateInterval.OFF) return
    AutoInstallSwitch(
        title = stringResource(R.string.auto_install_packages_title),
        detail = stringResource(R.string.auto_install_packages_detail),
        confirmText = stringResource(R.string.auto_install_packages_confirm),
        checked = settings.autoPackages,
        onChange = {
            orLog("save the package update choice") { settings.saveAutoPackages(it) }
            applyUpdateWork(context, settings)
        },
    )
}
