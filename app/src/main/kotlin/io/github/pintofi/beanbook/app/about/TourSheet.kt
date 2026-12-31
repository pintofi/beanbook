package io.github.pintofi.beanbook.app.about

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.MoreSection
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.Surface
import io.github.pintofi.beanbook.app.clearFocusOnBlankTap
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.iconFor
import io.github.pintofi.beanbook.app.ui.TonalButton
import io.github.pintofi.beanbook.app.ui.rememberFullSheetState
import io.github.pintofi.beanbook.app.ui.theme.BeanbookShape
import io.github.pintofi.beanbook.app.ui.theme.LocalMotionEnabled
import io.github.pintofi.beanbook.app.ui.theme.Measure

/** One thing a tour page explains: its icon, its name as the app shows it, and what it is for. */
private class TourRow(val icon: ImageVector, val title: String, @StringRes val body: Int)

/** The pages, in the order the tour shows them. */
internal enum class TourPage(@StringRes val heading: Int) {
    MAIN(R.string.tour_h_main),
    ADD(R.string.tour_h_add),
    LEDGER(R.string.tour_h_ledger),
    SAFE(R.string.tour_h_safe),
    ELSEWHERE(R.string.tour_h_elsewhere),
    ADD_TO(R.string.tour_h_add_to),
    APP(R.string.tour_h_app),
    END(R.string.tour_h_end),
}

private fun more(section: MoreSection, @StringRes body: Int) = TourRow(iconFor(section), section.label, body)

private fun surface(surface: Surface, @StringRes body: Int) = TourRow(surface.icon, surface.label, body)

private fun rows(page: TourPage, expert: Boolean): List<TourRow> = when (page) {
    TourPage.MAIN -> listOf(
        surface(Surface.HOME, R.string.tour_home),
        surface(Surface.JOURNAL, R.string.tour_journal),
        surface(Surface.BALANCES, R.string.tour_balances),
        surface(Surface.REPORTS, R.string.tour_reports),
    )
    TourPage.ADD -> listOf(TourRow(Icons.Filled.Add, "", R.string.tour_add))
    TourPage.LEDGER -> listOf(
        more(MoreSection.PROJECTS, R.string.tour_ledgers),
        more(MoreSection.ACCOUNTS, R.string.tour_accounts),
        more(MoreSection.ENTRY_FILES, R.string.tour_entry_files),
        more(MoreSection.FILES, R.string.tour_files),
        more(MoreSection.DOCUMENTS, R.string.tour_documents),
    )
    TourPage.SAFE -> listOf(
        more(MoreSection.BACKUP, R.string.tour_backup),
        more(MoreSection.MIRROR, R.string.tour_mirror),
    )
    TourPage.ELSEWHERE -> listOf(
        more(MoreSection.REMOTE, R.string.tour_remote),
        more(MoreSection.SHARING, R.string.tour_sharing),
    )
    TourPage.ADD_TO -> listOf(
        more(MoreSection.PLUGINS, if (expert) R.string.tour_plugins_expert else R.string.tour_plugins_play),
        more(MoreSection.SCRIPTS, R.string.tour_scripts),
    )
    TourPage.APP -> listOf(
        more(MoreSection.APPEARANCE, R.string.tour_appearance),
        more(MoreSection.DIAGNOSTICS, R.string.tour_diagnostics),
        TourRow(Icons.AutoMirrored.Filled.HelpOutline, "Help", R.string.tour_help),
    )
    TourPage.END -> listOf(TourRow(Icons.Filled.MoreHoriz, "", R.string.tour_end))
}

/** What one page says, with no sheet around it, so a test or a picture can show it as it is. */
@Composable
internal fun TourPageContent(
    page: TourPage,
    modifier: Modifier = Modifier,
    expert: Boolean = EditionFacts.NAME == "Expert",
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        Text(
            stringResource(page.heading),
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        rows(page, expert).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Measure.snug), verticalAlignment = Alignment.Top) {
                Icon(
                    row.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp).size(24.dp),
                )
                Column {
                    if (row.title.isNotEmpty()) {
                        Text(row.title, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        stringResource(row.body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * The tour, in a sheet from the bottom like What's new: one page at a time, Skip on every page, Back and Next
 * below the text, which scrolls so the buttons stay in reach at any text size. System Back, a tap outside and a
 * swipe down all skip it, through [onClose]; paging back is its own button.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TourSheet(onClose: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val pages = TourPage.entries
    val last = index == pages.lastIndex
    val animate = LocalMotionEnabled.current
    val title = stringResource(R.string.tour_title)
    ModalBottomSheet(
        modifier = Modifier.clearFocusOnBlankTap(),
        onDismissRequest = onClose,
        sheetState = rememberFullSheetState(),
        shape = BeanbookShape.sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = Measure.gutter)
                .padding(bottom = Measure.section)
                .semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(Measure.snug),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        if (animate) {
                            fadeIn() togetherWith fadeOut()
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "tour page",
                ) { shown -> TourPageContent(pages[shown]) }
            }
            Text(
                stringResource(R.string.tour_progress, index + 1, pages.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val skipDescription = stringResource(R.string.tour_skip_describe)
            FlowRow(
                modifier = Modifier.padding(top = Measure.tight),
                horizontalArrangement = Arrangement.spacedBy(Measure.snug),
                verticalArrangement = Arrangement.spacedBy(Measure.snug),
            ) {
                // Done says it on the last page.
                if (!last) {
                    TonalButton(
                        onClick = onClose,
                        modifier = Modifier.semantics { contentDescription = skipDescription },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.tour_skip)) }
                }
                if (index > 0) {
                    TonalButton(
                        onClick = { index-- },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.tour_previous)) }
                }
                Button(onClick = { if (last) onClose() else index++ }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(if (last) R.string.done else R.string.tour_next))
                }
            }
        }
    }
}

/**
 * Shows the tour once, when setting up a ledger has made it due, and says whether it is showing so the page can
 * leave What's new for the next time Home is composed. Closing it any way marks it seen.
 */
@Composable
internal fun TourHost(): Boolean {
    val context = LocalContext.current
    val app = context.applicationContext as? BeancountApplication ?: return false
    var open by remember { mutableStateOf(runCatching { app.tourRecord.isDue() }.getOrDefault(false)) }
    var shown by remember { mutableStateOf(false) }
    if (open) {
        shown = true
        TourSheet(onClose = {
            orLog("record that the tour was shown") { app.tourRecord.markSeen() }
            open = false
            // The notification question was held back while the tour was due.
            (context as? io.github.pintofi.beanbook.app.MainActivity)?.askForNotifications()
        })
    }
    return open || shown
}
