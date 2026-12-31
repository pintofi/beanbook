package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R

/** Lets a page ask the shell to put the add button away while something of its own sits where it floats. */
val LocalHoldAction = compositionLocalOf<(Boolean) -> Unit> { {} }

/** What can be done with the picked Journal entries, floating over the foot of the list. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SelectionToolbar(
    count: Int,
    onCancel: () -> Unit,
    onSelectAll: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cancel = stringResource(R.string.journal_cancel_selection)
    val selectAll = stringResource(R.string.journal_select_all)
    val delete = stringResource(R.string.journal_delete_selected)
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
        modifier = modifier,
    ) {
        IconButton(
            onClick = onCancel,
            modifier = Modifier.semantics { contentDescription = cancel },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.Close, contentDescription = null) }
        Text(
            pluralStringResource(R.plurals.diagnostics_selected, count, count),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        IconButton(
            onClick = onSelectAll,
            modifier = Modifier.semantics { contentDescription = selectAll },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.SelectAll, contentDescription = null) }
        androidx.compose.material3.FilledIconButton(colors = destructiveIconButtonColors(),
            onClick = onDelete,
            modifier = Modifier.semantics { contentDescription = delete },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Outlined.Delete, contentDescription = null) }
    }
}
