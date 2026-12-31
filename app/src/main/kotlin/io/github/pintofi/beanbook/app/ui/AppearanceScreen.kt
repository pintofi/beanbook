package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.ui.theme.LocalComfort
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.theme.AccentPalette
import io.github.pintofi.beanbook.app.ui.theme.BeancountTheme
import io.github.pintofi.beanbook.app.ui.theme.ChangeMarks
import io.github.pintofi.beanbook.app.ui.theme.DarkColours
import io.github.pintofi.beanbook.app.ui.theme.LedgerType
import io.github.pintofi.beanbook.app.ui.theme.LightColours
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.MotionRole
import io.github.pintofi.beanbook.app.ui.theme.ProjectColour
import io.github.pintofi.beanbook.app.ui.theme.ThemeChoice
import io.github.pintofi.beanbook.app.ui.theme.motionSpec
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred

/**
 * How the app looks.
 *
 * Small on purpose. Every option here is one someone might genuinely need — dark mode for
 * reading at night, dynamic colour off when a wallpaper produces a palette that fights a
 * table of numbers — and none of it touches a ledger.
 *
 * The four themes are chosen from swatches -- a small page of each, paper, ink and rule -- so a
 * person sees what they are choosing rather than reading four words.
 */
@Composable
fun AppearanceScreen(
    choice: ThemeChoice,
    dynamicColour: Boolean,
    dynamicColourSupported: Boolean,
    onChoice: (ThemeChoice) -> Unit,
    onDynamicColour: (Boolean) -> Unit,
    hideWidgetAmounts: Boolean,
    onHideWidgetAmounts: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
    FolioPage(modifier = Modifier.readableMeasureCentred()) {
        // A preview, because a colour choice you cannot see the effect of is a colour choice
        // people make once and never revisit.
        FolioHeading("Preview")
        AppearancePreview()
        FolioNote(
            stringResource(R.string.appearance_figures_note),
        )

        FolioHeading("Theme")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Measure.snug),
        ) {
            ThemeChoice.entries.forEach { option ->
                ThemeSwatch(
                    option = option,
                    selected = choice == option,
                    onClick = { onChoice(option) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // One place for colour, for the open project: dynamic colour, or a palette when it is off.
        val projectName = LocalAppearanceControls.current?.projectTitle
        FolioHeading(if (projectName != null) "Colour for $projectName" else "Colour")
        FolioGroup {
            item {
                Column {
                    if (dynamicColourSupported) {
                        FolioSwitchRow(
                            title = stringResource(R.string.dynamic_colour),
                            detail = "Take this ledger's colours from your wallpaper.",
                            checked = dynamicColour,
                            onCheckedChange = onDynamicColour,
                            icon = Icons.Outlined.Palette,
                            describe = "Dynamic colour. Take this ledger's colours from your wallpaper",
                        )
                    } else {
                        FolioRow(
                            title = stringResource(R.string.dynamic_colour),
                            detail = "Dynamic colour needs Android 12 or newer. Choose an accent below.",
                            icon = Icons.Outlined.Palette,
                        )
                    }
                    Unfold(visible = !dynamicColour || !dynamicColourSupported) { PaletteChoices() }
                }
            }
        }
        FolioNote(
            stringResource(R.string.appearance_ledger_colour),
        )

        ReadingSection()

        FolioHeading("Widgets")
        FolioGroup {
            item {
                FolioSwitchRow(
                    title = stringResource(R.string.hide_amounts_in_widgets),
                    detail = stringResource(R.string.widgets_hide_detail),
                    checked = hideWidgetAmounts,
                    onCheckedChange = onHideWidgetAmounts,
                    icon = Icons.Outlined.VisibilityOff,
                    describe = "Hide amounts in widgets",
                )
            }
        }
    }
    }
}

/** What the accent pickers read and change, handed down once rather than through every screen. */
class AppearanceControls(
    val settings: io.github.pintofi.beanbook.app.ui.theme.ThemeSettings,
    val projectId: String?,
    val projectTitle: String?,
    val onChanged: () -> Unit,
)

val LocalAppearanceControls = androidx.compose.runtime.staticCompositionLocalOf<AppearanceControls?> { null }

/**
 * The palette choices for the open project, shown under the dynamic colour switch only while dynamic colour is off:
 * with it on the wallpaper sets the accent and a palette would have no effect.
 */
@Composable
private fun PaletteChoices() {
    val controls = LocalAppearanceControls.current ?: return
    val projectId = controls.projectId ?: return
    val colours by controls.settings.projectColours.collectAsStateWithLifecycle()
    val selected = (colours[projectId] ?: controls.settings.colourOf(projectId)) as? ProjectColour.Palette
    FolioBody {
        Text(
            "Accent for ${controls.projectTitle ?: "this ledger"}",
            style = MaterialTheme.typography.titleSmall,
        )
        AccentChoices(selected = selected?.palette) {
            controls.settings.setProjectColour(projectId, ProjectColour.Palette(it))
            controls.onChanged()
        }
    }
}

/** Contrast, figure size, row density, motion, and how a change from the last period is marked. */
@Composable
private fun ReadingSection() {
    val controls = LocalAppearanceControls.current ?: return
    val comfort by controls.settings.comfort.collectAsStateWithLifecycle()
    fun change(next: io.github.pintofi.beanbook.app.ui.theme.Comfort) {
        controls.settings.setComfort(next)
        controls.onChanged()
    }
    FolioHeading("Reading")
    FolioGroup {
        item {
            FolioSwitchRow(
                title = stringResource(R.string.higher_contrast),
                detail = "Stronger text and rules than the app's own.",
                checked = comfort.highContrast,
                onCheckedChange = { change(comfort.copy(highContrast = it)) },
                icon = Icons.Outlined.Contrast,
                describe = "Higher contrast",
            )
        }
        item {
            FolioSwitchRow(
                title = stringResource(R.string.larger_figures),
                detail = "Amounts a size larger than the system text size gives them.",
                checked = comfort.largeFigures,
                onCheckedChange = { change(comfort.copy(largeFigures = it)) },
                icon = Icons.Outlined.FormatSize,
                describe = "Larger figures",
            )
        }
        item {
            FolioSwitchRow(
                title = stringResource(R.string.compact_rows),
                detail = stringResource(R.string.compact_rows_detail),
                checked = comfort.compactRows,
                onCheckedChange = { change(comfort.copy(compactRows = it)) },
                icon = Icons.AutoMirrored.Outlined.ViewList,
                describe = "Compact rows",
            )
        }
        item {
            FolioSwitchRow(
                title = stringResource(R.string.reduce_motion),
                detail = "No animation in the app, whatever the system's animation setting is.",
                checked = comfort.reduceMotion,
                onCheckedChange = { change(comfort.copy(reduceMotion = it)) },
                icon = Icons.Outlined.MotionPhotosOff,
                describe = "Reduce motion",
            )
        }
        item {
            FolioBody {
                Text(stringResource(R.string.marking_changes), style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Measure.snug),
                    modifier = Modifier.selectableGroup(),
                ) {
                    ChangeMarks.entries.forEach { marks ->
                        FilterChip(
                            selected = comfort.changeMarks == marks,
                            onClick = { change(comfort.copy(changeMarks = marks)) },
                            label = { Text(marks.label) },
                            modifier = Modifier.semantics { contentDescription = "Marking changes: ${marks.label}" },
                        )
                    }
                }
                Text(
                    comfort.changeMarks.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A row of accent swatches. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccentChoices(selected: AccentPalette?, onSelect: (AccentPalette) -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Measure.snug),
        verticalArrangement = Arrangement.spacedBy(Measure.snug),
        modifier = Modifier.selectableGroup(),
    ) {
        AccentPalette.entries.forEach { palette ->
            val picked = selected == palette
            Column(
                modifier = Modifier
                    .selectable(selected = picked, onClick = { onSelect(palette) }, role = Role.RadioButton)
                    .semantics { contentDescription = "Accent: ${palette.label}" }
                    .heightIn(min = 48.dp)
                    .widthIn(min = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Surface(
                    shape = if (picked) MaterialShapes.Cookie9Sided.toShape() else CircleShape,
                    color = palette.swatch(dark),
                    border = BorderStroke(
                        if (picked) 3.dp else 1.dp,
                        if (picked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.size(48.dp),
                ) {
                    // The mark grows in and shrinks away, so picking reads as a movement, not a swap.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = picked,
                        enter = androidx.compose.animation.scaleIn(motionSpec { MotionRole.press() }),
                        exit = androidx.compose.animation.scaleOut(motionSpec { MotionRole.press() }),
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (dark) Color.Black else Color.White,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                Text(palette.label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/**
 * One theme as a small page: its paper, a rule down the margin, two lines of ink and a figure.
 * Drawn from the app's own fixed palettes, so the swatch is the theme even while another is on.
 */
@Composable
private fun ThemeSwatch(
    option: ThemeChoice,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val light = LightColours
    val dark = DarkColours
    // The chosen tile changes shape as well as border: rounder, with its mark below.
    val corner by animateDpAsState(
        if (selected) 24.dp else 8.dp,
        motionSpec { MotionRole.press() },
        label = "theme tile",
    )
    Column(
        modifier = modifier
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = "Theme: ${option.label}" }
            .heightIn(min = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Measure.tight),
    ) {
        Surface(
            shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
            border = BorderStroke(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(SWATCH_ASPECT),
        ) {
            Canvas(Modifier.fillMaxWidth()) {
                when (option) {
                    ThemeChoice.LIGHT -> page(light.background, light.onSurface, light.primary)
                    ThemeChoice.DARK -> page(dark.background, dark.onSurface, dark.primary)
                    ThemeChoice.BLACK -> page(Color.Black, dark.onSurface, dark.primary)
                    ThemeChoice.SYSTEM -> {
                        page(light.background, light.onSurface, light.primary)
                        val half = Path().apply {
                            moveTo(size.width, 0f)
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        clipPath(half) { page(dark.background, dark.onSurface, dark.primary) }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 4.dp).size(16.dp),
                )
            }
            Text(
                if (option == ThemeChoice.SYSTEM) "System" else option.label,
                style = if (selected) {
                    MaterialTheme.typography.labelLargeEmphasized
                } else {
                    MaterialTheme.typography.labelLarge
                },
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A page in miniature: paper, the margin rule, two lines of words and a figure at the end. */
private fun DrawScope.page(paper: Color, ink: Color, rule: Color) {
    drawRect(paper)
    val margin = size.width * 0.18f
    drawRect(rule, Offset(margin, size.height * 0.14f), Size(size.width * 0.03f, size.height * 0.72f))
    val left = margin + size.width * 0.1f
    val bar = size.height * 0.07f
    listOf(0.24f to 0.5f, 0.46f to 0.32f, 0.68f to 0.42f).forEachIndexed { index, (top, width) ->
        drawRect(
            ink.copy(alpha = if (index == 0) 0.9f else 0.45f),
            Offset(left, size.height * top),
            Size(size.width * width, bar),
        )
    }
    drawRect(ink, Offset(size.width * 0.66f, size.height * 0.68f), Size(size.width * 0.22f, bar))
}

/** The swatch's shape: a little taller than wide, like a page. */
private const val SWATCH_ASPECT = 0.82f

/**
 * A small page that answers to every choice below: the card takes the accent, the rows their spacing and figure
 * size, and the two changes are marked the way chosen.
 */
@Composable
private fun AppearancePreview() {
    val marks = LocalComfort.current.changeMarks
    val coloured = marks != ChangeMarks.OFF
    val ink = MaterialTheme.colorScheme.onSurface
    FolioGroup {
        item {
            FolioBody {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(Measure.indent)) {
                        MoneyText(
                            "1,234.00",
                            style = LedgerType.figure,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(stringResource(R.string.net_worth), style = MaterialTheme.typography.labelMedium)
                    }
                }
                // Both sides of one entry in ink: the minus sign says which way the money went.
                AmountRow("Expenses:Food:Groceries", "262.00", Color.Unspecified)
                AmountRow("Assets:Bank:Checking", "-262.00", Color.Unspecified)
                LedgerHairline()
                AmountRow(
                    "More than last month",
                    if (marks == ChangeMarks.CLEAR) "\u25B2 +40.00" else "+40.00",
                    if (coloured) BeancountTheme.ledger.positive else ink,
                )
                AmountRow(
                    "Less than last month",
                    if (marks == ChangeMarks.CLEAR) "\u25BC -15.00" else "-15.00",
                    if (coloured) BeancountTheme.ledger.negative else ink,
                )
            }
        }
    }
}

@Composable
private fun AmountRow(account: String, amount: String, colour: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Measure.rowPadding / 2),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            breakableAccount(account),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        // The same composable the journal draws with, so this preview cannot drift from what
        // it claims to preview.
        MoneyText(amount, style = LedgerType.row, color = colour)
    }
}
