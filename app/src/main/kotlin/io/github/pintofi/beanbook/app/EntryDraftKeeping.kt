package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.ui.EntryDraftHandle
import io.github.pintofi.beanbook.core.data.EntryDraftStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Keeping the entry being typed, so that the app being killed in the background does not lose it. The file is
// private to the app and outside the project; a save and Discard remove it.

/** What the entry form is given: what was kept, and how to keep and forget. */
internal fun MainActivity.entryDraftHandle(app: BeancountApplication, projectId: String): EntryDraftHandle {
    val store = EntryDraftStore(app.workspace)
    val kept = entryDraftCache?.takeIf { it.first == projectId }?.second
        ?: if (entryDraftCache?.first == projectId) null else store.load(projectId)
    if (entryDraftCache?.first != projectId) entryDraftCache = projectId to kept
    return EntryDraftHandle(
        restored = kept,
        onChange = { draft ->
            entryDraftCache = projectId to draft
            withContext(Dispatchers.IO) {
                orLog("keep the unsaved entry") {
                    if (draft == null) store.clear(projectId) else store.save(projectId, draft)
                }
            }
        },
        onDiscard = { clearEntryDraft(app, projectId) },
    )
}

/** Forgets the kept entry: it was saved, or the person threw it away. */
internal fun MainActivity.clearEntryDraft(app: BeancountApplication, projectId: String) {
    entryDraftCache = projectId to null
    app.workScope.launch(Dispatchers.IO) {
        orLog("clear the kept entry") {
            EntryDraftStore(app.workspace).clear(projectId)
        }
    }
}
