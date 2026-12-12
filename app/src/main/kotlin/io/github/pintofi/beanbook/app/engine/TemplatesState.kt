package io.github.pintofi.beanbook.app.engine

import io.github.pintofi.beanbook.core.data.TemplateStore
import io.github.pintofi.beanbook.core.domain.EntryTemplate
import io.github.pintofi.beanbook.core.domain.Reminders
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The entry templates of the open project.
 *
 * Reading and writing happen off the main thread — it is a small file, but it is still a
 * file, and the entry form must not stutter because someone saved a template.
 */
class TemplatesState(
    private val store: TemplateStore,
    private val scope: CoroutineScope,
    /** Called when the open project has a template with a reminder, so the check that posts notices is scheduled. */
    private val onReminders: () -> Unit = {},
) {
    private val _templates = MutableStateFlow<List<EntryTemplate>>(emptyList())
    val templates: StateFlow<List<EntryTemplate>> = _templates.asStateFlow()

    private var projectId: String? = null

    /** One change at a time, in the order asked: a rename is a save and then a delete. */
    private val changes = Mutex()

    fun open(projectId: String) {
        this.projectId = projectId
        reload()
    }

    fun save(template: EntryTemplate) = mutate { store.save(it, template) }

    fun delete(name: String) = mutate { store.delete(it, name) }

    /**
     * Records that the reminder of [name] in [projectId] is handled through [through]. Under the same lock as every
     * other change, so a template edited at the same moment is not overwritten with an old copy.
     */
    suspend fun handled(projectId: String, name: String, through: LocalDate) {
        changes.withLock {
            withContext(Dispatchers.IO) {
                val template = store.load(projectId).firstOrNull { it.name.equals(name, ignoreCase = true) }
                val repeat = template?.repeat ?: return@withContext
                store.save(projectId, template.copy(repeat = Reminders.handled(repeat, through)))
            }
        }
        if (projectId == this.projectId) reload()
    }

    private fun mutate(action: (String) -> Unit) {
        val id = projectId ?: return
        scope.launch {
            changes.withLock { withContext(Dispatchers.IO) { action(id) } }
            reload()
        }
    }

    private fun reload() {
        val id = projectId ?: return
        scope.launch {
            _templates.value = withContext(Dispatchers.IO) { store.load(id) }
            if (_templates.value.any { it.repeat != null }) onReminders()
        }
    }
}
