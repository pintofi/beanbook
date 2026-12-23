package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.PeriodExpression
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneOffset
import java.time.format.TextStyle

private enum class Kind(val label: Int) {
    DAY(R.string.period_day),
    RANGE(R.string.period_range),
    WEEK(R.string.period_week),
    MONTH(R.string.period_month),
    YEAR(R.string.period_year),
}

private fun Long.toDate(): LocalDate = Instant.ofEpochMilli(this).atOffset(ZoneOffset.UTC).toLocalDate()

private fun LocalDate.toMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/**
 * Picks the period for the Time filter: a day, a range of days, a week, a month or a year, and hands back the
 * text Fava reads for it. The calendars work in UTC, as the entry form's date picker does, so the day tapped is
 * the day chosen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PeriodPickerDialog(today: LocalDate, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var kind by rememberSaveable { mutableStateOf(Kind.MONTH) }
    var year by rememberSaveable { mutableIntStateOf(today.year) }
    var month by rememberSaveable { mutableIntStateOf(today.monthValue) }
    val dayState = rememberDatePickerState(initialSelectedDateMillis = today.toMillis())
    val rangeState = rememberDateRangePickerState()
    val picked: String? = when (kind) {
        Kind.DAY -> dayState.selectedDateMillis?.let { PeriodExpression.day(it.toDate()) }
        Kind.WEEK -> dayState.selectedDateMillis?.let { PeriodExpression.week(it.toDate()) }
        Kind.RANGE -> rangeState.selectedStartDateMillis?.let { start ->
            PeriodExpression.range(start.toDate(), (rangeState.selectedEndDateMillis ?: start).toDate())
        }
        Kind.MONTH -> PeriodExpression.month(year, month)
        Kind.YEAR -> PeriodExpression.year(year)
    }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(enabled = picked != null, onClick = { picked?.let(onPick) }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.period_use))
            }
        },
        dismissButton = { OutlinedButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Kind.entries.forEach { option ->
                    FilterChip(
                        selected = kind == option,
                        onClick = { kind = option },
                        label = { Text(stringResource(option.label)) },
                        shapes = FilterChipDefaults.shapes(),
                    )
                }
            }
            when (kind) {
                Kind.DAY, Kind.WEEK -> DatePicker(state = dayState, showModeToggle = false)
                Kind.RANGE -> DateRangePicker(
                    state = rangeState,
                    showModeToggle = false,
                    modifier = Modifier.heightIn(max = 480.dp),
                )
                Kind.MONTH -> MonthChoice(year, month, { year = it }) { month = it }
                Kind.YEAR -> YearChoice(year) { year = it }
            }
            picked?.let {
                Text(
                    stringResource(R.string.period_filter_reads, it),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun YearStepper(year: Int, onYear: (Int) -> Unit) {
    val earlier = stringResource(R.string.period_earlier_year)
    val later = stringResource(R.string.period_later_year)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { onYear(year - 1) },
            modifier = Modifier.semantics { contentDescription = earlier },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.ChevronLeft, contentDescription = null) }
        Text(
            year.toString(),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        IconButton(
            onClick = { onYear(year + 1) },
            modifier = Modifier.semantics { contentDescription = later },
            shapes = IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.ChevronRight, contentDescription = null) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthChoice(year: Int, month: Int, onYear: (Int) -> Unit, onMonth: (Int) -> Unit) {
    val locale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    YearStepper(year, onYear)
    FlowRow(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Month.entries.forEach { m ->
            FilterChip(
                selected = m.value == month,
                onClick = { onMonth(m.value) },
                label = { Text(m.getDisplayName(TextStyle.SHORT, locale)) },
                shapes = FilterChipDefaults.shapes(),
            )
        }
    }
}

@Composable
private fun YearChoice(year: Int, onYear: (Int) -> Unit) {
    YearStepper(year, onYear)
}
