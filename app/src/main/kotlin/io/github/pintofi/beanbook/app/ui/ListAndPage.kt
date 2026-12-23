package io.github.pintofi.beanbook.app.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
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
        val motion = LocalMotionEnabled.current
        SharedTransitionLayout {
            LedgerContent(
                targetState = open,
                label = "page",
                contentKey = { it?.let(key) },
                move = { _, to -> if (to != null) Move.deeper() else Move.back() },
            ) { shown ->
                val scopes = if (motion) SharedEntryScopes(this@SharedTransitionLayout, this) else null
                CompositionLocalProvider(LocalSharedEntry provides scopes) {
                    // On its own paper, so the page leaving does not show through the one arriving.
                    Box(Modifier.sharedEntry(shown?.let(key)).background(MaterialTheme.colorScheme.background)) {
                        if (shown == null) list() else page(shown)
                    }
                }
            }
        }
    }
}

/** What a row and the page it opens need to be drawn as one thing changing size. */
internal class SharedEntryScopes(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

/** Null in two panes, with animation off, and on a screen shown on its own. */
internal val LocalSharedEntry = compositionLocalOf<SharedEntryScopes?> { null }

/** Grows into, and shrinks back into, whatever else carries the same [key]; nothing without one. */
@Composable
internal fun Modifier.sharedEntry(key: Any?): Modifier {
    val scopes = LocalSharedEntry.current
    if (scopes == null || key == null) return this
    return with(scopes.transition) {
        this@sharedEntry.sharedBounds(rememberSharedContentState(key), scopes.visibility)
    }
}
