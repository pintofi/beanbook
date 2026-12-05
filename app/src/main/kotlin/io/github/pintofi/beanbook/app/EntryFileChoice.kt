package io.github.pintofi.beanbook.app

import androidx.lifecycle.lifecycleScope
import io.github.pintofi.beanbook.app.ui.SaveTargets
import io.github.pintofi.beanbook.core.domain.DirectiveDraft
import io.github.pintofi.beanbook.core.domain.LedgerSnapshot
import io.github.pintofi.beanbook.core.domain.NewLedgerFile
import java.io.File
import kotlinx.coroutines.launch

// Choosing the file an entry is written to, from the entry forms. Without a choice the app writes where it
// always did (`entryTarget`, `directiveTarget`); with one, the entry goes to that file, and a file the ledger
// does not read yet is created and included only after the person has seen the `include` line.

/** What a file the person asked for starts with. */
internal const val ENTRY_FILE_HEADER = "; Entries written by Beanbook.\n"

/** The file picked on the forms for [projectId], or null for the default. A choice belongs to one project. */
internal fun MainActivity.chosenPath(projectId: String): String? =
    entryFileChoice?.takeIf { it.first == projectId }?.second

private fun File.relativeToDir(dir: File): String =
    canonicalFile.relativeTo(dir.canonicalFile).path.replace(File.separatorChar, '/')

/** The forms' "Save to" choices for the open ledger, or null until the ledger is read. */
internal fun MainActivity.saveTargets(
    app: BeancountApplication,
    projectId: String,
    ledger: LedgerSnapshot?,
): SaveTargets? {
    val main = app.workspace.mainFile(projectId)
    val dir = main.parentFile ?: return null
    ledger ?: return null
    val project = app.workspace.projectDir(projectId).canonicalPath + File.separator
    val files = ledger.includedFiles.map { File(it) }
        .filter { it.canonicalPath.startsWith(project) }
        .map { it.relativeToDir(dir) }
        .distinct()
    return SaveTargets(
        files = files,
        selected = chosenPath(projectId),
        defaultFor = { kind ->
            val draft = if (kind == "COMMODITY") DirectiveDraft.Commodity("1970-01-01", "X") else null
            val target = when {
                kind == io.github.pintofi.beanbook.app.ui.TRANSACTION_KIND -> entryTarget(app, projectId, ledger)
                draft != null -> directiveTarget(app, projectId, ledger, draft)
                else -> entryTarget(app, projectId, ledger)
            }
            runCatching { target.relativeToDir(dir) }.getOrNull()
        },
        mainFile = main.name,
        onSelect = { entryFileChoice = it?.let { path -> projectId to path } },
    )
}

/**
 * The file for the chosen path, or null when the ledger does not read it yet: the `include` line is then
 * shown for approval, and [then] saves again once it is in place.
 */
internal fun MainActivity.chosenFile(
    app: BeancountApplication,
    projectId: String,
    ledger: LedgerSnapshot?,
    path: String,
    then: () -> Unit,
): File? {
    val main = app.workspace.mainFile(projectId)
    val dir = main.parentFile ?: return null
    val target = File(dir, path)
    val read = ledger?.includedFiles.orEmpty()
    if (read.any { runCatching { File(it).canonicalPath == target.canonicalPath }.getOrDefault(false) }) return target
    // A path that was not checked on the way in (an old choice, a bad one) is never written.
    if (NewLedgerFile.check(path, emptyList()) !is NewLedgerFile.Result.Ok) {
        saveMessage = "Not saved: $path is not a place Beanbook can write to."
        return null
    }
    if (isIncluded(target, path, read, main.readText())) return target
    val creating = !target.isFile
    val line = "include \"$path\""
    saveMessage = "Not saved yet: $path needs to be included in ${main.name} first."
    pendingLedgerEdit = MainActivity.LedgerEdit(
        file = main.name,
        line = line,
        why = "You chose to save this entry in $path, which your ledger does not read yet. Beanbook can add " +
            "this line at the end of ${main.name}" +
            (if (creating) ", and create $path with one comment line: ${ENTRY_FILE_HEADER.trim()}" else "") +
            "; you can also add it yourself.",
        apply = {
            lifecycleScope.launch {
                if (creating) app.writer.append(projectId, target, ENTRY_FILE_HEADER, operation = "create-entry-file")
                val result = app.writer.append(projectId, main, "$line\n", operation = "include-entry-file")
                val added = result is io.github.pintofi.beanbook.core.data.WriteResult.Committed
                saveMessage = if (added) "Added the include line. Saving the entry now." else
                    "The line could not be added, so nothing was saved."
                app.ledgerState.load(main.absolutePath)
                if (added) then()
            }
        },
    )
    return null
}

/**
 * Writes an entry from the Add form: where this ledger writes it, in the file the person chose or the one
 * the app would use. Written the way this ledger writes: Fava's `currency-column` and `indent` are the
 * file's own layout, and a file the user keeps at column 80 should not come back at 61.
 */
internal fun MainActivity.saveEntryDraft(
    app: BeancountApplication,
    projectId: String,
    ledger: LedgerSnapshot?,
    draft: io.github.pintofi.beanbook.core.domain.TransactionDraft,
) {
    val format = ledger?.format ?: io.github.pintofi.beanbook.core.domain.LedgerFormat.PLAIN
    val text = draft.render(currencyColumn = format.currencyColumn, indent = format.indent)
    val choice = chosenPath(projectId)
    if (choice == null) {
        saveText(app, projectId, text, ENTRY_OPERATION, target = entryTarget(app, projectId, ledger))
        return
    }
    val target = chosenFile(app, projectId, ledger, choice) { saveEntryDraft(app, projectId, ledger, draft) }
    if (target != null) saveText(app, projectId, text, ENTRY_OPERATION, target = target)
}
