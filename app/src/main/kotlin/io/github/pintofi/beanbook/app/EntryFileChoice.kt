package io.github.pintofi.beanbook.app

import androidx.lifecycle.lifecycleScope
import io.github.pintofi.beanbook.app.ui.ACCOUNT_KIND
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
    val saved = entryDefaults(app, projectId)
    return SaveTargets(
        files = files,
        selected = chosenPath(projectId),
        defaultFor = { kind -> saved[kind] ?: builtinDefault(app, projectId, ledger, dir, kind) },
        mainFile = main.name,
        onSelect = { entryFileChoice = it?.let { path -> projectId to path } },
    )
}

/** The file the app uses for [kind] when nothing is saved or chosen: where it always wrote. */
private fun builtinDefault(
    app: BeancountApplication,
    projectId: String,
    ledger: LedgerSnapshot,
    dir: File,
    kind: String,
): String? {
    if (kind == ACCOUNT_KIND) {
        val target = accountsTarget(app.workspace.projectDir(projectId), dir, null)
        return runCatching { target.relativeToDir(dir) }.getOrNull()
    }
    val target = if (kind == "COMMODITY") {
        directiveTarget(app, projectId, ledger, DirectiveDraft.Commodity("1970-01-01", "X"))
    } else {
        entryTarget(app, projectId, ledger)
    }
    return runCatching { target.relativeToDir(dir) }.getOrNull()
}

/** The saved default file of each kind for [projectId]; read again only when the file changes. */
internal fun MainActivity.entryDefaults(app: BeancountApplication, projectId: String): Map<String, String> {
    // The version is read so a change made on the settings page shows, and is in the key because a file
    // time can be as coarse as a second and a path can change to another of the same length.
    val version = entryDefaultsVersion
    val file = app.workspace.entryFilesDir.resolve(projectId)
    val stamp = (if (file.isFile) file.lastModified() * 31 + file.length() else 0L) * 31 + version
    entryDefaultsCache?.takeIf { it.first == projectId && it.second == stamp }?.let { return it.third }
    val map = io.github.pintofi.beanbook.core.data.EntryFileDefaults(app.workspace).load(projectId)
    entryDefaultsCache = Triple(projectId, stamp, map)
    return map
}

/** The settings page's data: the files, the app's own choice per kind, and what is saved. */
internal fun MainActivity.entryFilesSettings(
    app: BeancountApplication,
    projectId: String,
    ledger: LedgerSnapshot?,
    shareRules: io.github.pintofi.beanbook.core.domain.ShareRuleSet,
    layouts: List<io.github.pintofi.beanbook.core.domain.MessageLayout>,
): io.github.pintofi.beanbook.app.ui.EntryFilesSettings? {
    val targets = saveTargets(app, projectId, ledger) ?: return null
    val dir = app.workspace.mainFile(projectId).parentFile ?: return null
    val vocabulary = ledger?.let { io.github.pintofi.beanbook.core.domain.LedgerVocabulary.from(it) }
    return io.github.pintofi.beanbook.app.ui.EntryFilesSettings(
        targets = targets.copy(defaultFor = { kind -> builtinDefault(app, projectId, ledger!!, dir, kind) }),
        defaults = entryDefaults(app, projectId),
        shareRules = shareRules,
        onShareRules = app.shareRulesState::replace,
        messageLayouts = layouts,
        onMessageLayouts = app.messageLayoutsState::replace,
        layoutsEnabled = app.messageLayoutsState.enabled,
        onLayoutsEnabled = app.messageLayoutsState::switchAll,
        accounts = vocabulary?.accounts.orEmpty(),
        currency = vocabulary?.defaultCurrency ?: vocabulary?.currencies?.firstOrNull().orEmpty(),
        onSet = { kind, path ->
            app.workScope.launch {
                val saved = runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        io.github.pintofi.beanbook.core.data.EntryFileDefaults(app.workspace).set(projectId, kind, path)
                    }
                }
                if (saved.isFailure) saveMessage = "Could not save that choice: ${saved.exceptionOrNull()?.message}."
                entryDefaultsVersion += 1
            }
        },
    )
}

/** The kind name of a directive, as the forms and the settings use it; null for `open` and `close`. */
private fun DirectiveDraft.kindName(): String? = when (this) {
    is DirectiveDraft.Balance -> "BALANCE"
    is DirectiveDraft.Pad -> "PAD"
    is DirectiveDraft.Note -> "NOTE"
    is DirectiveDraft.Price -> "PRICE"
    is DirectiveDraft.Document -> "DOCUMENT"
    is DirectiveDraft.Event -> "EVENT"
    is DirectiveDraft.Commodity -> "COMMODITY"
    is DirectiveDraft.Query -> "QUERY"
    is DirectiveDraft.Custom -> "CUSTOM"
    else -> null
}

/** What a save of [draft] goes to without a choice on the form: the saved default of its kind, if any. */
internal fun MainActivity.savedDefaultFor(app: BeancountApplication, projectId: String, draft: DirectiveDraft) =
    draft.kindName()?.let { entryDefaults(app, projectId)[it] }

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
        why = getString(R.string.include_why_entry, path, main.name) +
            (if (creating) getString(R.string.include_creates, path) else ""),
        apply = {
            lifecycleScope.launch {
                // The include line points at the new file, so it is only added once the file is there.
                val made = if (creating) {
                    app.writer.append(projectId, target, ENTRY_FILE_HEADER, operation = "create-entry-file")
                } else {
                    null
                }
                val created = made == null || made is io.github.pintofi.beanbook.core.data.WriteResult.Committed
                val result = if (created) {
                    app.writer.append(projectId, main, "$line\n", operation = "include-entry-file")
                } else {
                    null
                }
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
    onCommitted: () -> Unit = {},
) {
    val format = ledger?.format ?: io.github.pintofi.beanbook.core.domain.LedgerFormat.PLAIN
    val text = draft.render(currencyColumn = format.currencyColumn, indent = format.indent)
    val choice = chosenPath(projectId) ?: entryDefaults(app, projectId)["TRANSACTION"]
    if (choice == null) {
        val target = entryTarget(app, projectId, ledger)
        saveText(app, projectId, text, ENTRY_OPERATION, target = target, onCommitted = onCommitted)
        return
    }
    val target = chosenFile(app, projectId, ledger, choice) {
        saveEntryDraft(app, projectId, ledger, draft, onCommitted)
    }
    if (target != null) {
        saveText(app, projectId, text, ENTRY_OPERATION, target = target, onCommitted = onCommitted)
    }
}
