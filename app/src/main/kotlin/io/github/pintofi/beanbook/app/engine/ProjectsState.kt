package io.github.pintofi.beanbook.app.engine

import io.github.pintofi.beanbook.core.data.files
import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import io.github.pintofi.beanbook.app.diagnostics.orLog
import io.github.pintofi.beanbook.app.plainReason
import io.github.pintofi.beanbook.app.storage.SafExportTarget
import io.github.pintofi.beanbook.core.data.AppDataGroup
import io.github.pintofi.beanbook.core.data.ImportResult
import io.github.pintofi.beanbook.core.data.ProjectExporter
import io.github.pintofi.beanbook.core.data.ProjectImporter
import io.github.pintofi.beanbook.core.data.ProjectRegistry
import io.github.pintofi.beanbook.core.data.ProjectSummary
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.data.TrashedProject
import io.github.pintofi.beanbook.core.data.importLinked
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The project list, the active project, and importing new ones.
 *
 * Import runs off the main thread and reports its outcome in the user's words: a refused
 * archive explains *which* rule it broke (docs/dev/storage-and-backup.md §4), because "import
 * failed" tells someone nothing about a file they may have spent years building.
 */
class ProjectsState(
    private val workspace: ProjectWorkspace,
    private val registry: ProjectRegistry,
    private val importer: ProjectImporter,
    private val scope: CoroutineScope,
    /** Reads a staged new ledger with Beancount before it is put in place; null where there is no engine. */
    private val validator: io.github.pintofi.beanbook.core.data.LedgerValidator? = null,
    /** The edition's plugin rules; a restored plugin is always turned off, and one this refuses is said so. */
    pluginPolicy: io.github.pintofi.beanbook.core.domain.PluginPolicy? = null,
    /** Re-reads the preference files a restore replaced, so the running app shows them and keeps them. */
    private val reloadPreferences: () -> Unit = {},
) {
    private val _projects = MutableStateFlow<List<ProjectSummary>>(emptyList())
    val projects: StateFlow<List<ProjectSummary>> = _projects.asStateFlow()

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    private val _onboarding = MutableStateFlow(false)

    /** True while the setup is on screen with a project open, because a new one is being added. */
    val onboarding: StateFlow<Boolean> = _onboarding.asStateFlow()

    /** Only one import at a time: a second one started on top of the first picked the same id. */
    private val importing = java.util.concurrent.atomic.AtomicBoolean(false)

    // Once per process, not on each refresh: setup's last page must stay up while its new ledger is not open yet.
    init {
        orLog("open the newest ledger") { registry.openNewestIfNoneOpen() }
    }

    private val restores = io.github.pintofi.beanbook.core.data.RestorePlan(workspace, pluginPolicy)
    private val derivation = io.github.pintofi.beanbook.app.backup.Argon2idKeyDerivation()

    /** A backup chosen to be restored as a new project, kept while its passphrase is asked for. */
    private var heldBackup: File? = null
    private val _backupLocked = MutableStateFlow(false)

    /** True while a chosen backup is encrypted and waiting for its passphrase. */
    val backupLocked: StateFlow<Boolean> = _backupLocked.asStateFlow()

    private val _trash = MutableStateFlow<List<TrashedProject>>(emptyList())
    val trash: StateFlow<List<TrashedProject>> = _trash.asStateFlow()

    fun refresh() {
        _projects.value = registry.summaries()
        _activeId.value = registry.activeProjectId()
        _trash.value = registry.trashSummaries()
    }

    fun open(projectId: String) {
        registry.setActive(projectId)
        _activeId.value = projectId
        _onboarding.value = false
        _message.value = null
    }

    /** Shows the setup for a new ledger even though a project is open. */
    fun startOnboarding() {
        _onboarding.value = true
    }

    /** Leaves the setup for the project that was open. */
    fun endOnboarding() {
        _onboarding.value = false
    }

    /**
     * Creates a ledger from the answers the first-run setup collected, and has Beancount read it before
     * it is put in place. The result is the new project's id, or the reason it was not
     * made: a ledger the app generated that Beancount will not read is the app's mistake, and
     * nothing is left behind.
     */
    suspend fun createFromBlueprint(
        blueprint: io.github.pintofi.beanbook.core.domain.LedgerBlueprint,
    ): Result<String> = withContext(Dispatchers.IO) {
        val id = ProjectRegistry.idFor(blueprint.title, workspace.takenIds())
        runCatching {
            workspace.createFromBlueprint(id, blueprint) { staged ->
                validator?.validate(staged.absolutePath)
                    ?: Result.failure(io.github.pintofi.beanbook.core.data.LedgerUnavailable("no engine"))
            }
            id
        }.onSuccess {
            // Listed, not opened: opening takes the person off the setup, and the Finish page is
            // where they are told it worked.
            refresh()
        }.onFailure { Log.w(TAG, "creating a ledger failed", it) }
    }

    /**
     * Restores a Beanbook backup (`.bcaz`). The archive is copied into app storage first, because
     * validation uses `ZipFile`, which needs random access, and nothing is extracted until the whole
     * archive has been judged. Anything that is not a backup is refused: a ledger is imported by selecting
     * its file, which brings the files it links to.
     */
    fun importArchive(resolver: ContentResolver, archive: Uri, cacheDir: File, onOpened: (String) -> Unit) {
        val local = File(cacheDir, "import-${System.currentTimeMillis()}.zip")
        // Deleted when the import ends, whatever happens: it is a whole copy of the ledger.
        if (!copyChosen(resolver, archive, local)) {
            local.delete()
            _message.value = "Could not read that: could not read the chosen file"
            return
        }
        // A backup is restored, not imported: its files sit under project/ beside a manifest.
        if (io.github.pintofi.beanbook.core.data.looksLikeBackup(local)) {
            heldBackup = local
            restoreHeldBackup(null, onOpened)
            return
        }
        local.delete()
        _message.value = "That is not a Beanbook backup. To import a ledger, select its Beancount file instead."
    }

    private fun copyChosen(resolver: ContentResolver, from: Uri, to: File): Boolean = runCatching {
        resolver.openInputStream(from)?.use { input -> to.outputStream().use { input.copyTo(it) } } != null
    }.getOrDefault(false)

    /**
     * Applies the parts of a restored backup's app data that belong to the new project and cannot clash with
     * anything: its templates and colour. Scripts, preferences and the server address are left behind here;
     * they come back through Backup, where each can be chosen.
     */
    private fun bringBackAppData(result: io.github.pintofi.beanbook.core.data.RestoredNew.Restored): String {
        val dir = result.appDataStaging ?: return ""
        return runCatching {
            val stateDir = io.github.pintofi.beanbook.app.storage.ContextHolder.require().filesDir.resolve("state")
            val restorer = io.github.pintofi.beanbook.app.backup.AppDataRestorer(workspace, stateDir)
            val keys = restorer.preview(dir, result.projectId)
                .filter { it.group in AUTOMATIC && it.selectable }.map { it.key }.toSet()
            val clash = io.github.pintofi.beanbook.app.backup.Clash.KEEP_BOTH
            val applied = restorer.apply(dir, result.projectId, keys, clash)
            if (applied.needsRestart) reloadPreferences()
            val others = result.manifest.appData.any { it.group !in AUTOMATIC && it.group != AppDataGroup.CATALOGUE }
            (applied.describe()?.let { " $it" }.orEmpty()) +
                if (others) " Its scripts, preferences and server address were left out." else ""
        }.getOrElse { " The app data in the backup could not be brought back: ${it.plainReason()}." }
            .also { dir.deleteRecursively() }
    }

    /** Retries the held backup with the passphrase just typed. */
    fun unlockBackup(passphrase: CharArray, onOpened: (String) -> Unit) = restoreHeldBackup(passphrase, onOpened)

    /** Gives up on the held backup and removes the copy of it. */
    fun cancelBackup() {
        heldBackup?.delete()
        heldBackup = null
        _backupLocked.value = false
        _message.value = "Nothing was restored."
    }

    /** Restores the held backup as a project of its own, asking for a passphrase when it needs one. */
    private fun restoreHeldBackup(passphrase: CharArray?, onOpened: (String) -> Unit) {
        val archive = heldBackup ?: return
        val firstRun = activeId.value == null || onboarding.value
        if (!importing.compareAndSet(false, true)) {
            _message.value = "Still importing the last one. Wait for it to finish."
            return
        }
        val own = passphrase?.copyOf()
        scope.launch {
            try {
                _message.value = "Restoring the backup…"
                val outcome = withContext(Dispatchers.IO) {
                    runCatching { restores.restoreAsNew(archive, own, if (own == null) null else derivation) }
                }
                own?.fill('\u0000')
                outcome.fold(
                    onSuccess = { result ->
                        when (result) {
                            is io.github.pintofi.beanbook.core.data.RestoredNew.Restored -> {
                                heldBackup = null
                                _backupLocked.value = false
                                withContext(Dispatchers.IO) { archive.delete() }
                                val appDataNote = withContext(Dispatchers.IO) { bringBackAppData(result) }
                                refresh()
                                if (!firstRun) open(result.projectId)
                                onOpened(result.projectId)
                                _message.value = "Restored ${files(result.manifest.files.size)} as " +
                                    "${result.manifest.projectTitle}." +
                                    (result.plugins.describe()?.let { " $it" } ?: "") + appDataNote
                            }
                            is io.github.pintofi.beanbook.core.data.RestoredNew.Refused -> {
                                val asks = result.problems.any {
                                    it is io.github.pintofi.beanbook.core.data.ArchiveProblem.PassphraseNeeded ||
                                        it is io.github.pintofi.beanbook.core.data.ArchiveProblem.WrongPassphrase
                                }
                                _backupLocked.value = asks
                                if (!asks) {
                                    heldBackup = null
                                    withContext(Dispatchers.IO) { archive.delete() }
                                }
                                _message.value = result.problems.first().describe()
                            }
                        }
                    },
                    onFailure = { error ->
                        Log.w(TAG, "restore as a new project failed", error)
                        heldBackup = null
                        _backupLocked.value = false
                        withContext(Dispatchers.IO) { archive.delete() }
                        _message.value = "Could not restore that: ${error.message ?: "unknown error"}"
                    },
                )
            } finally {
                importing.set(false)
            }
        }
    }

    /**
     * Writes a copy of a project into a folder the user chooses.
     *
     * Distinct from mirroring, which sets up an ongoing relationship with one folder. This is
     * a snapshot: it happens once, to wherever the user points it, and the app forgets about
     * it afterwards. Both exist because they answer different questions — "keep this in sync"
     * and "give me a copy".
     *
     * The count comes back from the exporter rather than being assumed, because a partial
     * export reported as a success is the failure that matters here (invariant 5: `include`
     * directives and document links must stay valid across an export).
     */
    fun exportFolder(resolver: ContentResolver, tree: Uri, projectId: String? = activeId.value) {
        if (projectId == null) {
            _message.value = "Open a ledger before exporting a copy of it."
            return
        }
        scope.launch {
            _message.value = "Writing…"
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    ProjectExporter(workspace).exportFolder(projectId, SafExportTarget(resolver, tree))
                }
            }
            _message.value = outcome.fold(
                onSuccess = { count ->
                    "Exported ${files(count)}. This copy is not kept in step with the " +
                        "original; use Mirror for that."
                },
                onFailure = {
                    // Named rather than generic: SAF providers fail for reasons the user can
                    // usually act on, and "export failed" tells them nothing.
                    val why = it.message ?: it::class.simpleName
                    val written = (it as? io.github.pintofi.beanbook.core.data.ProjectExporter.Stopped)?.written ?: 0
                    if (written > 0) {
                        "Export stopped after ${files(written)}: $why. The folder holds a partial copy."
                    } else {
                        "Nothing was exported: $why"
                    }
                },
            )
        }
    }

    /**
     * Imports the ledger a walk of its links found, as it is: each file keeps its name and folder, and the
     * main file keeps its own name and place.
     */
    fun importLinked(
        source: io.github.pintofi.beanbook.core.domain.LinkedSource,
        ledger: io.github.pintofi.beanbook.core.domain.LinkedLedger,
        mainFolders: List<String>,
        name: String,
        onOpened: (String) -> Unit,
    ) = importProject(onOpened, {}) {
        name to { id: String ->
            importer.importLinked(source, ledger, mainFolders, id)
        }
    }

    private fun importProject(
        onOpened: (String) -> Unit,
        cleanup: () -> Unit,
        prepare: () -> Pair<String, (String) -> ImportResult>,
    ) {
        // From the first-run screen (nothing open yet) the import is not opened for the caller: the
        // setup's last page says what came in and asks what to do next.
        val firstRun = activeId.value == null || onboarding.value
        if (!importing.compareAndSet(false, true)) {
            _message.value = "Still importing the last one. Wait for it to finish."
            return
        }
        scope.launch {
            try {
                _message.value = "Importing…"
                val outcome = withContext(Dispatchers.IO) {
                    runCatching {
                        try {
                            val (name, run) = prepare()
                            val id = ProjectRegistry.idFor(name, workspace.takenIds())
                            run(id) to id
                        } finally {
                            cleanup()
                        }
                    }
                }

                _message.value = outcome.fold(
                    onSuccess = { (result, id) ->
                        when (result) {
                            is ImportResult.Imported -> {
                                refresh()
                                if (!firstRun) open(id)
                                onOpened(id)
                                "Imported ${result.fileCount} ${if (result.fileCount == 1) "file" else "files"}."
                            }
                            is ImportResult.Rejected ->
                                "Not imported. " + result.problems.take(3)
                                    .joinToString("; ") { it.describe() } +
                                    if (result.problems.size > 3) " (and ${result.problems.size - 3} more)" else ""
                            is ImportResult.NoLedgerFound ->
                                "Nothing was imported: the Beancount file you selected could not be read."
                        }
                    },
                    onFailure = { error ->
                        Log.w(TAG, "import failed", error)
                        "Could not read that: ${error.message ?: "unknown error"}"
                    },
                )
            } finally {
                importing.set(false)
            }
        }
    }

    /**
     * Moves a project to the trash. Deleting one that is not open changes nothing about the open
     * one. Deleting the open one opens the next, and [onNowOpen] gets its id so the caller can load it;
     * only when it was the last project is nothing left open, and the first-run screen shows.
     */
    fun delete(projectId: String, onNowOpen: (String) -> Unit = {}) {
        scope.launch {
            val wasOpen = activeId.value == projectId
            val trashed = withContext(Dispatchers.IO) { registry.moveToTrash(projectId) }
            refresh()
            if (wasOpen) activeId.value?.let(onNowOpen)
            _message.value = "Moved to the trash. Nothing was deleted from any export you made."
            Log.i(TAG, "project moved to trash: ${trashed.name}")
        }
    }

    /**
     * Puts a deleted project back. If a newer project has taken its id it comes back under the
     * next free one, and the message says so. [onRestored] gets the id, so the first-run screen
     * can open the project it just brought back.
     */
    fun restore(folder: String, onRestored: (String) -> Unit = {}) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { registry.restoreFromTrash(folder) } }
            refresh()
            _message.value = outcome.fold(
                onSuccess = { id ->
                    val wanted = folder.substringBeforeLast('-')
                    if (id == wanted) "Restored \"$id\"." else "Restored as \"$id\", because \"$wanted\" is in use."
                },
                onFailure = { "Not restored: ${it.plainReason()}" },
            )
            outcome.getOrNull()?.let(onRestored)
        }
    }

    /** Deletes one trashed project for good. The caller has already asked. */
    fun deleteForever(folder: String) {
        scope.launch {
            withContext(Dispatchers.IO) { registry.deleteFromTrash(folder) }
            refresh()
            _message.value = "Deleted for good."
        }
    }

    /** Deletes everything in the trash for good. The caller has already asked. */
    fun emptyTrash() {
        scope.launch {
            val count = withContext(Dispatchers.IO) { registry.emptyTrash() }
            refresh()
            _message.value = "Emptied the trash: $count ledger${if (count == 1) "" else "s"} deleted for good."
        }
    }

    private companion object {
        private val AUTOMATIC = setOf(
            io.github.pintofi.beanbook.core.data.AppDataGroup.TEMPLATES,
            io.github.pintofi.beanbook.core.data.AppDataGroup.ENTRY_FILES,
            io.github.pintofi.beanbook.core.data.AppDataGroup.SHARE_RULES,
            io.github.pintofi.beanbook.core.data.AppDataGroup.MESSAGE_LAYOUTS,
            io.github.pintofi.beanbook.core.data.AppDataGroup.COLOUR,
        )

        const val TAG = "ProjectsState"
    }
}
