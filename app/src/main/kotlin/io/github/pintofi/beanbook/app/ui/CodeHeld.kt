package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.Measure

private const val NAMES_SHOWN = 3

/**
 * "Not now" for one ledger: whether it was said about this code, and how to say it. A ledger read with
 * nothing held forgets it, so code that is held again is shown again. [names] is null until it is read.
 */
@Composable
internal fun rememberNotNow(ledgerKey: String?, names: List<String>?): Pair<Boolean, () -> Unit> {
    var dismissed by rememberSaveable(ledgerKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(names) { if (names != null && names.isEmpty()) dismissed = null }
    val current = names.orEmpty().joinToString()
    return (dismissed == current) to { dismissed = current }
}

/**
 * Says that a ledger which arrived by import or restore has its code off, and offers to allow it. [names] is what
 * the engine left out. [onAllow] answers why it could not be allowed, or null when it was. With no [onNotNow]
 * there is nothing to put away: this is the card on the Plugins page.
 */
@Composable
internal fun CodeHeldNotice(
    names: List<String>,
    ledgerKey: String?,
    onAllow: () -> String?,
    modifier: Modifier = Modifier,
    onNotNow: (() -> Unit)? = null,
) {
    var allowed by rememberSaveable(ledgerKey) { mutableStateOf(false) }
    var failure by remember(ledgerKey) { mutableStateOf<String?>(null) }
    var reloaded by rememberSaveable(ledgerKey) { mutableStateOf(false) }
    // Allowed, read again, and then held again by a restore over the same ledger: ask afresh.
    LaunchedEffect(names.isEmpty()) {
        if (names.isEmpty()) {
            reloaded = allowed
        } else if (reloaded) {
            allowed = false
            reloaded = false
        }
    }
    val failed = failure?.let { stringResource(R.string.code_held_failed, it) }
    ErrorDialog(failed) { failure = null }
    var told by rememberSaveable(ledgerKey) { mutableStateOf(false) }
    if (allowed) {
        if (!told) {
            Notice(NoticeTone.SUCCESS, modifier = modifier) {
                Text(stringResource(R.string.code_held_allowed), style = MaterialTheme.typography.bodyMedium)
                TonalButton(onClick = { told = true }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.dismiss))
                }
            }
        }
        return
    }
    if (names.isEmpty()) return
    val shown = names.take(NAMES_SHOWN).joinToString(", ")
    val listed = if (names.size > NAMES_SHOWN) {
        stringResource(R.string.code_held_more, shown, names.size - NAMES_SHOWN)
    } else {
        shown
    }
    Notice(NoticeTone.ATTENTION, modifier = modifier) {
        Text(stringResource(R.string.code_held_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.code_held_body, listed), style = MaterialTheme.typography.bodyMedium)
        if (onNotNow == null) {
            Text(stringResource(R.string.code_held_effect), style = MaterialTheme.typography.bodyMedium)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Measure.snug)) {
            Button(
                onClick = {
                    failure = onAllow()
                    allowed = failure == null
                    told = false
                },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.code_held_allow)) }
            onNotNow?.let {
                TonalButton(onClick = it, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.code_held_not_now))
                }
            }
        }
    }
}
