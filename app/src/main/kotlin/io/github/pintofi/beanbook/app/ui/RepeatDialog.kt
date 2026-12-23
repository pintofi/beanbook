package io.github.pintofi.beanbook.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.app.reminders.ReminderNotice
import io.github.pintofi.beanbook.app.reminders.ReminderWorker
import io.github.pintofi.beanbook.core.domain.ReminderWindow
import io.github.pintofi.beanbook.core.domain.Reminders
import io.github.pintofi.beanbook.core.domain.Repeat
import io.github.pintofi.beanbook.core.domain.RepeatUnit
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A date as the person's locale writes it, for a reminder: "1 January 2027". */
internal fun reminderDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))

/** "Every month", "Every 10 days": how often a reminder comes round, in the person's words. */
@Composable
internal fun everyWords(unit: RepeatUnit, every: Int): String = pluralStringResource(
    when (unit) {
        RepeatUnit.DAYS -> R.plurals.repeat_every_days
        RepeatUnit.WEEKS -> R.plurals.repeat_every_weeks
        RepeatUnit.MONTHS -> R.plurals.repeat_every_months
        RepeatUnit.YEARS -> R.plurals.repeat_every_years
    },
    every,
    every,
)

@Composable
private fun ChoiceRow(selected: Boolean, text: String, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, modifier = Modifier.padding(start = 12.dp))
    }
}

/**
 * Asks how often [templateName] should be entered: a quick choice or a custom interval, and the first day it is due.
 * [onSave] gets the reminder, or null to stop it. Nothing is written to the ledger by a reminder; it only brings the
 * entry up on its day.
 */
@Composable
internal fun RepeatDialog(
    templateName: String,
    existing: Repeat?,
    onSave: (Repeat?) -> Unit,
    onDismiss: () -> Unit,
    /** Whether to ask for the notification permission when saving; the Android-free tests turn it off. */
    askForNotifications: Boolean = true,
) {
    val today = LocalDate.now()
    val context = LocalContext.current
    val quickAt = Reminders.QUICK.indexOfFirst { it == (existing?.unit to existing?.every) }
    val startChoice = if (existing == null) 0 else if (quickAt >= 0) quickAt else CUSTOM
    var choice by rememberSaveable { mutableIntStateOf(startChoice) }
    var number by rememberSaveable { mutableIntStateOf(existing?.every ?: 10) }
    var unitAt by rememberSaveable { mutableIntStateOf((existing?.unit ?: RepeatUnit.DAYS).ordinal) }
    var firstText by rememberSaveable { mutableStateOf((existing?.first ?: today).toString()) }

    val unit = if (choice == CUSTOM) RepeatUnit.entries[unitAt] else Reminders.QUICK[choice].first
    val every = if (choice == CUSTOM) number.coerceIn(1, unit.max) else Reminders.QUICK[choice].second
    val first = runCatching { LocalDate.parse(firstText.trim()) }.getOrNull()
    val firstOk = first != null && (first >= today || first == existing?.first)
    val made = first?.takeIf { firstOk }?.let { Reminders.clean(unit, every, it) }
    // Unchanged settings keep what is already handled; a change starts afresh from its first day.
    val repeat = made?.let { if (it == existing?.copy(handledThrough = null)) existing else it }

    var notificationsOff by remember { mutableStateOf(askForNotifications && !ReminderNotice.notificationsOn(context)) }
    var changingHours by remember { mutableStateOf(false) }
    // Asked at the moment it is needed, like the camera: the reminder is saved whatever the answer.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsOff = !ReminderNotice.notificationsOn(context)
        repeat?.let(onSave)
    }
    val needsAsk = askForNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    val app = context.applicationContext as? BeancountApplication

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminder_dialog_title, templateName)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Column(Modifier.selectableGroup()) {
                    Reminders.QUICK.forEachIndexed { at, (quickUnit, quickEvery) ->
                        ChoiceRow(choice == at, everyWords(quickUnit, quickEvery)) { choice = at }
                    }
                    ChoiceRow(choice == CUSTOM, stringResource(R.string.reminder_custom)) { choice = CUSTOM }
                }
                if (choice == CUSTOM) {
                    NumberField(
                        value = every,
                        onValueChange = { number = it },
                        range = 1..unit.max,
                        label = stringResource(R.string.reminder_every_label),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(Modifier.selectableGroup()) {
                        RepeatUnit.entries.forEach { option ->
                            ChoiceRow(unitAt == option.ordinal, everyWords(option, number.coerceAtLeast(1))) {
                                unitAt = option.ordinal
                            }
                        }
                    }
                }
                DateField(
                    value = firstText,
                    onValueChange = { firstText = it },
                    label = stringResource(R.string.reminder_first_due),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (first != null && !firstOk) {
                    MessageBox(stringResource(R.string.reminder_first_due_error), kind = NoticeKind.INFO)
                }
                repeat?.let {
                    val dates = Reminders.preview(it).joinToString(" · ") { date -> reminderDate(date) }
                    FolioNote(stringResource(R.string.reminder_next, dates))
                    if (it.first.dayOfMonth > 28 && (it.unit == RepeatUnit.MONTHS || it.unit == RepeatUnit.YEARS)) {
                        FolioNote(stringResource(R.string.reminder_month_end))
                    }
                }
                FolioNote(stringResource(R.string.reminder_nothing_saved))
                if (notificationsOff) {
                    MessageBox(stringResource(R.string.reminder_notifications_off), kind = NoticeKind.INFO)
                    OutlinedButton(onClick = {
                        val open = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        runCatching { context.startActivity(open) }
                    },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.reminder_notification_settings))
                    }
                }
                if (app != null) {
                    val window = app.reminderSettings.window
                    val from = hourText(window.start)
                    val until = hourText(window.end)
                    FolioNote(stringResource(R.string.reminder_hours_note, from, until))
                    OutlinedButton(onClick = { changingHours = true }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.reminder_hours_change))
                    }
                }
                if (existing != null) {
                    OutlinedButton(
                        onClick = { onSave(null) },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.reminder_stop)) }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (needsAsk) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else repeat?.let(onSave) },
                enabled = repeat != null,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.reminder_remind_me))
            }
        },
        dismissButton = { OutlinedButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
    if (changingHours && app != null) {
        ReminderHoursDialog(
            window = app.reminderSettings.window,
            onSave = {
                app.reminderSettings.saveWindow(it)
                ReminderWorker.runSoon(app)
                changingHours = false
            },
            onDismiss = { changingHours = false },
        )
    }
}

private const val CUSTOM = -1

/** An hour of the day as the person's locale writes it; 24 is midnight. */
internal fun hourText(hour: Int): String =
    LocalTime.of(hour % 24, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/**
 * Chooses the hours in which a reminder may be posted, from [window]. One setting for the whole phone. An end before
 * the start runs past midnight; equal hours are refused.
 */
@Composable
internal fun ReminderHoursDialog(
    window: ReminderWindow,
    onSave: (ReminderWindow) -> Unit,
    onDismiss: () -> Unit,
) {
    var start by rememberSaveable { mutableIntStateOf(window.start) }
    var end by rememberSaveable { mutableIntStateOf(window.end) }
    val chosen = ReminderWindow.of(start, end)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminder_hours_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                FolioNote(stringResource(R.string.reminder_hours_device))
                NumberField(
                    value = start,
                    onValueChange = { start = it },
                    range = 0..23,
                    label = stringResource(R.string.reminder_hours_from),
                    modifier = Modifier.fillMaxWidth(),
                )
                NumberField(
                    value = end,
                    onValueChange = { end = it },
                    range = 1..24,
                    label = stringResource(R.string.reminder_hours_until),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (chosen == null) {
                    MessageBox(stringResource(R.string.reminder_hours_same), kind = NoticeKind.INFO)
                } else if (chosen.start > chosen.end) {
                    FolioNote(stringResource(R.string.reminder_hours_overnight, hourText(start), hourText(end)))
                }
            }
        },
        confirmButton = {
            Button(onClick = { chosen?.let(onSave) }, enabled = chosen != null, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.reminder_hours_save))
            }
        },
        dismissButton = { OutlinedButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
        ) { Text(stringResource(R.string.cancel)) } },
    )
}
