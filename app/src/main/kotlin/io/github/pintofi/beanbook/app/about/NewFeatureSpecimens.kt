package io.github.pintofi.beanbook.app.about

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.FilterChip
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioRow
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.RollingFigure
import io.github.pintofi.beanbook.app.ui.folioContainer
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.Motion
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.app.ui.totalRule

/*
 * The heroes of the 1.1 page. Each performs its feature once, from the problem to the answer, on the clock it is
 * given, using the app's own components and invented values; none of it is a real ledger. They play once and hold
 * still, because the app does not loop motion, and with animation off each stands on its `stillMs` frame. Replaced
 * with the page at the next x.y.0.
 *
 * The beats inside a hero are a drawing, not a list someone scans, which is why they are sequenced here.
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
private fun Chip(text: String, modifier: Modifier = Modifier) =
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier,
    ) {
        Text(
            text,
            style = LedgerType.source,
            modifier = Modifier.padding(horizontal = Measure.snug, vertical = 4.dp),
        )
    }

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

/** Two switches turned on, the senders listed, and a notice that shows no amount. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextsHero(c: () -> Float) {
    Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        FolioGroup {
            item {
                FolioRow(
                    title = stringResource(R.string.nf_s_texts_on),
                    trailing = { Switch(checked = c.reached(320), onCheckedChange = null) },
                )
            }
            item {
                FolioRow(
                    title = stringResource(R.string.nf_s_apps_on),
                    trailing = { Switch(checked = c.reached(1000), onCheckedChange = null) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Measure.snug), modifier = Modifier.appear(c, 640)) {
            Chip(stringResource(R.string.nf_s_sender1))
            Chip(stringResource(R.string.nf_s_sender2))
        }
        Card(Modifier.rise(c, 1400, 24.dp)) {
            Text(stringResource(R.string.captured_notice_public), style = MaterialTheme.typography.bodyMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(Measure.snug),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.captured_heading),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (c.reached(1800)) RollingFigure("1", LedgerType.source, rollInFrom = "0") else Source("0")
            }
        }
    }
}

// 3 -------------------------------------------------------------------------------------------------------------

/** The ledger folder, a search that finds a line, and a deleted file moving to the trash. */
@Composable
private fun FilesHero(c: () -> Float) {
    val typed = stringResource(R.string.nf_s_search)
    val shown = typed.take((c.phase(320, 420) * typed.length).toInt())
    Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        Row(
            Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, BeanbookShape.control)
                .padding(Measure.gap),
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp))
            Source(shown)
        }
        FolioGroup {
            item { FolioRow(title = stringResource(R.string.nf_s_dir1), icon = Icons.Filled.Folder) }
            item {
                FolioRow(
                    title = stringResource(R.string.nf_s_file),
                    detail = stringResource(R.string.nf_s_read),
                    icon = Icons.Filled.Description,
                )
            }
            item {
                FolioRow(
                    title = stringResource(R.string.nf_s_notes),
                    icon = Icons.Filled.Description,
                    modifier = Modifier.graphicsLayer {
                        val p = c.phase(1500)
                        alpha = 1f - p
                        translationX = p * 12.dp.toPx()
                    },
                )
            }
        }
        Row(
            Modifier.appear(c, 900),
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Source(stringResource(R.string.nf_s_result), bold = true)
        }
        Row(
            Modifier.appear(c, 1500),
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.nf_s_trash), style = MaterialTheme.typography.labelLarge)
            if (c.reached(1500)) RollingFigure("1", LedgerType.source, rollInFrom = "0") else Source("0")
        }
    }
}

// 4 -------------------------------------------------------------------------------------------------------------

/** A misspelt account with a wavy underline, the suggestion that fixes it, and the line made clean. */
@Composable
private fun EditorHero(c: () -> Float) {
    val error = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Source(stringResource(R.string.nf_s_ed_l1))
        Source(stringResource(R.string.nf_s_ed_l2))
        Row {
            Source(stringResource(R.string.nf_s_ed_pre))
            val fixed = c.reached(1500)
            Box {
                AnimatedContent(fixed, label = "word") { done ->
                    Source(stringResource(if (done) R.string.nf_s_ed_good else R.string.nf_s_ed_bad))
                }
                Box(
                    Modifier.matchParentSize().drawWithContent {
                        val shown = c.phase(320, 640) * (1f - c.phase(1500))
                        val step = 4.dp.toPx()
                        val y = size.height - 1.dp.toPx()
                        val wave = Path().apply {
                            moveTo(0f, y)
                            var x = 0f
                            var up = true
                            while (x < size.width * shown) {
                                x += step
                                lineTo(x, if (up) y - step / 2 else y)
                                up = !up
                            }
                        }
                        if (shown > 0f) drawPath(wave, error, style = Stroke(width = 1.dp.toPx()))
                    },
                )
            }
            Source(stringResource(R.string.nf_s_ed_post))
        }
        Surface(
            shape = BeanbookShape.control,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 2.dp,
            modifier = Modifier.padding(top = Measure.gap).graphicsLayer {
                val p = c.phase(960) * (1f - c.phase(1500))
                alpha = p
                scaleX = 0.92f + 0.08f * p
                scaleY = 0.92f + 0.08f * p
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            },
        ) {
            Source(
                stringResource(R.string.nf_s_suggest),
                Modifier.padding(horizontal = Measure.gap, vertical = Measure.snug),
                bold = true,
            )
        }
    }
}

// 5 -------------------------------------------------------------------------------------------------------------

/** A reminder arriving, the entry due on Home, and the entry it opens. */
@Composable
private fun RemindersHero(c: () -> Float) {
    val rule = BeancountTheme.ledger.rule
    Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        Card(Modifier.rise(c, 320, 24.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Measure.snug),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.reminder_notice_one, stringResource(R.string.nf_s_rent)))
            }
        }
        Card(Modifier.rise(c, 900)) {
            Text(
                stringResource(R.string.due_heading),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(stringResource(R.string.nf_s_rent), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.nf_s_every), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(Measure.snug)) {
                Button(
                    onClick = {},
                    modifier = Modifier.graphicsLayer {
                        val p = c.phase(1500, Motion.QUICK_MS * 2)
                        val s = 1f - 0.04f * (1f - kotlin.math.abs(2f * p - 1f))
                        scaleX = s
                        scaleY = s
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.due_enter)) }
                TonalButton(
                    onClick = {},
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.due_mark_done)) }
            }
        }
        Column(Modifier.rise(c, 1700).totalRule(rule) { c.phase(2120, 640) }) {
            Source(stringResource(R.string.nf_s_rent_head))
            Row {
                Source(stringResource(R.string.nf_s_rent_acct))
                if (c.reached(1700)) {
                    RollingFigure(
                        stringResource(R.string.nf_s_rent_amount),
                        LedgerType.source,
                        rollInFrom = stringResource(R.string.nf_s_rent_zero),
                    )
                }
            }
        }
    }
}

// 6 -------------------------------------------------------------------------------------------------------------

/** A journal narrowed by a period and a payee, its total following. */
@Composable
private fun FiltersHero(c: () -> Float) {
    val rule = BeancountTheme.ledger.rule
    Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Measure.snug)) {
            FilterChip(c.reached(320), onClick = {}, label = { Text(stringResource(R.string.nf_s_period)) })
            FilterChip(c.reached(760), onClick = {}, label = { Text(stringResource(R.string.nf_s_payeef)) })
        }
        JournalRow(R.string.nf_s_row_a, R.string.nf_s_amt_a)
        AnimatedVisibility(
            visible = !c.reached(1000),
            exit = shrinkVertically(MotionRole.local()) + fadeOut(MotionRole.fade()),
        ) { JournalRow(R.string.nf_s_row_b, R.string.nf_s_amt_b) }
        JournalRow(R.string.nf_s_row_c, R.string.nf_s_amt_c)
        Box(Modifier.totalRule(rule) { c.phase(1720, 640) }) {
            RollingFigure(
                stringResource(if (c.reached(1300)) R.string.nf_s_total_to else R.string.nf_s_total_from),
                MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
private fun JournalRow(payee: Int, amount: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(payee))
        Source(stringResource(amount))
    }
}

// 7 -------------------------------------------------------------------------------------------------------------

@Composable
private fun PagePicture(modifier: Modifier = Modifier, corners: () -> Float = { 0f }) {
    val corner = MaterialTheme.colorScheme.primary
    Column(
        modifier.size(width = 120.dp, height = 156.dp)
            .background(folioContainer(), RoundedCornerShape(4.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            .drawBehind {
                val a = corners()
                val len = 14.dp.toPx()
                val w = 3.dp.toPx()
                listOf(
                    Offset(0f, 0f) to (1f to 1f),
                    Offset(size.width, 0f) to (-1f to 1f),
                    Offset(0f, size.height) to (1f to -1f),
                    Offset(size.width, size.height) to (-1f to -1f),
                ).forEach { (o, d) ->
                    drawRect(corner, Offset(minOf(o.x, o.x + d.first * len), o.y - w / 2), Size(len, w), alpha = a)
                    drawRect(corner, Offset(o.x - w / 2, minOf(o.y, o.y + d.second * len)), Size(w, len), alpha = a)
                }
            }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(6) { Box(Modifier.fillMaxWidth(if (it == 5) 0.5f else 1f).height(3.dp).background(Color.Gray)) }
    }
}

/** A photo taken at an angle, its corners marked, turned straight, and the way it is drawn chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanHero(c: () -> Float) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Measure.section),
    ) {
        Box(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, BeanbookShape.control)
                .padding(vertical = Measure.section),
            contentAlignment = Alignment.Center,
        ) {
            PagePicture(
                Modifier.graphicsLayer {
                    val p = c.phase(700, 560)
                    rotationZ = -9f * (1f - p)
                    val s = 0.92f + 0.08f * p
                    scaleX = s
                    scaleY = s
                },
                corners = { c.phase(320) },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Measure.snug), modifier = Modifier.appear(c, 1400)) {
            val document = c.reached(1700)
            FilterChip(!document, onClick = {}, label = { Text(stringResource(R.string.nf_s_style_colour)) })
            FilterChip(document, onClick = {}, label = { Text(stringResource(R.string.nf_s_style_document)) })
            FilterChip(false, onClick = {}, label = { Text(stringResource(R.string.nf_s_style_grey)) })
        }
    }
}

// 8 -------------------------------------------------------------------------------------------------------------

/** A check schedule chosen, a switch turned on, and a package moving to its new version. */
@Composable
private fun PluginsHero(c: () -> Float) {
    Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        FolioGroup {
            item {
                FolioRow(
                    title = stringResource(R.string.nf_s_pkg),
                    trailing = {
                        RollingFigure(
                            stringResource(if (c.reached(1300)) R.string.nf_s_v_new else R.string.nf_s_v_old),
                            LedgerType.source,
                        )
                    },
                )
            }
            item {
                FolioRow(
                    title = stringResource(R.string.nf_s_interval),
                    trailing = {
                        AnimatedContent(c.reached(320), label = "interval") { on ->
                            Source(stringResource(if (on) R.string.nf_s_weekly else R.string.nf_s_never))
                        }
                    },
                )
            }
            item {
                FolioRow(
                    title = stringResource(R.string.nf_s_auto),
                    trailing = { Switch(checked = c.reached(800), onCheckedChange = null) },
                )
            }
        }
    }
}

// The page ------------------------------------------------------------------------------------------------------

internal val NEW_1_1_FEATURES = listOf(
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
        title = R.string.nf_texts_title,
        hook = R.string.nf_texts_hook,
        alt = R.string.nf_texts_alt,
        steps = listOf(R.string.nf_texts_s1, R.string.nf_texts_s2, R.string.nf_texts_s3),
        note = R.string.nf_texts_note,
        open = "MORE:ENTRY_FILES",
        expertOnly = true,
        stepAt = listOf(320, 1000, 1800),
        totalMs = 2300,
        specimen = { TextsHero(it) },
    ),
    Feature(
        title = R.string.nf_files_title,
        hook = R.string.nf_files_hook,
        alt = R.string.nf_files_alt,
        steps = listOf(R.string.nf_files_s1, R.string.nf_files_s2, R.string.nf_files_s3),
        note = R.string.nf_files_note,
        open = "MORE:FILES",
        stepAt = listOf(320, 900, 1500),
        totalMs = 2100,
        specimen = { FilesHero(it) },
    ),
    Feature(
        title = R.string.nf_editor_title,
        hook = R.string.nf_editor_hook,
        alt = R.string.nf_editor_alt,
        steps = listOf(R.string.nf_editor_s1, R.string.nf_editor_s2, R.string.nf_editor_s3),
        note = R.string.nf_editor_note,
        open = "MORE:FILES",
        stepAt = listOf(320, 960, 1500),
        totalMs = 2200,
        stillMs = 1100,
        specimen = { EditorHero(it) },
    ),
    Feature(
        title = R.string.nf_reminders_title,
        hook = R.string.nf_reminders_hook,
        alt = R.string.nf_reminders_alt,
        steps = listOf(R.string.nf_reminders_s1, R.string.nf_reminders_s2, R.string.nf_reminders_s3),
        note = R.string.nf_reminders_note,
        open = "MORE:ENTRY_FILES",
        stepAt = listOf(320, 900, 1500),
        totalMs = 2760,
        specimen = { RemindersHero(it) },
    ),
    Feature(
        title = R.string.nf_filters_title,
        hook = R.string.nf_filters_hook,
        alt = R.string.nf_filters_alt,
        steps = listOf(R.string.nf_filters_s1, R.string.nf_filters_s2),
        note = R.string.nf_filters_note,
        open = "JOURNAL",
        stepAt = listOf(320, 760),
        totalMs = 2360,
        specimen = { FiltersHero(it) },
    ),
    Feature(
        title = R.string.nf_scan_title,
        hook = R.string.nf_scan_hook,
        alt = R.string.nf_scan_alt,
        steps = listOf(R.string.nf_scan_s1, R.string.nf_scan_s2, R.string.nf_scan_s3),
        note = R.string.nf_scan_note,
        open = "MORE:DOCUMENTS",
        stepAt = listOf(320, 700, 1700),
        totalMs = 2100,
        specimen = { ScanHero(it) },
    ),
    Feature(
        title = R.string.nf_plugins_title,
        hook = R.string.nf_plugins_hook,
        alt = R.string.nf_plugins_alt,
        steps = listOf(R.string.nf_plugins_s1, R.string.nf_plugins_s2, R.string.nf_plugins_s3),
        note = R.string.nf_plugins_note,
        open = "MORE:PLUGINS",
        expertOnly = true,
        stepAt = listOf(320, 800, 1300),
        totalMs = 1900,
        specimen = { PluginsHero(it) },
    ),
)
