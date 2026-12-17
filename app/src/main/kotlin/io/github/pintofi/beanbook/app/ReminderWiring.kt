package io.github.pintofi.beanbook.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pintofi.beanbook.app.reminders.ReminderEntry
import io.github.pintofi.beanbook.app.ui.reminderDate
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import io.github.pintofi.beanbook.core.domain.Reminders
import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.ShareRuleSet
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import kotlinx.coroutines.launch

/**
 * What the entry form opens with, for whatever put an entry in [share]: a reminder, a share from another app, or a
 * share while connected to a remote server. Kept out of MainActivity, which is already the largest class in the app.
 */
internal fun MainActivity.sharedPrefill(
    entry: TransactionDraft,
    remote: Boolean,
    rules: ShareRuleSet,
    ledger: LedgerSnapshot?,
    onMakeRule: (ShareRule) -> Unit,
): SharedPrefill {
    val reminder = share.reminder
    return when {
        reminder != null -> SharedPrefill(
            entry,
            reminder = getString(R.string.reminder_label, reminder.template.name, reminderDate(reminder.date)),
            notUsed = getString(R.string.reminder_not_used),
        )
        remote -> SharedPrefill(entry)
        else -> withShareRule(
            entry, rules, ledger, onMakeRule,
            (application as BeancountApplication).messageLayoutsState.layouts.value,
        )
    }
}

/** What a share needs from the project that was just opened: its rules, and its layouts for bank messages. */
internal fun MainActivity.openShareState(app: BeancountApplication, projectId: String) {
    app.shareRulesState.open(projectId)
    app.messageLayoutsState.open(projectId)
}

/** Opens the form for an entry the person asked for from Home, in its own project. */
@Composable
internal fun MainActivity.FollowReminders(app: BeancountApplication, activeId: String?) {
    val requested by app.remindersState.requested.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        val asked = requested ?: return@LaunchedEffect
        app.remindersState.requested.value = null
        if (asked.projectId != activeId) openProject(app, asked.projectId)
        share.takeReminder(asked)
    }
}

/** The reminder the form was opened for, when [draft] is the entry it stands for in [projectId]; else null. */
internal fun MainActivity.reminderFor(draft: TransactionDraft, projectId: String?, remote: Boolean): ReminderEntry? =
    share.reminder?.takeIf { (remote || it.projectId == projectId) && Reminders.isEntryFor(it.template, draft) }

/** The entry for [reminder] has been saved: it is handled, and the form no longer belongs to it. */
internal fun MainActivity.reminderSaved(app: BeancountApplication, reminder: ReminderEntry) {
    share.reminder = null
    app.workScope.launch { app.remindersState.saved(reminder) }
}
