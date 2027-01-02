package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.Chip
import io.github.pintofi.beanbook.core.domain.DateStyle
import io.github.pintofi.beanbook.core.domain.LayoutBuilder
import io.github.pintofi.beanbook.core.domain.LayoutCheck
import io.github.pintofi.beanbook.core.domain.MarkProblem
import io.github.pintofi.beanbook.core.domain.Marks
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import io.github.pintofi.beanbook.core.domain.NumberStyle
import io.github.pintofi.beanbook.core.domain.Role
import io.github.pintofi.beanbook.core.domain.Why
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val SHOWN = listOf(Role.AMOUNT, Role.PAYEE, Role.DATE)

/** Frames a refused press keeps following its message, which may still be growing. */
private const val REVEAL_FRAMES = 30

@Composable
private fun Modifier.revealedOn(refusals: Int, wanted: Boolean): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(refusals) {
        if (refusals > 0 && wanted) {
            repeat(REVEAL_FRAMES) {
                withFrameNanos { }
                requester.bringIntoView()
            }
        }
    }
    return bringIntoViewRequester(requester)
}

/** An error at the foot of a page, brought into view when a press is refused. */
@Composable
internal fun RevealedError(text: String, refusals: Int) {
    MessageBox(text, Modifier.revealedOn(refusals, wanted = true), kind = NoticeKind.ERROR)
}

/** What is wrong, in words that say what to do about it. */
@Composable
private fun problemText(problem: MarkProblem): String {
    val text = problem.text
    val date = problem.role == Role.DATE
    return when (problem.why) {
        Why.TWO_PLACES -> stringResource(R.string.layout_problem_two_places)
        Why.NOT_READ -> stringResource(
            if (date) R.string.layout_problem_date else R.string.layout_problem_amount, text,
        )
        Why.ZERO -> stringResource(R.string.layout_problem_zero, text)
        Why.NOT_REAL -> stringResource(R.string.layout_problem_date_unreal, text)
        Why.WORDS -> stringResource(R.string.layout_problem_words, text)
        Why.PART -> stringResource(R.string.layout_problem_part, text)
        Why.CHOOSE -> stringResource(if (date) R.string.layout_ask_date else R.string.layout_ask_amount, text)
        Why.STOPS_EARLY -> stringResource(R.string.layout_problem_stops_early, text, problem.word)
        Why.NO_END -> stringResource(R.string.layout_problem_no_end, text)
        Why.NEW_DATE -> stringResource(R.string.layout_problem_new_date)
        Why.TOO_LONG -> stringResource(R.string.layout_problem_long, MessageLayouts.MAX_TEMPLATE)
        Why.OTHER -> stringResource(R.string.layout_cannot_read)
    }
}

/** The first thing standing between the person and a saved layout, or null when nothing does. */
@Composable
internal fun saveProblem(name: String, account: String, currency: String, marks: Marks, made: Boolean): String? {
    val typed = name.trim()
    val first = marks.problems.firstOrNull()
    val code = MessageLayouts.cleanCurrency(currency)
    return when {
        typed.isEmpty() -> stringResource(R.string.layout_need_name)
        MessageLayouts.cleanName(name) == null -> if (typed.length > MessageLayouts.MAX_NAME) {
            stringResource(R.string.layout_name_too_long, MessageLayouts.MAX_NAME)
        } else {
            stringResource(R.string.layout_name_bad)
        }
        LayoutBuilder.accountProblem(account) -> stringResource(R.string.layout_account_problem)
        code == null -> stringResource(R.string.layout_need_currency)
        // Only a changed currency can reopen this here: 1.234 is one amount in EUR and two in KWD.
        first?.why == Why.CHOOSE && first.role == Role.AMOUNT ->
            stringResource(R.string.layout_amount_unclear, first.text, code)
        first != null -> problemText(first)
        !made -> stringResource(R.string.layout_cannot_read)
        else -> null
    }
}

/**
 * What the marks read, one row each, with the reading, a hint, a question or a problem under the marked text. A
 * problem no row can hold goes below them.
 */
@Composable
internal fun LayoutResults(
    chips: List<Chip>,
    roles: List<Role>,
    marks: Marks,
    currency: String,
    editing: Boolean,
    refusals: Int,
    refused: Boolean,
    shows: (MarkProblem) -> Boolean,
    onNumbers: (NumberStyle) -> Unit,
    onDates: (DateStyle) -> Unit,
) {
    val eachTime = stringResource(R.string.layout_read_each_time)
    val pieces = chips.map { if (it.text == LayoutBuilder.BLANK_TEXT) it.copy(text = eachTime) else it }
    val code = MessageLayouts.cleanCurrency(currency).orEmpty()
    SHOWN.forEach { role ->
        val problem = marks.problems.firstOrNull { it.role == role }
        val reading = when {
            editing || problem != null -> null
            role == Role.AMOUNT -> marks.amount?.let { "${it.toPlainString()} $code" }
            role == Role.DATE -> marks.date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
            else -> null
        }
        Column(Modifier.revealedOn(refusals, wanted = problem != null && problem == marks.problems.first())) {
            ResultRow(
                role = role,
                value = LayoutCheck.marked(pieces, roles, role),
                reading = reading,
                problem = problem,
                wrong = problem != null && shows(problem),
            )
            if (role == Role.AMOUNT && marks.numberChoices.size > 1) {
                val text = LayoutCheck.marked(pieces, roles, role).orEmpty()
                Choices(marks.numberChoices, marks.numbers, onNumbers) { style ->
                    "${LayoutCheck.amountIn(text, style, code)} $code"
                }
            }
            if (role == Role.DATE && marks.dateChoices.size > 1) {
                Choices(marks.dateChoices, marks.dates, onDates) { style ->
                    val dayFirst = style == DateStyle.DAY_FIRST || style == DateStyle.NO_YEAR_DAY_FIRST
                    stringResource(if (dayFirst) R.string.layout_day_first else R.string.layout_month_first)
                }
            }
        }
    }
    marks.problems.firstOrNull { it.role == null }?.let {
        MessageBox(
            problemText(it),
            Modifier.revealedOn(refusals, wanted = it == marks.problems.first()),
            kind = if (refused) NoticeKind.ERROR else NoticeKind.INFO,
        )
    }
}

@Composable
private fun ResultRow(role: Role, value: String?, reading: String?, problem: MarkProblem?, wrong: Boolean) {
    val look = role.style()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            look.icon, contentDescription = null, tint = look.ink,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(look.fill).padding(6.dp).size(20.dp),
        )
        Text(
            role.label(),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.widthIn(min = RESULT_LABEL_WIDTH),
        )
        Column(Modifier.weight(1f)) {
            Text(
                value ?: stringResource(R.string.layout_not_marked),
                style = MaterialTheme.typography.bodyLarge,
                color = if (value == null) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            reading?.let {
                Text(
                    stringResource(R.string.layout_read_as, it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (problem != null && value != null) Finding(problem, wrong)
        }
    }
}

/** A problem, or the gentler hint it is until the person has moved on from that mark. */
@Composable
private fun Finding(problem: MarkProblem, wrong: Boolean) {
    val color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val hint = !wrong && problem.why == Why.NOT_READ && problem.role == Role.DATE
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (wrong) Icons.Filled.Warning else Icons.Filled.Info,
            contentDescription = if (wrong) stringResource(R.string.layout_needs_change) else null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        Text(
            if (hint) stringResource(R.string.layout_hint_date) else problemText(problem),
            style = MaterialTheme.typography.bodyMedium,
            color = color,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun <S> Choices(choices: List<S>, chosen: S?, onChoose: (S) -> Unit, label: @Composable (S) -> String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { choice ->
            FilterChip(
                selected = chosen == choice,
                onClick = { onChoose(choice) },
                label = { Text(label(choice)) },
                shapes = FilterChipDefaults.shapes(),
            )
        }
    }
}
