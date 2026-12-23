package io.github.pintofi.beanbook.app.ui.onboarding

import io.github.pintofi.beanbook.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.ui.BeanbookMark
import io.github.pintofi.beanbook.app.ui.InBalanceStamp
import io.github.pintofi.beanbook.app.ui.LedgerHairline
import io.github.pintofi.beanbook.app.ui.RollingFigure
import io.github.pintofi.beanbook.app.ui.RuledColumn
import io.github.pintofi.beanbook.app.ui.theme.rememberAnimationsEnabled
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import kotlinx.coroutines.delay

/** The mark, eased in when motion is on and simply there when it is off. */
@Composable
internal fun ArrivingMark() {
    val animate = rememberAnimationsEnabled()
    val arrival = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) { if (animate) arrival.animateTo(1f, tween(500)) }
    BeanbookMark(
        size = 72.dp,
        modifier = Modifier.graphicsLayer {
            alpha = arrival.value
            val scale = 0.85f + 0.15f * arrival.value
            scaleX = scale
            scaleY = scale
        },
    )
}

/**
 * One example entry, to show what a ledger is before asking anything of the reader: a coffee
 * leaves Cash and lands under Food, the two figures cancel, and that is "in balance".
 *
 * The figure rolls in from zero and the stamp lands after it; with animations off both are simply
 * there. Read aloud as one sentence, since the layout is for the eye.
 */
@Composable
internal fun WelcomeExample(modifier: Modifier = Modifier) {
    val animate = rememberAnimationsEnabled()
    var shown by remember { mutableStateOf(!animate) }
    LaunchedEffect(animate) {
        if (animate) {
            delay(600)
            shown = true
        }
    }
    val mono = LedgerType.source.copy(color = MaterialTheme.colorScheme.onSurface)
    Surface(
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "An example entry. A coffee for 4.50 leaves Cash and is filed under Food. " +
                    "The two sides add up to zero, so the books are in balance."
            },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Measure.indent, vertical = Measure.gutter),
            verticalArrangement = Arrangement.spacedBy(Measure.gap),
        ) {
            Text(
                stringResource(R.string.a_ledger_is_a_list_of_entries_like_this),
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
            ExampleSheet(shown, animate, mono)
        }
    }
}

/** The paper inside the frame: the entry as the file has it, then the stamp. */
@Composable
private fun ExampleSheet(shown: Boolean, animate: Boolean, mono: TextStyle) {
    // Square and ruled, like every page of the ledger; only the frame around it is round.
    RuledColumn(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(end = Measure.gap),
    ) {
        // The lines are in the source face, as the entry form shows them under "Will be written as".
        Column(modifier = Modifier.padding(vertical = Measure.gap)) {
            Text("2026-10-21 * \"Coffee\"", style = mono)
            // An amount moves under its account at large text, instead of being squeezed out.
            FlowRow(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("  Expenses:Food", style = mono)
                RollingFigure(
                    text = if (shown) "4.50 USD" else "0.00 USD",
                    style = mono,
                    rollInFrom = if (animate) "0.00 USD" else null,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("  Assets:Cash", style = mono)
                Text(stringResource(R.string.s_4_50_usd), style = mono)
            }
        }
        LedgerHairline()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Measure.gap),
            modifier = Modifier.padding(vertical = Measure.gap),
        ) {
            Text(
                "What leaves one account arrives in another, so every entry adds up to zero.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            // Its room is kept from the start, so nothing moves when it lands.
            Box(Modifier.size(STAMP)) {
                if (shown) InBalanceStamp(modifier = Modifier.clearAndSetSemantics { }, size = STAMP)
            }
        }
    }
}

private val STAMP = 72.dp
