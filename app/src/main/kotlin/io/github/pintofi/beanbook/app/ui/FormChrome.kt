package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.theme.Measure

/**
 * The entry forms' save area, pinned under the form.
 *
 * Save was at the very end of a form two and a half screens long, and the message that said
 * why a save was refused appeared *under* it, below the fold, where it was missed right after
 * the tap that caused it (device audit 2026-10-10). The bar stays on screen -- above the
 * keyboard while one is up, since the shell insets the whole app for it -- and what the form
 * has to say is said on the bar, beside the button that it is about.
 *
 * [problems] are what stops the save; [message] is what the last save did. A problem is in the
 * error colour with the attention mark; a result in ink. Both are announced politely.
 */
@Composable
fun FormSaveBar(
    message: String?,
    modifier: Modifier = Modifier,
    /** Left out by a form that lists its problems in its own scroll, where the person is looking. */
    problems: List<String> = emptyList(),
    /** Buttons that answer the problems above, such as opening an account the entry names. */
    problemActions: @Composable () -> Unit = {},
    button: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            // Inside the page gutter, like every rule on a form: drawn edge to edge it was the one
            // thing in the forms' side margins, which the pixel gate refuses.
            LedgerHairline(Modifier.padding(horizontal = Measure.gutter))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Measure.gutter, vertical = Measure.gap),
            ) {
                // No spacedBy: an empty slot would still take its space, and the button would sit low.
                val below = Modifier.padding(bottom = if (problems.isEmpty()) 0.dp else Measure.snug)
                FormProblems(problems, problemActions, below)
                val haptics = rememberOutcomeHaptics()
                LaunchedEffect(message) { if (message?.startsWith("Not saved") == true) haptics.reject() }
                LedgerReveal(
                    visible = message != null && problems.isEmpty(),
                    label = stringResource(R.string.formmessage),
                ) {
                    val shown = remember(message) { message }.orEmpty()
                    Box(Modifier.padding(bottom = Measure.snug)) { StatusLine(shown) }
                }
                Column(modifier = Modifier.heightIn(min = 52.dp), content = button)
            }
        }
    }
}

/**
 * What is wrong with the form, in the error box, with the buttons that answer it. Read out when it appears.
 * The save bar holds it for the forms that keep it there; the entry form puts it in its scroll.
 */
@Composable
fun FormProblems(
    problems: List<String>,
    actions: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Measure.snug)) {
        LedgerReveal(visible = problems.isNotEmpty(), label = stringResource(R.string.formproblems)) {
            // Held while it collapses, so the words do not vanish a frame before the room.
            val shown = remember(problems) { problems }
            // As sentences: the checks are written for logs ("a transaction needs at
            // least two postings"), the form is read by a person. In the error box.
            MessageBox(
                shown.take(MAX_SHOWN).joinToString("\n") { it.replaceFirstChar { c -> c.uppercase() } } +
                    if (shown.size > MAX_SHOWN) "\nand ${shown.size - MAX_SHOWN} more" else "",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                kind = NoticeKind.ERROR,
            )
        }
        if (problems.isNotEmpty()) actions()
    }
}

/** A bar shows three problems and counts the rest; the form above lists every field. */
private const val MAX_SHOWN = 3
