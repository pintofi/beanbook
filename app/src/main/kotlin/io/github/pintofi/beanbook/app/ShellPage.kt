package io.github.pintofi.beanbook.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import io.github.pintofi.beanbook.app.about.helpLink
import io.github.pintofi.beanbook.app.ui.LocalUndoClearance
import io.github.pintofi.beanbook.app.ui.UndoClearance
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot

/**
 * One page over the app: its own bar, its own insets and its own room for the keyboard. [content] is given the
 * edit session the page was opened for, which it keeps while it leaves.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShellPage(
    shown: Shown,
    /** Whether this is the form in use, rather than one on its way out. */
    current: Boolean,
    editSession: EntryEditSession?,
    ledger: LedgerSnapshot?,
    onClose: () -> Unit,
    content: @Composable (EntryEditSession?) -> Unit,
) {
    val held = remember { arrayOfNulls<EntryEditSession>(1) }
    if (current) held[0] = editSession
    val form = shown is Shown.Form
    val section = (shown as? Shown.Section)?.section
    val largeTitle = if (section != null && hasLargeTitle(Surface.MORE, false, section)) {
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    } else {
        null
    }
    val clearance = remember { UndoClearance() }
    Scaffold(
        modifier = Modifier.fillMaxSize().keyboardPadding(),
        // The keyboard's height is applied once, above.
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.ime),
        // Not over the form, which says "Saved." beside its own button.
        snackbarHost = { if (!form) UndoBar(clearance) },
        topBar = {
            // An open entry has its own way back, at the foot of the page.
            if (shown !is Shown.Entry) {
                LedgerTopBar(
                    projectName = ledger?.title ?: "Beanbook",
                    health = null,
                    sectionTitle = section?.label,
                    adding = form,
                    editing = form && held[0] != null,
                    help = helpLink(Surface.MORE.takeIf { section != null } ?: Surface.HOME, section, form),
                    largeTitle = largeTitle,
                    onBack = onClose,
                    onSwitchProject = {},
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .then(largeTitle?.let { Modifier.nestedScroll(it.nestedScrollConnection) } ?: Modifier),
        ) {
            CompositionLocalProvider(LocalUndoClearance provides clearance) { content(held[0]) }
        }
    }
}
