package io.github.pintofi.beanbook.app

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

// Writing text to the open project, and what the form is told afterwards. Moved out of
// MainActivity, which detekt holds under its size limit, when the entry form learned to close
// itself on a committed save.

/**
 * Where a new entry is written: the project's transactions file when the ledger reads it, and
 * the main file when it does not.
 *
 * Entries always went to `files/transactions.beancount`, which the starter layout includes. A
 * ledger brought in from elsewhere has no such include, so an entry was written to a file
 * Beancount never opened: the re-parse found nothing wrong, the form said "Saved.", and the
 * entry was not in the journal. The main file is read by definition, so it is the fallback.
 */
internal fun entryTarget(
    app: BeancountApplication,
    projectId: String,
    ledger: io.github.pintofi.beanbook.core.domain.LedgerSnapshot?,
): java.io.File {
    val transactions = app.workspace.projectDir(projectId).resolve("files/transactions.beancount")
    val read = ledger?.includedFiles.orEmpty().map { java.io.File(it).canonicalPath }
    return if (transactions.canonicalPath in read) transactions else app.workspace.mainFile(projectId)
}

/**
 * Where a directive from the Add form goes, other than an `open` or `close`, which [accountsLedger] places.
 * A commodity belongs in the file the ledger
 * keeps its commodities in, `files/commodities.beancount`, when the ledger reads it; it used
 * to land in the transactions file with everything else.
 */
internal fun directiveTarget(
    app: BeancountApplication,
    projectId: String,
    ledger: io.github.pintofi.beanbook.core.domain.LedgerSnapshot?,
    draft: io.github.pintofi.beanbook.core.domain.DirectiveDraft,
): java.io.File {
    if (draft is io.github.pintofi.beanbook.core.domain.DirectiveDraft.Commodity) {
        val commodities = app.workspace.projectDir(projectId).resolve("files/commodities.beancount")
        val read = ledger?.includedFiles.orEmpty().map { java.io.File(it).canonicalPath }
        if (commodities.canonicalPath in read) return commodities
    }
    return entryTarget(app, projectId, ledger)
}

/** The two writes the entry form makes, and the only ones that close it. */
internal const val ENTRY_OPERATION = "quick-add"
internal const val DIRECTIVE_OPERATION = "add-directive"

/** Opening an account from inside the entry form: written, but not an entry, so the form stays as typed. */
internal const val OPEN_ACCOUNT_OPERATION = "open-account"
private val ENTRY_OPERATIONS = setOf(ENTRY_OPERATION, DIRECTIVE_OPERATION)

internal fun MainActivity.saveText(
    app: BeancountApplication,
    projectId: String,
    text: String,
    operation: String,
    // Which file the text is appended to. Entries go to the transactions file; a
    // `document` directive goes to the main file, because its path is relative to the
    // file that holds it and the documents directory sits beside the main file.
    target: java.io.File = app.workspace.projectDir(projectId).resolve("files/transactions.beancount"),
    /**
     * Whether to read the ledger again afterwards. False only for a write that another write
     * follows at once: the document directive written just before its entry. Reading
     * the whole ledger between the two made a save with a receipt wait for a parse whose
     * result was out of date the moment the entry landed.
     */
    reload: Boolean = true,
    /** What the Undo offer says for a committed write that is not an entry ("opened Assets:Bank"); null offers none. */
    undoWhat: String? = null,
    /** Called once an entry from the form is written, whether clean or kept with errors. */
    onCommitted: () -> Unit = {},
    onResult: (String) -> Unit = { saveMessage = it },
) {
    val ledgerPath = app.workspace.mainFile(projectId).absolutePath
    // In the application's scope and kept alive until written: tapping Save and then
    // leaving the app, or turning the screen off, must still save the entry.
    app.workScope.launch {
        saveMessage = "Saving…"
        val file = target
        val result = io.github.pintofi.beanbook.app.work.KeepWorking.around(
            this@saveText,
            "Saving to ${file.name}",
            // A saved entry shows up in the Journal; a directive from the Accounts page stays where it is.
            page = if (operation in ENTRY_OPERATIONS) OpenPage.JOURNAL else null,
            onUnprotected = { saveMessage = io.github.pintofi.beanbook.app.work.KeepWorking.KEEP_OPEN },
        ) {
            app.writer.append(projectId, file, text, operation = operation)
        }
        if (result is io.github.pintofi.beanbook.core.data.WriteResult.Committed &&
            operation in ENTRY_OPERATIONS
        ) {
            entryCommits += 1
            if (operation == ENTRY_OPERATION) {
                clearEntryDraft(app, projectId)
                onCommitted()
            }
            app.undo.offerFor(projectId, result, "saved the entry")
        } else if (result is io.github.pintofi.beanbook.core.data.WriteResult.Committed && undoWhat != null) {
            app.undo.offerFor(projectId, result, undoWhat)
        }
        // A change the person wrote that adds errors is not only refused: they are asked, and may save it
        // anyway. The form keeps what was typed until they answer.
        val held = (result as? io.github.pintofi.beanbook.core.data.WriteResult.RolledBack)
            ?.takeIf {
                it.cause == io.github.pintofi.beanbook.core.data.RollbackCause.NEW_ERRORS &&
                    io.github.pintofi.beanbook.app.undo.HeldWriteController.overridable(operation)
            }?.held
        if (held != null) {
            app.heldWrites.ask(held) { kept ->
                if (operation in ENTRY_OPERATIONS) {
                    entryCommits += 1
                    if (operation == ENTRY_OPERATION) {
                        clearEntryDraft(app, projectId)
                        onCommitted()
                    }
                    app.undo.offerFor(projectId, kept, "saved the entry with errors")
                } else if (undoWhat != null) {
                    app.undo.offerFor(projectId, kept, "$undoWhat, with errors")
                }
                onResult(
                    "Saved with ${kept.warnings.size} ${if (kept.warnings.size == 1) "error" else "errors"} " +
                        "to review.",
                )
                app.workScope.launch {
                    if (reload) app.ledgerState.load(ledgerPath)
                    app.mirror.syncAfterCommit(projectId)
                }
            }
        }
        onResult(
            when (result) {
                is io.github.pintofi.beanbook.core.data.WriteResult.Committed ->
                    if (result.warnings.isEmpty()) "Saved."
                    else if (result.warnings.size == 1) "Saved. The ledger has 1 error to review."
                    else "Saved. The ledger has ${result.warnings.size} errors to review."
                is io.github.pintofi.beanbook.core.data.WriteResult.RolledBack ->
                    "Not saved: ${result.reason}${named(result.errors)}. Your ledger is unchanged."
                is io.github.pintofi.beanbook.core.data.WriteResult.Refused ->
                    "Not saved: ${result.reason}"
            },
        )
        // Re-read so the journal and balances show the new entry, then mirror: a pass
        // only ever runs after a commit has landed (docs/storage-and-backup.md 6).
        if (reload) app.ledgerState.load(ledgerPath)
        app.mirror.syncAfterCommit(projectId)
    }
}


/** The first two errors by name, so a refusal says what is wrong and not only how many. */
private fun named(errors: List<String>): String {
    val shown = errors.map { it.trim() }.filter { it.isNotEmpty() }.take(2)
    if (shown.isEmpty()) return ""
    val more = if (errors.size > shown.size) " (and ${errors.size - shown.size} more)" else ""
    return ": " + shown.joinToString("; ") + more
}

/** What the form says after an account was opened or closed from it, or why that did not happen. */
internal fun accountSaveMessage(draft: io.github.pintofi.beanbook.core.domain.DirectiveDraft, result: String): String {
    if (!result.startsWith("Saved")) return result
    return when (draft) {
        is io.github.pintofi.beanbook.core.domain.DirectiveDraft.Open -> "Opened ${draft.account}."
        is io.github.pintofi.beanbook.core.domain.DirectiveDraft.Close -> "Closed ${draft.account}."
        else -> result
    }
}

/** What the Undo bar says after an account was opened or closed: "Opened Assets:Bank." Null for any other draft. */
internal fun accountUndoWhat(draft: io.github.pintofi.beanbook.core.domain.DirectiveDraft): String? = when (draft) {
    is io.github.pintofi.beanbook.core.domain.DirectiveDraft.Open -> "opened ${draft.account}"
    is io.github.pintofi.beanbook.core.domain.DirectiveDraft.Close -> "closed ${draft.account}"
    else -> null
}

/**
 * Writes an `open` or `close` line from the entry form or the Accounts screen. Not an entry commit
 * ([OPEN_ACCOUNT_OPERATION]): the form it was started from keeps what was typed.
 */
internal fun MainActivity.writeAccountDirective(
    app: BeancountApplication,
    projectId: String,
    ledger: io.github.pintofi.beanbook.core.domain.LedgerSnapshot?,
    draft: io.github.pintofi.beanbook.core.domain.DirectiveDraft,
) {
    lifecycleScope.launch {
        val target = accountsLedger(app, projectId, ledger) { writeAccountDirective(app, projectId, ledger, draft) }
            ?: return@launch
        saveText(
            app,
            projectId,
            draft.render(currencyColumnOf(ledger)),
            OPEN_ACCOUNT_OPERATION,
            target = target,
            undoWhat = accountUndoWhat(draft),
            onResult = { saveMessage = accountSaveMessage(draft, it) },
        )
    }
}

/**
 * Where this ledger keeps its figures: Fava's `currency-column`, so a directive is written in line
 * with the transactions around it and not at a fixed 61.
 */
internal fun currencyColumnOf(ledger: io.github.pintofi.beanbook.core.domain.LedgerSnapshot?): Int =
    (ledger?.format ?: io.github.pintofi.beanbook.core.domain.LedgerFormat.PLAIN).currencyColumn
