package io.github.pintofi.beanbook.app.reminders

import io.github.pintofi.beanbook.core.data.DueReminder
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.data.TemplateStore
import java.time.Duration
import java.time.ZonedDateTime

/** What one check of the reminders decided. */
sealed interface ReminderOutcome {
    /** No template in any project has a reminder: the periodic job is not needed. */
    data object NoReminders : ReminderOutcome

    /** Nothing new is due since the last notice. */
    data object Idle : ReminderOutcome

    /** Something is due but the hours do not allow a notice now; look again after [after]. */
    data class Wait(val after: Duration) : ReminderOutcome

    /** One notice for [names] (at most three), of [total] templates that are due. */
    data class Post(val names: List<String>, val total: Int) : ReminderOutcome
}

/**
 * The decision behind a notice, free of Android so it can be tested: reads the templates files only, never a ledger,
 * and posts at most one notice a day, inside the person's hours.
 */
class ReminderCheck(
    private val workspace: ProjectWorkspace,
    private val store: TemplateStore,
    private val settings: ReminderSettings,
) {
    fun run(now: ZonedDateTime): ReminderOutcome {
        val today = now.toLocalDate()
        val projects = workspace.listProjects()
        if (projects.none { id -> store.load(id).any { it.repeat != null } }) return ReminderOutcome.NoReminders
        // A clock set back must not hide notices: a "last notice" day in the future means none was posted today.
        val recorded = settings.notifiedOn()
        val since = when {
            recorded == null -> today.minusDays(1)
            recorded > today -> today.minusDays(1)
            else -> recorded
        }
        val fresh: List<DueReminder> = projects.flatMap { store.due(it, today) }
            .filter { reminder -> reminder.dates.any { it > since } }
        if (fresh.isEmpty()) return ReminderOutcome.Idle
        val window = settings.window
        if (!window.allows(now.hour)) {
            return ReminderOutcome.Wait(window.untilOpening(now).plus(OPENING_MARGIN))
        }
        return ReminderOutcome.Post(fresh.map { it.template.name }.distinct().take(MAX_NAMES), fresh.size)
    }

    /** The notice for [now] has been handled: posted, or skipped because notifications are off. */
    fun noticed(now: ZonedDateTime) = settings.recordNotified(now.toLocalDate())

    private companion object {
        const val MAX_NAMES = 3
        val OPENING_MARGIN: Duration = Duration.ofMinutes(5)
    }
}
