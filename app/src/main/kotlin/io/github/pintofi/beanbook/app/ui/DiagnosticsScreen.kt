package io.github.pintofi.beanbook.app.ui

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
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
    BackHandler(enabled = selecting) { selected = emptySet(); anchor = null }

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
            .readableMeasureCentred(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = Measure.gutter,
            end = Measure.gutter,
            top = Measure.snug,
            bottom = Measure.section,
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
                    OutlinedButton(
                        onClick = onCopy, modifier = Modifier.semantics { contentDescription = copyCd },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.copy_all))
                    }
                    OutlinedButton(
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
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false, true).forEachIndexed { i, isSystem ->
                        SegmentedButton(
                            selected = system == isSystem,
                            onClick = { system = isSystem; expanded = emptySet() },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) {
                            Text(
                                stringResource(
                                    if (isSystem) R.string.diagnostics_system else R.string.diagnostics_app,
                                ),
                            )
                        }
                    }
                }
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
        if (selecting) {
            stickyHeader(key = "selection") {
                SelectionBar(
                    count = selected.size,
                    allSelected = shown.isNotEmpty() && shown.all { it.id in selected },
                    onSelectAll = { selected = shown.map { it.id }.toSet() },
                    onDeselect = { selected = emptySet(); anchor = null },
                    onCopy = { onCopyLines(joinSelected(lines, selected)) },
                    onShare = { onShareText(joinSelected(lines, selected)) },
                )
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
    if (listState.firstVisibleItemIndex > 1) {
        val cd = stringResource(R.string.diagnostics_newest_cd)
        SmallFloatingActionButton(
            onClick = { scope.launch { listState.animateScrollToItem(0) } },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(Measure.gutter)
                .semantics { contentDescription = cd },
        ) { Text(stringResource(R.string.diagnostics_newest), modifier = Modifier.padding(horizontal = 12.dp)) }
    }
    }

    if (confirmingClear) {
        val confirmCd = stringResource(R.string.diagnostics_clear_confirm_cd)
        androidx.compose.material3.AlertDialog(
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
                ) { Text(stringResource(R.string.clear_it)) }
            },
            dismissButton = {
                OutlinedButton(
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
                leadingIcon = if (on) {
                    { Icon(Icons.Filled.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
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

/** Pinned above the rows while some are selected: how many, and what can be done with them. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SelectionBar(
    count: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onDeselect: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = Measure.snug),
    ) {
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.padding(horizontal = Measure.tight, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                pluralStringResource(R.plurals.diagnostics_selected, count, count),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            OutlinedButton(onClick = if (allSelected) onDeselect else onSelectAll, shapes = ButtonDefaults.shapes()) {
                Text(
                    stringResource(
                        if (allSelected) R.string.diagnostics_deselect else R.string.diagnostics_select_all,
                    ),
                )
            }
            Button(
                onClick = onCopy,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.diagnostics_copy_selected)) }
            Button(
                onClick = onShare,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.diagnostics_share_selected)) }
            OutlinedButton(
                onClick = onDeselect,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.diagnostics_selection_done)) }
        }
    }
}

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
