package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.ui.isWorking

/*
 * A finished message and an open file belong to one visit: leaving the page, or a long while in the
 * background, ends it. Typed text is always kept.
 */

/** How long away from the app ends the visit. A file picker or the camera is back well within it. */
internal const val VISIT_AWAY_MS = 30 * 60 * 1000L

/** Ends the visit to [section]: its finished message goes, and Files closes what it had open. */
internal fun BeancountApplication.endVisit(section: MoreSection) {
    fun done(message: String?) = message != null && !isWorking(message)
    when (section) {
        MoreSection.FILES -> editorController.close()
        MoreSection.PROJECTS -> if (done(projectsState.message.value)) projectsState.clearMessage()
        MoreSection.DOCUMENTS -> if (done(documentCapture.message.value)) documentCapture.clearMessage()
        // A restore waiting for an answer is described by this message.
        MoreSection.BACKUP ->
            if (done(backupController.message.value) && backupController.pendingRestore.value == null) {
                backupController.clearMessage()
            }
        MoreSection.MIRROR -> if (done(mirror.message.value)) mirror.clearMessage()
        MoreSection.REMOTE -> if (done(remoteState.message.value)) remoteState.clearMessage()
        MoreSection.PLUGINS -> {
            if (done(pluginsState.message.value)) pluginsState.clearMessage()
            if (done(catalogueState.message.value)) catalogueState.clearMessage()
            if (done(packagesState.message.value)) packagesState.clearMessage()
        }
        MoreSection.SCRIPTS -> if (done(scriptRunner.message.value)) scriptRunner.clearMessage()
        else -> Unit
    }
}

/** Ends every visit, after the app has been away. A file with unsaved typing stays open. */
internal fun BeancountApplication.endAllVisits() {
    MoreSection.entries.filter { it != MoreSection.FILES }.forEach(::endVisit)
    if (!editorController.unsaved) editorController.close()
    dropActivityMessage()
}
