package io.github.pintofi.beanbook.app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics

/** True inside setup for one more ledger: the page it sits on takes Back from its first page. */
internal val LocalSetupOverApp = compositionLocalOf { false }

/**
 * The app, and over it [setup] while [adding] a ledger, so that leaving setup uncovers the app. The app starts
 * afresh if setup ends on another ledger than it began on.
 */
@Composable
internal fun SetupOverApp(
    activeId: String,
    adding: Boolean,
    onLeave: () -> Unit,
    setup: @Composable () -> Unit,
    app: @Composable () -> Unit,
) {
    var begunOn by rememberSaveable { mutableStateOf<String?>(null) }
    var fresh by rememberSaveable { mutableIntStateOf(0) }
    if (adding && begunOn == null) begunOn = activeId
    if (!adding && begunOn != null) {
        if (begunOn != activeId) fresh++
        begunOn = null
    }
    CompositionLocalProvider(LocalPeeked provides (adding || LocalPeeked.current)) {
        Box(if (adding) Modifier.clearAndSetSemantics {} else Modifier) { key(fresh) { app() } }
    }
    PageStack(
        pages = if (adding) listOf(Unit) else emptyList(),
        onBack = { onLeave() },
        preview = { true },
        base = {},
    ) {
        CompositionLocalProvider(LocalSetupOverApp provides true) { setup() }
    }
}
