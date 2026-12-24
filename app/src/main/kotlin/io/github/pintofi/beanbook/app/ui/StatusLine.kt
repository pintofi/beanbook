package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme

/**
 * A message saying what the app is doing or what became of it. While the work is still going it becomes a banner with a
 * loading indicator and a moving bar.
 *
 * The app's status lines are written as the work goes -- "Downloading beangrow…", "Backing
 * up…", "Connecting…" -- and a line of text alone looks the same whether the work is moving
 * or stuck. Work in progress is the text ending in an ellipsis, which is how every one of them
 * is already worded; a finished result ends in a full stop and gets no indicator.
 *
 * Announced politely, so a screen reader hears the progress and then the outcome.
 */
@Composable
fun StatusLine(
    text: String,
    modifier: Modifier = Modifier,
    working: Boolean = isWorking(text),
    onDismissError: (() -> Unit)? = null,
) {
    if (working) {
        WorkingBanner(text, modifier)
        return
    }
    // A failure the caller can clear is told in a dialog only, so it is not missed below the fold and not
    // repeated in a box behind it; Close clears it.
    if (onDismissError != null && noticeKindOf(text) == NoticeKind.ERROR) {
        ErrorDialog(text, onDismissError)
        return
    }
    // A box of its own, in the colours of what it says, never a bare line of text. A new message
    // fades in over the last, unless the reader has motion off.
    androidx.compose.animation.Crossfade(
        targetState = text,
        animationSpec = androidx.compose.animation.core.tween(
            if (io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled.current) FADE_MS else 0,
        ),
        label = stringResource(R.string.statusline),
    ) { shown -> MessageBox(shown, modifier = modifier) }
}

/**
 * Work under way, where a small spinner beside small text was easy to miss: a tinted band with
 * the words at reading size, a larger indicator, and a bar that keeps moving along its foot.
 */
@Composable
fun WorkingBanner(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The Expressive loading indicator: its shapes turning say "still moving" where
                // a ring could be mistaken for stuck, and with animation off it is one still
                // shape (LedgerLoadingIndicator).
                LedgerLoadingIndicator(size = 28.dp, color = BeancountTheme.ledger.rule)
                Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            }
            // Still when animations are off, like the other rules (LedgerProgressRule).
            LedgerProgressRule(wavy = false)
        }
    }
}

private const val FADE_MS = 180

/** Whether [text] describes work still under way: the app writes those ending in "…". */
fun isWorking(text: String): Boolean = text.trimEnd().endsWith("…")

/** Clears a state holder's message once its error dialog is closed; the holders live in the application. */
@Composable
fun rememberClear(clear: (io.github.pintofi.beanbook.app.BeancountApplication) -> Unit): () -> Unit {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as? io.github.pintofi.beanbook.app.BeancountApplication
    return { app?.let(clear) }
}
