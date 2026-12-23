package io.github.pintofi.beanbook.app.ui.onboarding

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.ui.Highlight
import io.github.pintofi.beanbook.app.ui.LedgerHairline
import io.github.pintofi.beanbook.app.ui.RuledColumn
import io.github.pintofi.beanbook.app.ui.theme.Measure
import io.github.pintofi.beanbook.app.ui.theme.readableMeasureCentred

/** The three pages on double-entry and plain-text accounting, before (or apart from) setting a ledger up. */
internal enum class IntroPage { DOUBLE_ENTRY, PLAIN_TEXT, FIRST_LEDGER }

/**
 * One page of the introduction. It sits between the welcome page and the ways to add a ledger, and can be
 * reopened from About.
 *
 * Plain on purpose, like the welcome page: a heading, a few facts hung off the ledger's rule, and one small
 * drawing. Each fact is something the app really does, and none of it is needed to use the app. [onSkip] is
 * shown when the page is part of setup, so a person who already keeps a Beancount ledger is one tap from
 * the ways to add one and never has to read it.
 */
@Composable
internal fun IntroductionPage(
    page: IntroPage,
    primaryLabel: String,
    onPrimary: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    skipLabel: String? = null,
    onSkip: () -> Unit = {},
) {
    BackHandler(onBack = onBack)
    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onPrimary,
                icon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                text = { Text(primaryLabel) },
                // Named on the control itself, as the welcome page's button is: a button whose words are in a
                // child is announced by some screen readers without them.
                modifier = Modifier.semantics { contentDescription = primaryLabel },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .readableMeasureCentred()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.semantics { contentDescription = "Back" },
                    shapes = IconButtonDefaults.shapes(),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                Spacer(Modifier.weight(1f))
                if (skipLabel != null) {
                    OutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier.semantics { contentDescription = skipLabel },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(skipLabel) }
                }
            }
            when (page) {
                IntroPage.DOUBLE_ENTRY -> DoubleEntryContent()
                IntroPage.PLAIN_TEXT -> PlainTextContent()
                IntroPage.FIRST_LEDGER -> FirstLedgerContent()
            }
            Spacer(Modifier.padding(bottom = 56.dp))
        }
    }
}

/** The pages on their own, for About: Next to the end, Done on the last, Back one page or out. */
@Composable
internal fun IntroductionView(onClose: () -> Unit, modifier: Modifier = Modifier) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val pages = IntroPage.entries
    IntroductionPage(
        pages[page],
        if (page == pages.lastIndex) "Done" else "Next",
        onPrimary = { if (page == pages.lastIndex) onClose() else page++ },
        onBack = { if (page == 0) onClose() else page-- },
        modifier = modifier,
    )
}

@Composable
private fun PageHeading(title: String, lead: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Measure.gap)) {
        Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
        Text(lead, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoubleEntryContent() {
    PageHeading(
        title = stringResource(R.string.intro_double_entry_title),
        lead = stringResource(R.string.intro_double_entry_lead),
    )
    WelcomeExample()
    RuledColumn {
        Highlight(
            stringResource(R.string.intro_adds_to_zero),
            stringResource(R.string.intro_adds_to_zero_detail),
        )
        LedgerHairline()
        Highlight(
            stringResource(R.string.intro_beyond_tracking),
            stringResource(R.string.intro_beyond_tracking_detail),
        )
        LedgerHairline()
        Highlight(
            stringResource(R.string.intro_five_kinds),
            stringResource(R.string.intro_five_kinds_detail),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(Measure.gap),
            modifier = Modifier.padding(bottom = Measure.gap),
        ) {
            listOf(
                "Assets" to R.string.intro_kind_assets,
                "Liabilities" to R.string.intro_kind_liabilities,
                "Equity" to R.string.intro_kind_equity,
                "Income" to R.string.intro_kind_income,
                "Expenses" to R.string.intro_kind_expenses,
            ).forEach { (name, meaning) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        name,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    Text(
                        stringResource(meaning),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    ReadMore(stringResource(R.string.intro_read_double_entry), DOUBLE_ENTRY_URL)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlainTextContent() {
    PageHeading(
        title = stringResource(R.string.intro_plain_text_title),
        lead = stringResource(R.string.intro_plain_text_lead),
    )
    IncomeStatementSketch()
    RuledColumn {
        Highlight(
            stringResource(R.string.intro_beancount_and_fava),
            stringResource(R.string.intro_beancount_and_fava_detail),
        )
        LedgerHairline()
        Highlight(
            stringResource(R.string.intro_why_plain_text),
            stringResource(R.string.intro_why_plain_text_detail),
        )
        LedgerHairline()
        Highlight(
            stringResource(R.string.intro_checked),
            stringResource(R.string.intro_checked_detail),
        )
        LedgerHairline()
        Highlight(
            stringResource(R.string.intro_python),
            stringResource(R.string.intro_python_detail),
        )
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Measure.gap),
        verticalArrangement = Arrangement.spacedBy(Measure.gap),
    ) {
        ReadMore(stringResource(R.string.read_more_about_beancount), BEANCOUNT_URL)
        ReadMore(stringResource(R.string.read_more_about_fava), FAVA_URL)
        ReadMore(stringResource(R.string.intro_read_plain_text), PLAIN_TEXT_URL)
    }
}

@Composable
private fun FirstLedgerContent() {
    PageHeading(
        title = stringResource(R.string.intro_first_ledger_title),
        lead = stringResource(R.string.intro_first_ledger_lead),
    )
    RuledColumn {
        Highlight(
            stringResource(R.string.intro_few_files),
            stringResource(R.string.intro_few_files_detail),
        )
        LedgerHairline()
        Highlight(
            stringResource(R.string.intro_everyday_screens),
            stringResource(R.string.intro_everyday_screens_detail),
        )
        LedgerHairline()
        Highlight(
            stringResource(R.string.intro_own_server),
            stringResource(R.string.intro_own_server_detail),
        )
        LedgerHairline()
        Highlight(
            stringResource(R.string.intro_where_files),
            stringResource(R.string.intro_where_files_detail),
        )
    }
}

private const val DOUBLE_ENTRY_URL = "https://beancount.github.io/docs/the_double_entry_counting_method/"
private const val BEANCOUNT_URL = "https://beancount.github.io/docs/"
private const val FAVA_URL = "https://beancount.github.io/fava/"
private const val PLAIN_TEXT_URL = "https://plaintextaccounting.org/"

/** A link to the project's own pages. It opens the browser when tapped and fetches nothing before that. */
@Composable
private fun ReadMore(label: String, url: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    OutlinedButton(
        onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } },
        modifier = Modifier.semantics { contentDescription = label },
        shapes = ButtonDefaults.shapes(),
    ) { Text(label) }
}

/** A drawing of what Reports looks like: two rows, each with a bar. Not the person's figures, and says so. */
@Composable
private fun IncomeStatementSketch() {
    val mono = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
    Column(
        verticalArrangement = Arrangement.spacedBy(Measure.snug),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "An example income statement: income 2,000.00 USD, expenses 1,240.50 USD. " +
                    "Not your figures."
            },
    ) {
        Text(stringResource(R.string.income_statement), style = MaterialTheme.typography.labelLarge)
        val rows = listOf(Triple("Income", "2,000.00 USD", 1f), Triple("Expenses", "1,240.50 USD", 0.62f))
        rows.forEach { (name, amount, share) ->
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(name, style = mono)
                Text(amount, style = mono)
            }
            Box(
                Modifier
                    .fillMaxWidth(share)
                    .height(8.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
            )
        }
        Text(
            "An illustration, not your figures.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
