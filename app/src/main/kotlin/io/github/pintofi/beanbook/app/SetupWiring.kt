package io.github.pintofi.beanbook.app

import androidx.lifecycle.lifecycleScope
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.onboarding.Creation
import io.github.pintofi.beanbook.app.onboarding.LedgerFacts
import io.github.pintofi.beanbook.app.onboarding.NewLedgerSetup
import io.github.pintofi.beanbook.app.onboarding.SetupDraft
import io.github.pintofi.beanbook.app.onboarding.SetupFailure
import io.github.pintofi.beanbook.app.onboarding.SetupStep
import io.github.pintofi.beanbook.app.ui.onboarding.SetupActions
import java.time.LocalDate
import kotlinx.coroutines.launch

// What the first-run setup asks of the app around it. Moved out of MainActivity, which detekt holds
// under its size limit, with the same arrangement as SaveActions.kt.

/** Creates the ledger the draft describes, and tells the setup how it went. */
private fun MainActivity.createLedger(app: BeancountApplication, draft: SetupDraft) {
    val setup = app.newLedgerSetup
    lifecycleScope.launch {
        setup.creating(Creation.Working("Writing the files and having Beancount read them"))
        val blueprint = draft.toBlueprint(
            LocalDate.now(),
            NewLedgerSetup.commodityNames(draft.currencies),
            NewLedgerSetup.commoditySymbols(draft.currencies),
        )
        app.projectsState.createFromBlueprint(blueprint)
            .onSuccess { id ->
                draft.mirrorFolder?.let { folder ->
                    app.mirror.useProject(id)
                    app.mirror.setFolder(folder)
                    app.mirror.setEnabled(true)
                }
                setup.finished(id, NewLedgerSetup.summary(blueprint))
                readFacts(app, id)
            }
            .onFailure { setup.creating(Creation.Failed(failureWords(it))) }
    }
}

internal fun MainActivity.setupActions(app: BeancountApplication): SetupActions {
    val setup = app.newLedgerSetup
    return SetupActions(
        onCreate = { createLedger(app, setup.draft.value) },
        onCreateWithDefaults = {
            val name = setup.draft.value.name
            setup.update { NewLedgerSetup.fresh().copy(name = name, step = SetupStep.FINISH) }
            createLedger(app, setup.draft.value)
        },
        onOpenFolder = { app.importController.chooseFile() },
        onOpenArchive = { archivePicker.launch(arrayOf("*/*")) },
        // Only when another project is open to go back to; the first run has nowhere to go back to.
        onCancel = if (app.projectsState.activeId.value != null) {
            { setup.reset(); app.projectsState.endOnboarding() }
        } else {
            null
        },
        onPickMirrorFolder = { mirrorFolderPicker.launch(null) },
        onAskNotifications = { askForNotifications(force = true) },
        onThemeChoice = { app.themeSettings.setChoice(it) },
        onRemoteConnect = { address, user, secret ->
            app.remoteState.connect(address, user, secret)
            secret?.fill(' ')
        },
        onFinish = { id, addEntry ->
            setup.reset()
            orLog("mark the tour due") { app.tourRecord.markDue() }
            openProject(app, id)
            if (addEntry) route(OpenPage.ADD)
        },
    )
}

/**
 * What happens when an import has finished. From the first-run screen (no ledger is open yet) the
 * Finish page says what came in and asks what to do next; from anywhere else the imported ledger
 * simply opens, as it always did.
 */
internal fun MainActivity.afterImport(app: BeancountApplication, id: String) {
    if (app.projectsState.activeId.value != null && !app.projectsState.onboarding.value) {
        openProject(app, id)
        return
    }
    val setup = app.newLedgerSetup
    val title = app.projectsState.projects.value.firstOrNull { it.id == id }?.title ?: id
    setup.go(SetupStep.FINISH)
    val summary = "Imported $title. Nothing in the files was changed, and your originals are untouched."
    setup.finished(id, summary, imported = true)
    readFacts(app, id)
}

/**
 * Has Beancount read the new ledger once, for the Finish page's counts. A failure, or a read that takes more
 * than a minute, only means the page shows no counts: opening the ledger afterwards reports the same trouble.
 */
internal fun MainActivity.readFacts(app: BeancountApplication, id: String) {
    lifecycleScope.launch {
        val main = app.workspace.mainFile(id)
        val facts = runCatching {
            kotlinx.coroutines.withTimeout(60_000) { app.ledgerState.peek(main.absolutePath).getOrThrow() }
        }.getOrNull()?.let {
            val files = (it.includedFiles + main.absolutePath).distinct().size
            LedgerFacts(files, it.entryCount, it.accounts.size, it.errors.size)
        }
        app.newLedgerSetup.factsRead(id, facts)
    }
}

/** Shows the setup for one more ledger, with the name typed on the projects page already in. */
internal fun startNewLedger(app: BeancountApplication, title: String) {
    app.newLedgerSetup.begin(title)
    app.projectsState.startOnboarding()
}

/** What the server card says: connected, or the last thing the connection reported. */
internal fun remoteNote(
    app: BeancountApplication,
    status: io.github.pintofi.beanbook.core.engine.EngineStatus,
    message: String?,
): String? = if (status is io.github.pintofi.beanbook.core.engine.EngineStatus.Serving) {
    "Connected to ${app.remoteState.savedAddress}."
} else {
    message
}

/** Remembers the answer to the notification prompt, so the setup can show "Granted". */
internal fun MainActivity.noteNotificationAnswer(granted: Boolean) {
    (application as BeancountApplication).newLedgerSetup.notificationsGranted.value = granted
}

/** What the Finish page says when creating failed: Beancount's complaint in words, or the plain reason. */
private fun failureWords(failure: Throwable): String = when (failure) {
    is io.github.pintofi.beanbook.core.data.BlueprintRejected -> SetupFailure.explain(failure.errors)
    else -> failure.message ?: "The ledger could not be created."
}

/**
 * The steps that start on the first-run screen: choosing a Beancount file opens a picker from the import host,
 * and an encrypted backup asks for its passphrase in its dialog. Drawn here as well as over the open project,
 * or they did nothing until a project existed.
 */
@androidx.compose.runtime.Composable
internal fun MainActivity.OnboardingHosts(app: BeancountApplication) {
    io.github.pintofi.beanbook.app.importing.ImportHost(app.importController) { afterImport(app, it) }
    BackupPassphraseDialog()
}
