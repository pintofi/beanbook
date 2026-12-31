package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.LocalPeeked
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred
import io.github.pintofi.beanbook.core.data.LogLevel
import io.github.pintofi.beanbook.core.data.LogLine
import io.github.pintofi.beanbook.core.data.idsBetween
import io.github.pintofi.beanbook.core.data.joinSelected
import io.github.pintofi.beanbook.core.data.parseLogLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the app has been doing, for somebody trying to say what went wrong.
 *
 * A person who meets a bug had nothing to send and nothing to read: the app kept no record,
 * and `android.util.Log` is gone by the time anyone asks. This is that record, on the device,
 * in front of the person it belongs to.
 *
 * **Nothing is sent from here.** Copy and Share hand the report to whatever the user chooses,
 * when they choose it. The app itself uploads nothing, in any edition, which is the promise
 * this screen has to be built around rather than an obstacle to work past.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun DiagnosticsScreen(
    read: () -> DiagnosticsRecord,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    readSystem: () -> List<String> = { emptyList() },
    onCopyLine: (String) -> Unit = {},
    onCopyLines: (String) -> Unit = {},
    onShareText: (String) -> Unit = {},
) {
    var confirmingClear by remember { mutableStateOf(false) }
    var reads by rememberSaveable { mutableStateOf(0) }
    var system by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var hidden by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var expanded by remember { mutableStateOf(emptySet<Int>()) }
    var selected by remember { mutableStateOf(emptySet<Int>()) }
    var anchor by remember { mutableStateOf<Int?>(null) }
    val selecting = selected.isNotEmpty()
    // Anything that changes which rows are on screen ends the selection, so it never holds rows out of sight.
    LaunchedEffect(system, query, hidden, reads) { selected = emptySet(); anchor = null }
    BackHandler(enabled = selecting && !LocalPeeked.current) { selected = emptySet(); anchor = null }

    // Read and parsed off the main thread, when the screen opens, after Clear, and when System is first opened.
    val record by produceState<DiagnosticsRecord?>(null, reads) {
        value = withContext(Dispatchers.IO) { read() }
    }
    val appLines by produceState<List<LogLine>?>(null, record) {
        value = record?.let { withContext(Dispatchers.Default) { parseLogLines(it.lines) } }
    }
    val systemLines by produceState<List<LogLine>?>(null, system, reads) {
        value = if (system) withContext(Dispatchers.IO) { parseLogLines(readSystem()) } else null
    }
    val lines = (if (system) systemLines else appLines).orEmpty()

    // Newest first: the reason anybody opens this is something that just happened.
    val shown = remember(lines, query, hidden) {
        lines.asReversed().filter { l ->
            (l.level?.name !in hidden) &&
                (query.isBlank() || l.raw.contains(query.trim(), ignoreCase = true))
        }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Box(modifier = modifier.fillMaxWidth()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .readableMeasureCentred()
            .scrollbar(listState),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = Measure.gutter,
            end = Measure.gutter,
            top = Measure.snug,
            // Room for the selection toolbar to float below the last line.
            bottom = if (selecting) Measure.actionClearance else Measure.section,
        ),
    ) {
        item(key = "head") {
            Column(verticalArrangement = Arrangement.spacedBy(Measure.snug)) {
                Text(
                    stringResource(R.string.diagnostics_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Measure.tight),
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val shareCd = stringResource(R.string.share_report_cd)
                    val copyCd = stringResource(R.string.copy_report_cd)
                    val clearCd = stringResource(R.string.clear_log_cd)
                    Button(
                        onClick = onShare, modifier = Modifier.semantics { contentDescription = shareCd },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.share_report))
                    }
                    TonalButton(
                        onClick = onCopy, modifier = Modifier.semantics { contentDescription = copyCd },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.copy_all))
                    }
                    TonalButton(
                        onClick = { confirmingClear = true },
                        modifier = Modifier.semantics { contentDescription = clearCd },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.clear)) }
                }
                if (!system) {
                    lines.lastOrNull { it.tag == "Diagnostics" && it.message.startsWith("crash on ") }?.let {
                        MessageBox(
                            stringResource(R.string.diagnostics_crash_banner, it.time.orEmpty()),
                            kind = NoticeKind.ERROR,
                        )
                    }
                }
                message?.let { StatusLine(it) }
                val appLog = stringResource(R.string.diagnostics_app)
                val systemLog = stringResource(R.string.diagnostics_system)
                ConnectedChoiceRow(
                    options = listOf(false, true),
                    selected = system,
                    onSelect = { system = it; expanded = emptySet() },
                    label = { if (it) systemLog else appLog },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.diagnostics_search)) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            val clearSearch = stringResource(R.string.diagnostics_search_clear_cd)
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.semantics { contentDescription = clearSearch },
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(Icons.Filled.Close, null)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                LevelChips(lines, hidden) { hidden = it }
                val loaded = if (system) systemLines != null else appLines != null
                if (system) {
                    Text(
                        stringResource(R.string.diagnostics_system_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Measure.tight),
                    )
                }
                if (loaded) {
                    val none = lines.isEmpty() || shown.isEmpty()
                    if (none) {
                        MessageBox(
                            stringResource(
                                when {
                                    lines.isNotEmpty() -> R.string.diagnostics_no_match
                                    system -> R.string.diagnostics_system_empty
                                    else -> R.string.diagnostics_empty
                                },
                            ),
                            kind = NoticeKind.INFO,
                        )
                    } else {
                        FolioHeading(
                            if (system) {
                                pluralStringResource(R.plurals.diagnostics_lines, lines.size, lines.size)
                            } else {
                                stringResource(
                                    R.string.diagnostics_summary,
                                    pluralStringResource(R.plurals.diagnostics_lines, lines.size, lines.size),
                                    describeSize(record?.sizeBytes ?: 0L),
                                )
                            },
                        )
                    }
                }
            }
        }
        // Each entry keeps its own row, with a hairline between (device audit 2026-10-10: lines that scrolled
        // sideways were cut at the edge and nothing said they went further).
        items(shown, key = { it.id }, contentType = { it.level }) { line ->
            LogRow(
                line,
                expanded = line.id in expanded,
                selecting = selecting,
                selected = line.id in selected,
                onToggle = {
                    if (selecting) {
                        selected = if (line.id in selected) selected - line.id else selected + line.id
                        anchor = line.id
                    } else {
                        expanded = if (line.id in expanded) expanded - line.id else expanded + line.id
                    }
                },
                onLongPress = {
                    val from = anchor
                    if (selecting && from != null) {
                        selected = selected + idsBetween(shown, from, line.id)
                    } else {
                        selected = setOf(line.id)
                    }
                    anchor = line.id
                },
                onCopyLine = onCopyLine,
            )
            LedgerHairline()
        }
    }
    // Both arrive and leave as the add button does. The count is held while the bar leaves.
    var shownCount by remember { mutableIntStateOf(0) }
    if (selecting) shownCount = selected.size
    LedgerAction(visible = selecting, modifier = Modifier.align(Alignment.BottomCenter)) {
        SelectionBar(
            count = shownCount,
            allSelected = shown.isNotEmpty() && shown.all { it.id in selected },
            onSelectAll = { selected = shown.map { it.id }.toSet() },
            onDeselect = { selected = emptySet(); anchor = null },
            onCopy = { onCopyLines(joinSelected(lines, selected)) },
            onShare = { onShareText(joinSelected(lines, selected)) },
            modifier = Modifier.padding(bottom = Measure.gap).keepClearOfUndoBar(),
        )
    }
    LedgerAction(
        visible = !selecting && listState.firstVisibleItemIndex > 1,
        modifier = Modifier.align(Alignment.BottomEnd),
    ) {
        val cd = stringResource(R.string.diagnostics_newest_cd)
        ExtendedFloatingActionButton(
            onClick = { scope.launch { listState.animateScrollToItem(0) } },
            icon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null) },
            text = { Text(stringResource(R.string.diagnostics_newest)) },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(Measure.gutter).keepClearOfUndoBar().semantics { contentDescription = cd },
        )
    }
    }

    if (confirmingClear) {
        val confirmCd = stringResource(R.string.diagnostics_clear_confirm_cd)
        androidx.compose.material3.AlertDialog(
            modifier = Modifier.clearFocusOnBlankTap(),
            onDismissRequest = { confirmingClear = false },
            title = { Text(stringResource(R.string.clear_the_log)) },
            text = {
                Text(
                    stringResource(R.string.diagnostics_clear_body),
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        confirmingClear = false
                        onClear()
                        reads++
                    },
                    modifier = Modifier.semantics { contentDescription = confirmCd },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.clear_it)) }
            },
            dismissButton = {
                TonalButton(
                    onClick = { confirmingClear = false },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.keep_it)) }
            },
        )
    }
}

/** One chip per level, with how many lines each has; a chip turned off hides that level. */
@Composable
private fun LevelChips(lines: List<LogLine>, hidden: List<String>, onChange: (List<String>) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Measure.snug),
    ) {
        for (level in listOf(LogLevel.ERROR, LogLevel.WARN, LogLevel.INFO, LogLevel.DEBUG)) {
            val n = lines.count { it.level == level }
            val on = level.name !in hidden
            val label = pluralStringResource(
                when (level) {
                    LogLevel.ERROR -> R.plurals.diagnostics_errors
                    LogLevel.WARN -> R.plurals.diagnostics_warnings
                    LogLevel.INFO -> R.plurals.diagnostics_info
                    LogLevel.DEBUG -> R.plurals.diagnostics_debug
                },
                n, n,
            )
            val cd = stringResource(if (on) R.string.diagnostics_chip_on else R.string.diagnostics_chip_off, label)
            FilterChip(
                selected = on,
                onClick = { onChange(if (on) hidden + level.name else hidden - level.name) },
                label = { Text(label) },
                modifier = Modifier.semantics { contentDescription = cd },
                shapes = FilterChipDefaults.shapes(),
            )
        }
    }
}

/** Bytes as a person reads them, so a small log does not report itself as "0 KB". */
@Composable
private fun describeSize(bytes: Long): String =
    if (bytes < 1024) stringResource(R.string.diagnostics_size_bytes, bytes.toInt())
    else stringResource(R.string.diagnostics_size_kb, (bytes / 1024).toInt())

/** What can be done with the picked lines, floating over the foot of the log. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SelectionBar(
    count: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onDeselect: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedCount = pluralStringResource(R.plurals.diagnostics_selected, count, count)
    // At large text only the number fits between the buttons; it is still announced in words.
    val roomForWords = LocalDensity.current.fontScale <= TOOLBAR_WORDS_FONT_SCALE
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
        modifier = modifier,
    ) {
        ToolbarAction(R.string.diagnostics_selection_done, Icons.Filled.Close, onDeselect)
        Text(
            if (roomForWords) selectedCount else count.toString(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 8.dp)
                .semantics {
                    contentDescription = selectedCount
                    liveRegion = LiveRegionMode.Polite
                },
        )
        if (allSelected) {
            ToolbarAction(R.string.diagnostics_deselect, Icons.Filled.Deselect, onDeselect)
        } else {
            ToolbarAction(R.string.diagnostics_select_all, Icons.Filled.SelectAll, onSelectAll)
        }
        ToolbarAction(R.string.diagnostics_copy_selected, Icons.Filled.ContentCopy, onCopy)
        ToolbarAction(R.string.diagnostics_share_selected, Icons.Filled.Share, onShare)
    }
}

@Composable
private fun ToolbarAction(label: Int, icon: ImageVector, onClick: () -> Unit) {
    val describe = stringResource(label)
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = describe },
        shapes = IconButtonDefaults.shapes(),
    ) { Icon(icon, contentDescription = null) }
}

private const val TOOLBAR_WORDS_FONT_SCALE = 1.3f

/** What the log holds right now: the lines to show, and what they cost on the device. */
data class DiagnosticsRecord(val lines: List<String>, val sizeBytes: Long)

/**
 * What the diagnostics screen needs, as one value.
 *
 * Built where the log and the share sheet live, so the screen stays a screen: it renders
 * lines and reports taps, and never reads a file or starts an intent itself.
 */
data class DiagnosticsUi(
    val read: () -> DiagnosticsRecord,
    val onCopy: () -> Unit,
    val onShare: () -> Unit,
    val onClear: () -> Unit,
    val message: String? = null,
    val readSystem: () -> List<String> = { emptyList() },
    val onCopyLine: (String) -> Unit = {},
    val onCopyLines: (String) -> Unit = {},
    val onShareText: (String) -> Unit = {},
)
