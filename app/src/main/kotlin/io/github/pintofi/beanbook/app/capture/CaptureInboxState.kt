package io.github.pintofi.beanbook.app.capture

import io.github.pintofi.beanbook.core.data.CaptureInboxStore
import io.github.pintofi.beanbook.core.data.MessageLayoutStore
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.domain.CaptureInbox
import io.github.pintofi.beanbook.core.domain.CapturedEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * The bank messages that a layout read and that wait to be added, across every project. One change at a time, off
 * the main thread. Entries for a ledger that is gone are dropped when the inbox is read.
 */
class CaptureInboxState(
    private val workspace: ProjectWorkspace,
    private val store: CaptureInboxStore,
    private val layouts: MessageLayoutStore,
) {
    private val _items = MutableStateFlow<List<CapturedEntry>>(emptyList())
    val items: StateFlow<List<CapturedEntry>> = _items.asStateFlow()

    /** An entry the person asked to add; the activity opens the form for it and clears this. */
    val requested = MutableStateFlow<CapturedEntry?>(null)

    /** Set when a notice was tapped with several entries waiting; Home opens the full list and clears it. */
    val listRequested = MutableStateFlow(false)

    private val changes = Mutex()

    /** Reads what waits now: what is a week old, or belongs to a ledger that is gone, is dropped for good. */
    suspend fun refresh(now: Long = System.currentTimeMillis()): List<CapturedEntry> = changes.withLock {
        withContext(Dispatchers.IO) {
            val projects = workspace.listProjects().toSet()
            val kept = CaptureInbox.tidy(store.load().filter { it.projectId in projects }, now)
            if (kept != store.load()) store.save(kept)
            kept
        }.also { _items.value = it }
    }

    /**
     * Reads [text] with the layouts of every ledger and keeps the entry a layout made of it. Null when no layout
     * fits, or when the same transaction is already waiting. The message is not kept.
     */
    suspend fun accept(text: String, now: Long = System.currentTimeMillis()): CapturedEntry? = changes.withLock {
        withContext(Dispatchers.IO) {
            val projects = workspace.listProjects()
            val read = CaptureInbox.read(
                text, projects.map { it to layouts.active(it) }, now, UUID.randomUUID().toString(),
            ) ?: return@withContext null
            val waiting = CaptureInbox.tidy(store.load().filter { it.projectId in projects }, now)
            if (CaptureInbox.isRepeat(waiting, read)) return@withContext null
            val kept = CaptureInbox.add(waiting, read, now)
            store.save(kept)
            _items.value = kept
            read
        }
    }

    /** [id] was opened in the form or dismissed. */
    suspend fun remove(id: String) {
        changes.withLock {
            withContext(Dispatchers.IO) {
                val kept = store.load().filterNot { it.id == id }
                store.save(kept)
                _items.value = kept
            }
        }
    }
}
