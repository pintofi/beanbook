package io.github.pintofi.beanbook.app.about

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioRow
import io.github.pintofi.beanbook.app.ui.RollingFigure
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.folioContainer
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.totalRule

/*
 * The heroes of the 1.2 page. Each performs its feature once, on the clock it is given, using the app's own
 * components and invented values; none of it is a real ledger. They play once and hold still, and with animation
 * off each stands on its `stillMs` frame. Replaced with the page at the next x.y.0.
 */

private fun Modifier.rise(clock: () -> Float, at: Int, distance: Dp = 12.dp): Modifier = graphicsLayer {
    val p = clock.phase(at)
    alpha = p
    translationY = (1f - p) * distance.toPx()
}

private fun Modifier.appear(clock: () -> Float, at: Int): Modifier = graphicsLayer { alpha = clock.phase(at) }

/** A highlight that grows from the start edge behind the text it marks. */
private fun Modifier.marked(clock: () -> Float, at: Int, colour: Color): Modifier = drawBehind {
    val w = size.width * clock.phase(at)
    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f
    drawRect(colour, Offset(x, 0f), Size(w, size.height), alpha = 1f)
}

@Composable
private fun Source(text: String, modifier: Modifier = Modifier, bold: Boolean = false) =
    Text(text, style = LedgerType.source, fontWeight = if (bold) FontWeight.SemiBold else null, modifier = modifier)

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Surface(
    shape = BeanbookShape.notice,
    // The raised colour the folio rows use, with an edge: on AMOLED the page's own surface is the same black
    // as the plate behind a specimen, and a card the colour of its ground is not a card.
    color = folioContainer(),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation = 1.dp,
    modifier = modifier.fillMaxWidth(),
) { Column(Modifier.padding(Measure.gap), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() } }

// 1 -------------------------------------------------------------------------------------------------------------

/** A bank message with its amount, payee and date marked, and the entry it fills in. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoutHero(c: () -> Float) {
    val mark = MaterialTheme.colorScheme.primaryContainer
    val rule = BeancountTheme.ledger.rule
    Column(verticalArrangement = Arrangement.spacedBy(Measure.section)) {
        Card {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(stringResource(R.string.nf_s_msg_spent), Modifier.align(Alignment.Bottom))
                Token(stringResource(R.string.nf_s_msg_amount), R.string.layout_role_amount, c, 320, mark)
                Text(stringResource(R.string.nf_s_msg_at), Modifier.align(Alignment.Bottom))
                Token(stringResource(R.string.nf_s_msg_payee), R.string.layout_role_payee, c, 600, mark)
                Text(stringResource(R.string.nf_s_msg_on), Modifier.align(Alignment.Bottom))
                Token(stringResource(R.string.nf_s_msg_date), R.string.layout_role_date, c, 880, mark)
            }
        }
        Card(Modifier.rise(c, 1240).totalRule(rule) { c.phase(1880, 640) }) {
            Source(stringResource(R.string.nf_s_entry_head))
            Row {
                Source(stringResource(R.string.nf_s_entry_acct))
                if (c.reached(1460)) {
                    RollingFigure(
                        stringResource(R.string.nf_s_amount),
                        LedgerType.source,
                        rollInFrom = stringResource(R.string.nf_s_zero),
                    )
                } else {
                    Source(stringResource(R.string.nf_s_zero))
                }
            }
        }
    }
}

@Composable
private fun Token(text: String, role: Int, c: () -> Float, at: Int, mark: Color) {
    Column {
        Text(
            stringResource(role),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.appear(c, at),
        )
        Text(text, Modifier.marked(c, at, mark).padding(horizontal = 4.dp), fontWeight = FontWeight.SemiBold)
    }
}

// 2 -------------------------------------------------------------------------------------------------------------

/** A backup's count chosen, and one file checked without restoring it. */
@Composable
private fun BackupHero(c: () -> Float) {
    FolioGroup {
        item {
            FolioRow(
                title = stringResource(R.string.backups_to_keep),
                trailing = {
                    RollingFigure(
                        stringResource(if (c.reached(600)) R.string.nf_s_keep_new else R.string.nf_s_keep_old),
                        LedgerType.source,
                    )
                },
            )
        }
        item {
            FolioRow(
                title = stringResource(R.string.check_a_backup),
                detail = stringResource(R.string.nf_s_backup_file),
                trailing = {
                    Text(
                        stringResource(R.string.nf_s_backup_ok),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.appear(c, 1500),
                    )
                },
            )
        }
    }
}

// 3 -------------------------------------------------------------------------------------------------------------

/** The notice an imported ledger opens with. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeldHero(c: () -> Float) {
    Card(Modifier.rise(c, 320, 24.dp)) {
        Text(stringResource(R.string.code_held_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.code_held_body, stringResource(R.string.nf_s_code_name)),
            modifier = Modifier.appear(c, 900),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Measure.snug), modifier = Modifier.appear(c, 1500)) {
            Button(onClick = {}, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.code_held_allow)) }
            TonalButton(onClick = {}, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.code_held_not_now))
            }
        }
    }
}

// 4 -------------------------------------------------------------------------------------------------------------

/** A handle dragged down the side of the journal, and the month it has reached. */
@Composable
private fun MonthsHero(c: () -> Float) {
    val month = when {
        c.reached(1500) -> R.string.nf_s_month3
        c.reached(900) -> R.string.nf_s_month2
        else -> R.string.nf_s_month1
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Measure.gap)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Measure.snug)) {
            Text(stringResource(month), style = MaterialTheme.typography.titleMedium)
            Card { Source(stringResource(R.string.nf_s_row1)) }
            Card { Source(stringResource(R.string.nf_s_row2)) }
            Card { Source(stringResource(R.string.nf_s_row3)) }
        }
        Box(Modifier.width(8.dp).height(180.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)) {
            Box(
                Modifier.width(8.dp).height(48.dp)
                    .graphicsLayer { translationY = c.phase(320, 1400) * 132.dp.toPx() }
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}

// The page ------------------------------------------------------------------------------------------------------

internal val NEW_1_2_FEATURES = listOf(
    Feature(
        title = R.string.nf_layout_title,
        hook = R.string.nf_layout_hook,
        alt = R.string.nf_layout_alt,
        steps = listOf(R.string.nf_layout_s1, R.string.nf_layout_s2, R.string.nf_layout_s3),
        note = R.string.nf_layout_note,
        open = "MORE:ENTRY_FILES",
        stepAt = listOf(320, 880, 1460),
        totalMs = 2520,
        specimen = { LayoutHero(it) },
    ),
    Feature(
        title = R.string.nf_backup_title,
        hook = R.string.nf_backup_hook,
        alt = R.string.nf_backup_alt,
        steps = listOf(R.string.nf_backup_s1, R.string.nf_backup_s2, R.string.nf_backup_s3),
        note = R.string.nf_backup_note,
        open = "MORE:BACKUP",
        stepAt = listOf(320, 600, 1500),
        totalMs = 2000,
        specimen = { BackupHero(it) },
    ),
    Feature(
        title = R.string.nf_held_title,
        hook = R.string.nf_held_hook,
        alt = R.string.nf_held_alt,
        steps = listOf(R.string.nf_held_s1, R.string.nf_held_s2, R.string.nf_held_s3),
        note = R.string.nf_held_note,
        open = "MORE:PLUGINS",
        stepAt = listOf(320, 900, 1500),
        totalMs = 2000,
        specimen = { HeldHero(it) },
    ),
    Feature(
        title = R.string.nf_months_title,
        hook = R.string.nf_months_hook,
        alt = R.string.nf_months_alt,
        steps = listOf(R.string.nf_months_s1, R.string.nf_months_s2),
        open = "JOURNAL",
        stepAt = listOf(320, 900),
        totalMs = 2000,
        specimen = { MonthsHero(it) },
    ),
)
