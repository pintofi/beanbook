package io.github.pintofi.beanbook.app.reminders

import io.github.pintofi.beanbook.app.engine.TemplatesState
import io.github.pintofi.beanbook.core.data.DueReminder
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.data.TemplateStore
import io.github.pintofi.beanbook.core.domain.EntryTemplate
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One occurrence of a reminder: the entry [template] stands for in [projectId], due on [date]. */
data class ReminderEntry(val projectId: String, val template: EntryTemplate, val date: LocalDate)

/**
 * The entries that are due, across every project. Worked out from the templates files alone: no ledger is read and
 * no engine started, so it is cheap enough to refresh whenever Home is shown.
 */
class RemindersState(
    private val workspace: ProjectWorkspace,
    private val store: TemplateStore,
    private val templates: TemplatesState,
    private val scope: CoroutineScope,
) {
    private val _due = MutableStateFlow<List<DueReminder>>(emptyList())
    val due: StateFlow<List<DueReminder>> = _due.asStateFlow()

    /** An entry the person asked to enter from Home; the activity opens the form for it and clears this. */
    val requested = MutableStateFlow<ReminderEntry?>(null)

    fun refresh() {
        scope.launch { _due.value = load() }
    }

    /** What is due now, in every project. */
    suspend fun load(): List<DueReminder> {
        val today = LocalDate.now()
        return withContext(Dispatchers.IO) { workspace.listProjects().flatMap { store.due(it, today) } }
    }

    /** The oldest waiting occurrence of [reminder] is handled: saved, or marked done. */
    suspend fun markDone(reminder: DueReminder, all: Boolean = false) {
        val through = if (all) reminder.dates.last() else reminder.dates.first()
        templates.handled(reminder.projectId, reminder.template.name, through)
        refresh()
    }

    /** [entry] has been saved from a form opened for it. */
    suspend fun saved(entry: ReminderEntry) {
        templates.handled(entry.projectId, entry.template.name, entry.date)
        refresh()
    }
}
