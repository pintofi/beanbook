package io.github.pintofi.beanbook.app.about

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.FolioGroup
import io.github.pintofi.beanbook.app.ui.FolioRow
import io.github.pintofi.beanbook.app.ui.RollingFigure
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.Measure

/*
 * The pictures of the 1.1 page. Each draws the feature with the app's own components and invented values, so it
 * follows the theme, the language and the text size, and none of it is a real ledger. Replaced with the page at
 * the next x.y.0.
 */

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(Measure.gutter), verticalArrangement = Arrangement.spacedBy(Measure.snug)) {
        content()
    }
}

/** A bank message a layout read, waiting under Ready to add; the amount rolls in when the page arrives. */
@Composable
private fun LayoutSpecimen() = Card {
    Text(
        stringResource(R.string.captured_heading),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    RollingFigure(
        stringResource(R.string.nf_s_amount),
        MaterialTheme.typography.headlineMedium,
        rollInFrom = stringResource(R.string.nf_s_zero),
    )
    Text(stringResource(R.string.nf_s_payee), style = MaterialTheme.typography.bodyLarge)
    Text(
        stringResource(R.string.nf_s_date),
        style = LedgerType.source,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TextsSpecimen() = Card {
    FolioGroup {
        item {
            FolioRow(
                title = stringResource(R.string.nf_s_texts),
                trailing = { Switch(checked = true, onCheckedChange = null) },
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Measure.snug)) {
        listOf(R.string.nf_s_sender1, R.string.nf_s_sender2).forEach { sender ->
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    stringResource(sender),
                    style = LedgerType.source,
                    modifier = Modifier.padding(horizontal = Measure.snug, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun FilesSpecimen() = Card {
    FolioGroup {
        item { FolioRow(title = stringResource(R.string.nf_s_dir1), icon = Icons.Filled.Folder) }
        item {
            FolioRow(
                title = stringResource(R.string.nf_s_file),
                detail = stringResource(R.string.nf_s_read),
                icon = Icons.Filled.Description,
            )
        }
        item { FolioRow(title = stringResource(R.string.nf_s_dir2), icon = Icons.Filled.Folder) }
    }
}

/** A line Beancount cannot read, with a wavy underline, and the account the editor suggests. */
@Composable
private fun EditorSpecimen() = Card {
    val error = MaterialTheme.colorScheme.error
    Text(stringResource(R.string.nf_s_line1), style = LedgerType.source)
    Text(
        stringResource(R.string.nf_s_line2),
        style = LedgerType.source,
        modifier = Modifier.drawBehind {
            val y = size.height - 1.dp.toPx()
            val step = 4.dp.toPx()
            val wave = Path().apply {
                moveTo(0f, y)
                var x = 0f
                var up = true
                while (x < size.width) {
                    x += step
                    lineTo(x, if (up) y - step / 2 else y)
                    up = !up
                }
            }
            drawPath(wave, error, style = Stroke(width = 1.dp.toPx()))
        },
    )
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text(
            stringResource(R.string.nf_s_suggest),
            style = LedgerType.source,
            modifier = Modifier.padding(horizontal = Measure.snug, vertical = 4.dp),
        )
    }
}

@Composable
private fun RemindersSpecimen() = Card {
    FolioGroup {
        item {
            FolioRow(
                title = stringResource(R.string.nf_s_rent),
                detail = stringResource(R.string.nf_s_due),
                icon = Icons.Filled.Notifications,
                trailing = { Button(onClick = {}) { Text(stringResource(R.string.captured_add)) } },
            )
        }
    }
}

@Composable
private fun FiltersSpecimen() = Card {
    Row(horizontalArrangement = Arrangement.spacedBy(Measure.snug)) {
        FilterChip(selected = true, onClick = {}, label = { Text(stringResource(R.string.nf_s_period)) })
        FilterChip(selected = true, onClick = {}, label = { Text(stringResource(R.string.nf_s_payeef)) })
    }
}

@Composable
private fun PagePicture(modifier: Modifier = Modifier) {
    Column(
        modifier.size(width = 72.dp, height = 96.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(5) {
            Box(Modifier.fillMaxWidth(if (it == 4) 0.5f else 1f).height(3.dp).drawBehind {
                drawRect(androidx.compose.ui.graphics.Color.Gray)
            })
        }
    }
}

/** A photo taken at an angle, and the same page cropped straight. */
@Composable
private fun ScanSpecimen() = Card {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Measure.gutter, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PagePicture(Modifier.graphicsLayer { rotationZ = -7f })
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        PagePicture()
    }
}

@Composable
private fun PluginsSpecimen() = Card {
    FolioGroup {
        item { FolioRow(title = stringResource(R.string.nf_s_pkg), detail = stringResource(R.string.nf_s_upd)) }
        item {
            FolioRow(
                title = stringResource(R.string.nf_s_auto),
                trailing = { Switch(checked = true, onCheckedChange = null) },
            )
        }
    }
}

internal val NEW_1_1_FEATURES = listOf(
    Feature(
        title = R.string.nf_layout_title,
        body = R.string.nf_layout_body,
        alt = R.string.nf_layout_alt,
        open = "MORE:ENTRY_FILES",
        specimen = { LayoutSpecimen() },
    ),
    Feature(
        title = R.string.nf_texts_title,
        body = R.string.nf_texts_body,
        alt = R.string.nf_texts_alt,
        open = "MORE:ENTRY_FILES", expertOnly = true,
        specimen = { TextsSpecimen() },
    ),
    Feature(
        title = R.string.nf_files_title,
        body = R.string.nf_files_body,
        alt = R.string.nf_files_alt,
        open = "MORE:FILES",
        specimen = { FilesSpecimen() },
    ),
    Feature(
        title = R.string.nf_editor_title,
        body = R.string.nf_editor_body,
        alt = R.string.nf_editor_alt,
        open = "MORE:FILES",
        specimen = { EditorSpecimen() },
    ),
    Feature(
        title = R.string.nf_reminders_title,
        body = R.string.nf_reminders_body,
        alt = R.string.nf_reminders_alt,
        open = "MORE:ENTRY_FILES",
        specimen = { RemindersSpecimen() },
    ),
    Feature(
        title = R.string.nf_filters_title,
        body = R.string.nf_filters_body,
        alt = R.string.nf_filters_alt,
        open = "JOURNAL",
        specimen = { FiltersSpecimen() },
    ),
    Feature(
        title = R.string.nf_scan_title,
        body = R.string.nf_scan_body,
        alt = R.string.nf_scan_alt,
        open = null,
        specimen = { ScanSpecimen() },
    ),
    Feature(
        title = R.string.nf_plugins_title,
        body = R.string.nf_plugins_body,
        alt = R.string.nf_plugins_alt,
        open = "MORE:PLUGINS", expertOnly = true,
        specimen = { PluginsSpecimen() },
    ),
)
