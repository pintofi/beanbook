package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.core.data.LogLevel
import io.github.pintofi.beanbook.core.data.LogLine

/** A level shown by shape and letter as well as colour, so it reads without telling reds from greys. */
private data class LevelMark(val icon: ImageVector?, val letter: String, val colour: Color, val word: Int)

@Composable
private fun markFor(level: LogLevel?): LevelMark = when (level) {
    LogLevel.ERROR -> LevelMark(Icons.Filled.Error, "E", MaterialTheme.colorScheme.error, R.string.level_error)
    LogLevel.WARN -> LevelMark(Icons.Filled.Warning, "W", BeancountTheme.ledger.pending, R.string.level_warning)
    LogLevel.INFO ->
        LevelMark(Icons.Outlined.Info, "I", MaterialTheme.colorScheme.onSurfaceVariant, R.string.level_info)
    LogLevel.DEBUG ->
        LevelMark(Icons.Outlined.BugReport, "D", MaterialTheme.colorScheme.outline, R.string.level_debug)
    null -> LevelMark(null, "", MaterialTheme.colorScheme.outline, R.string.level_none)
}

/**
 * One entry: time, level and tag on a line that wraps, then the message cut to three lines. A tap opens the
 * whole message in selectable text; a long press, or the "copy this line" action, copies the entry as written.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun LogRow(
    line: LogLine,
    expanded: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onCopyLine: (String) -> Unit,
) {
    val mark = markFor(line.level)
    val word = stringResource(mark.word)
    val copyLabel = stringResource(R.string.diagnostics_copy_line_action)
    val state = stringResource(
        when {
            selecting && selected -> R.string.diagnostics_row_selected
            selecting -> R.string.diagnostics_row_not_selected
            expanded -> R.string.state_expanded
            else -> R.string.state_collapsed
        },
    )
    val scheme = MaterialTheme.colorScheme
    val tint = when {
        selected -> scheme.primaryContainer.copy(alpha = 0.5f)
        line.level == LogLevel.ERROR -> scheme.errorContainer.copy(alpha = 0.2f)
        else -> Color.Transparent
    }
    val clock = line.time?.substringAfterLast(' ')
    val spoken = stringResource(R.string.diagnostics_row_cd, word, line.tag.orEmpty(), clock.orEmpty(), line.message)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tint)
            .heightIn(min = 48.dp)
            .combinedClickable(
                onClick = onToggle,
                onLongClick = onLongPress,
                onClickLabel = stringResource(
                    if (expanded) R.string.diagnostics_collapse else R.string.diagnostics_expand,
                ),
                onLongClickLabel = stringResource(R.string.diagnostics_select_row),
            )
            .padding(vertical = 6.dp, horizontal = Measure.tight)
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                stateDescription = state
                customActions = listOf(CustomAccessibilityAction(copyLabel) { onCopyLine(line.raw); true })
            },
    ) {
        if (line.level != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) {
                        Icon(
                            if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            null,
                            tint = if (selected) scheme.primary else scheme.outline,
                            modifier = Modifier.padding(end = 6.dp).size(18.dp),
                        )
                    }
                    mark.icon?.let { Icon(it, null, tint = mark.colour, modifier = Modifier.size(16.dp)) }
                    Text(
                        mark.letter,
                        color = mark.colour,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(clock.orEmpty(), style = LedgerType.small, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    line.tag.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                )
            }
        }
        if (expanded) {
            line.time?.let { Text(it, style = LedgerType.small, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            SelectionContainer { Text(line.message, style = LedgerType.small) }
            OutlinedButton(
                onClick = { onCopyLine(line.raw) },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.copy_line)) }
        } else {
            Text(line.message, style = LedgerType.small, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
