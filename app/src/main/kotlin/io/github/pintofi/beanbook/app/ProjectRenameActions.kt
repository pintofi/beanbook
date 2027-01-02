package io.github.pintofi.beanbook.app

import androidx.lifecycle.lifecycleScope
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.ProjectRename
import io.github.pintofi.beanbook.core.data.WriteResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Gives a project a new name by writing `option "title"` in its main file, through the write
 * protocol, so the change is snapshotted, re-parsed and can be undone. The id and the folder stay
 * as they are.
 */
internal fun MainActivity.renameProject(app: BeancountApplication, projectId: String, title: String) {
    lifecycleScope.launch {
        val main = app.workspace.mainFile(projectId)
        val (expectedSha, updated) = withContext(Dispatchers.IO) {
            runCatching { retitled(main, title) }
        }.getOrElse {
            app.undo.tell("Not renamed: ${it.plainReason()}. Your ledger is unchanged.")
            return@launch
        }
        val result = app.writer.replace(
            projectId = projectId,
            file = main,
            expectedSha = expectedSha,
            newContent = updated,
            operation = "rename-project",
        )
        when (result) {
            is WriteResult.Committed -> {
                // The app reads everything from disk again, so the new name shows everywhere.
                app.projectsState.refresh()
                restartApp()
                return@launch
            }
            is WriteResult.RolledBack -> app.undo.tell("Not renamed: ${result.reason}. Your ledger is unchanged.")
            is WriteResult.Refused -> app.undo.tell("Not renamed: ${result.reason}")
        }
        app.projectsState.refresh()
        if (app.projectsState.activeId.value == projectId) app.ledgerState.load(main.absolutePath)
    }
}

/** [main] with its new title, and the hash of the bytes that were made from. */
internal fun retitled(main: File, title: String, read: (File) -> ByteArray = File::readBytes): Pair<String, String> {
    val bytes = read(main)
    return BackupArchive.sha256(bytes) to ProjectRename.apply(bytes, title).getOrThrow()
}
