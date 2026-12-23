package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.Measure

/**
 * A list and the page opened from it. In one pane the page rises over the list; in two they sit side
 * by side and the page fades in where it is.
 */
@Composable
internal fun <T : Any> ListAndPage(
    twoPane: Boolean,
    open: T?,
    key: (T) -> Any,
    list: @Composable () -> Unit,
    page: @Composable (T) -> Unit,
) {
    if (twoPane) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { list() }
            VerticalDivider()
            LedgerContent(
                targetState = open,
                modifier = Modifier.weight(1f).fillMaxSize(),
                label = "page",
                contentKey = { it?.let(key) },
                move = { _, _ -> Move.none },
            ) { shown ->
                if (shown != null) {
                    page(shown)
                } else {
                    Box(Modifier.fillMaxSize().padding(Measure.gutter), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.pick_an_entry),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    } else {
        LedgerContent(
            targetState = open,
            label = "page",
            contentKey = { it?.let(key) },
            move = { _, to -> if (to != null) Move.deeper() else Move.back() },
        ) { shown ->
            // On its own paper, so the page leaving does not show through the one arriving.
            Box(Modifier.background(MaterialTheme.colorScheme.background)) {
                if (shown == null) list() else page(shown)
            }
        }
    }
}
