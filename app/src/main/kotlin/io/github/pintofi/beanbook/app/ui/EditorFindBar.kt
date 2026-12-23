package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.TextFind

/**
 * The find bar under the editor: a box, a count, previous and next, toggles for match case, whole word and regular
 * expression, a replace box with Replace and Replace all, and close. It sits at
 * the bottom so it rides above the keyboard, and Enter on the keyboard goes to the next match.
 */
@Composable
internal fun EditorFindBar(
    query: String,
    onQuery: (String) -> Unit,
    matchCase: Boolean,
    onMatchCase: (Boolean) -> Unit,
    count: Int,
    current: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    wholeWord: Boolean,
    onWholeWord: (Boolean) -> Unit,
    regex: Boolean,
    onRegex: (Boolean) -> Unit,
    invalid: Boolean,
    replacement: String,
    onReplacement: (String) -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val counter = when {
        query.isEmpty() -> ""
        invalid -> stringResource(R.string.find_invalid_pattern)
        count == 0 -> stringResource(R.string.find_none)
        count >= TextFind.CAP -> stringResource(R.string.find_capped, TextFind.CAP)
        else -> stringResource(R.string.find_position, current + 1, count)
    }
    // Docked: a tonal band the full width, apart from the text above it.
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQuery,
                    label = { Text(stringResource(R.string.find_in_file)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                val closeCd = stringResource(R.string.find_close)
                IconButton(
                    onClick = onClose, modifier = Modifier.semantics { contentDescription = closeCd },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Filled.Close, null)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    counter,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                val prevCd = stringResource(R.string.find_previous)
                val nextCd = stringResource(R.string.find_next)
                IconButton(
                    onClick = onPrevious,
                    enabled = count > 0,
                    modifier = Modifier.semantics { contentDescription = prevCd },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Filled.KeyboardArrowUp, null)
                }
                IconButton(
                    onClick = onNext,
                    enabled = count > 0,
                    modifier = Modifier.semantics { contentDescription = nextCd },
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, null)
                }
            }
            // The options scroll sideways on a narrow screen rather than squeezing the count.
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val on = stringResource(R.string.find_case_on)
                val off = stringResource(R.string.find_case_off)
                ToggleButton(
                    checked = matchCase,
                    onCheckedChange = onMatchCase,
                    modifier = Modifier.semantics { stateDescription = if (matchCase) on else off },
                ) { Text(stringResource(R.string.find_match_case)) }
                val stateOn = stringResource(R.string.find_option_on)
                val stateOff = stringResource(R.string.find_option_off)
                ToggleButton(
                    checked = wholeWord,
                    onCheckedChange = onWholeWord,
                    modifier = Modifier.semantics { stateDescription = if (wholeWord) stateOn else stateOff },
                ) { Text(stringResource(R.string.find_whole_word)) }
                ToggleButton(
                    checked = regex,
                    onCheckedChange = onRegex,
                    modifier = Modifier.semantics { stateDescription = if (regex) stateOn else stateOff },
                ) { Text(stringResource(R.string.find_regex)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = replacement,
                    onValueChange = onReplacement,
                    label = { Text(stringResource(R.string.find_replace_with)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = onReplace, enabled = count > 0,
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.find_replace)) }
                OutlinedButton(onClick = onReplaceAll, enabled = count > 0, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.find_replace_all))
                }
            }
        }
    }
}
