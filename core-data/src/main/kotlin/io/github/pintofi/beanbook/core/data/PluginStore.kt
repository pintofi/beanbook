package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.PluginKind
import io.github.pintofi.beanbook.core.domain.PluginPolicy
import io.github.pintofi.beanbook.core.domain.PluginPreflight
import io.github.pintofi.beanbook.core.domain.PluginScan
import io.github.pintofi.beanbook.core.domain.PluginVerdict
import io.github.pintofi.beanbook.core.domain.judge
import java.io.File

/**
 * A plugin the user has installed, and everything needed to answer "where did this come
 * from and has it changed?".
 *
 * [sourceLabel] is what the user picked it from — a display string, not a path to reopen.
 *
 * There are two checksums, and they are not interchangeable. [sourceSha256] is the file the
 * user chose, so it can be compared against what a project published. [installedSha256] is
 * the copy that will actually run, hashed the same way [PluginStore.verify] hashes it later.
 *
 * They were one field to begin with, which was a bug: install hashed the candidate and
 * verify hashed the installed tree, so every plugin reported itself as changed the moment it
 * was installed. A change alert that is always on is a change alert nobody reads.
 */
data class InstalledPlugin(
    val id: String,
    val name: String,
    val kind: PluginKind,
    val sourceSha256: String,
    val installedSha256: String,
    val sizeBytes: Long,
    val installedAtEpochMs: Long,
    val sourceLabel: String,
    val installedUnderPolicy: String,
    val enabled: Boolean,
    val modules: List<String>,
    /**
     * Where a newer version of a plugin added from a file can be found, as the person said: a PyPI
     * project name. Null for the usual plugin, which has no source the app knows.
     */
    val upstream: String? = null,
    /** The version of [upstream] this plugin was replaced with, so a later check can tell what is newer. */
    val upstreamVersion: String? = null,
) {
    internal fun toJson(): Json.Obj = Json.Obj(
        mapOf(
            "id" to Json.Str(id),
            "name" to Json.Str(name),
            "kind" to Json.Str(kind.name),
            "source_sha256" to Json.Str(sourceSha256),
            "installed_sha256" to Json.Str(installedSha256),
            "size" to Json.Num(sizeBytes.toDouble()),
            "installed_at" to Json.Num(installedAtEpochMs.toDouble()),
            "source" to Json.Str(sourceLabel),
            "policy" to Json.Str(installedUnderPolicy),
            "enabled" to Json.Bool(enabled),
            "modules" to Json.Arr(modules.map { Json.Str(it) }),
            "upstream" to (upstream?.let { Json.Str(it) } ?: Json.Null),
            "upstream_version" to (upstreamVersion?.let { Json.Str(it) } ?: Json.Null),
        ),
    )

    internal companion object {
        private val NOT_PLUGINS = setOf(".", "..", "installed.json", "safe-mode", "loading.marker", HeldCode.NAME)

        private fun isFolderOfItsOwn(id: String): Boolean =
            id.isNotEmpty() && id !in NOT_PLUGINS && id.all { it.isLetterOrDigit() || it in "-_." }

        fun fromJson(obj: Json.Obj): InstalledPlugin? {
            val kind = runCatching { PluginKind.valueOf(obj.string("kind") ?: return null) }
                .getOrNull() ?: return null
            // A list can arrive with a ledger, and removing a plugin deletes the folder its id names.
            val id = obj.string("id")?.takeIf(::isFolderOfItsOwn) ?: return null
            return InstalledPlugin(
                id = id,
                name = obj.string("name") ?: return null,
                kind = kind,
                sourceSha256 = obj.string("source_sha256") ?: return null,
                installedSha256 = obj.string("installed_sha256") ?: return null,
                sizeBytes = obj.long("size") ?: return null,
                installedAtEpochMs = obj.long("installed_at") ?: return null,
                sourceLabel = obj.string("source") ?: return null,
                installedUnderPolicy = obj.string("policy") ?: return null,
                enabled = (obj["enabled"] as? Json.Bool)?.value ?: false,
                modules = obj.array("modules").orEmpty().mapNotNull { (it as? Json.Str)?.value },
                upstream = obj.string("upstream"),
                upstreamVersion = obj.string("upstream_version"),
            )
        }
    }
}

/** The outcome of trying to install something. */
sealed interface InstallResult {
    data class Installed(val plugin: InstalledPlugin) : InstallResult
    data class Refused(val verdict: PluginVerdict.Rejected, val scan: PluginScan) : InstallResult
    data class Failed(val reason: String) : InstallResult

    /** A plugin by that name is already added, and the caller asked for nothing to be overwritten. */
    data class Exists(val plugin: InstalledPlugin) : InstallResult
}

/** The outcome of replacing an added plugin with a newer file. */
sealed interface ReplaceResult {
    data class Replaced(val plugin: InstalledPlugin) : ReplaceResult
    data class Refused(val verdict: PluginVerdict.Rejected, val scan: PluginScan) : ReplaceResult

    /** The file is the one already added, so nothing was changed. */
    data object Same : ReplaceResult
    data class Failed(val reason: String) : ReplaceResult
}

/** Whether what is on disk is still what the user approved. */
sealed interface PluginIntegrity {
    data object Unchanged : PluginIntegrity
    data class Changed(val nowSha256: String) : PluginIntegrity
    data object Missing : PluginIntegrity
}

/**
 * Installed plugins for one project, on disk.
 *
 * Nothing is written until the candidate has been read and judged: a refusal leaves the
 * store exactly as it was, so a rejected plugin cannot leave half a package behind for a
 * later load to trip over.
 *
 * Plugins are **disabled when installed**. Approving an install and approving execution are
 * different decisions, and running user code is the one that deserves its own yes
 * (docs/dev/threat-model.md §3.2).
 */
/** The list of installed plugins exists but cannot be read; [message] says what to do, in words for the person. */
class PluginIndexDamaged(message: String) : IllegalStateException(message)

/**
 * @param keepRoot where the copy a replace set aside is kept, outside the project: the project's
 *   plugins folder is mirrored and backed up, and an earlier copy to go back to is not part of the
 *   project. Without it a plugin cannot be replaced.
 */
class PluginStore(private val projectRoot: File, private val keepRoot: File? = null) {

    private val pluginsDir = File(projectRoot, "plugins")
    private val indexFile = File(pluginsDir, "installed.json")

    /**
     * The installed plugins. A missing index is no plugins; a damaged one also shows none here,
     * so the screen still opens, but it is never treated as "none installed" by a change:
     * [install], [setEnabled] and [remove] refuse to write over it, and [indexProblem] says why.
     */
    fun list(): List<InstalledPlugin> = readIndex() ?: emptyList()

    /** Null when the index is absent or readable; otherwise what is wrong and what to do. */
    fun indexProblem(): String? =
        if (readIndex() == null) damagedMessage(keptAs = null) else null

    /** The plugins in the index, empty when there is no index, null when there is one that cannot be read. */
    private fun readIndex(): List<InstalledPlugin>? {
        if (!indexFile.isFile) return emptyList()
        // The index can go between the check and the read -- a project deleted while the
        // plugin list refreshes in the background. No index is no plugins, which is what the
        // check above already answers; it must not be an uncaught exception on an IO thread,
        // which ends the app's process (it did, in PackagesStateTest on API 29).
        val text = try {
            indexFile.readText()
        } catch (gone: java.io.FileNotFoundException) {
            if (indexFile.exists()) throw gone
            return emptyList()
        }
        val root = Json.parse(text) as? Json.Obj ?: return null
        val entries = root.array("plugins") ?: return null
        return entries.mapNotNull { InstalledPlugin.fromJson(it as? Json.Obj ?: return null) }
    }

    /**
     * The index to change. A damaged one is never read as "no plugins" and then written back
     * with one more in it, which forgot every other plugin and which of them were enabled while
     * their folders stayed on disk. It is copied aside, untouched, and the change is refused.
     */
    private fun indexForChange(): List<InstalledPlugin> {
        readIndex()?.let { return it }
        val kept = File(pluginsDir, "installed.json.damaged-" + BackupArchive.sha256(indexFile).take(8))
        if (!kept.exists()) indexFile.copyTo(kept)
        throw PluginIndexDamaged(damagedMessage(kept.name))
    }

    private fun damagedMessage(keptAs: String?) =
        "The list of installed plugins (plugins/installed.json) is damaged. " +
            (if (keptAs != null) "Nothing was changed, and a copy of it is kept as $keptAs. " else
                "Installing, turning on and removing plugins are paused so no plugin is forgotten. ") +
            "Fix or delete the file in Files, then try again."

    fun directoryFor(plugin: InstalledPlugin): File = File(pluginsDir, plugin.id)

    /**
     * Reads [candidate], applies [policy], and installs it only if the policy allows.
     *
     * @param sourceLabel what to show the user as the origin.
     */
    fun install(
        candidate: File,
        policy: PluginPolicy,
        sourceLabel: String,
        now: Long = System.currentTimeMillis(),
        overwrite: Boolean = true,
    ): InstallResult {
        if (!candidate.exists()) return InstallResult.Failed("that file is no longer there")
        // Before anything is copied: a plugin folder with no line in the index is a plugin
        // nobody can see, turn off or remove.
        val before = try {
            indexForChange()
        } catch (damaged: PluginIndexDamaged) {
            return InstallResult.Failed(damaged.message.orEmpty())
        }

        val scan = runCatching { PluginPreflight.scan(candidate) }
            .getOrElse { return InstallResult.Failed(it.message ?: "could not be read") }

        when (val verdict = policy.judge(scan)) {
            is PluginVerdict.Rejected -> return InstallResult.Refused(verdict, scan)
            PluginVerdict.Allowed -> Unit
        }

        val id = identifierFor(scan.name)
        if (!overwrite) before.firstOrNull { it.id == id }?.let { return InstallResult.Exists(it) }
        val target = File(pluginsDir, id)
        // Staging then renaming: a copy interrupted halfway must not become a plugin.
        val staging = File(pluginsDir, "$id.installing")
        staging.deleteRecursively()
        staging.mkdirs()

        val copied = runCatching { copyInto(scan.kind, candidate, staging) }
        if (copied.isFailure) {
            staging.deleteRecursively()
            return InstallResult.Failed(copied.exceptionOrNull()?.message ?: "could not be copied")
        }

        target.deleteRecursively()
        if (!staging.renameTo(target)) {
            staging.deleteRecursively()
            return InstallResult.Failed("could not be moved into place")
        }

        // Hashed from what is now on disk, the same way verify() will hash it. Reusing the
        // candidate's own checksum here is what made every plugin look modified.
        val installedSha = runCatching { PluginPreflight.scan(target).sha256 }
            .getOrElse { return InstallResult.Failed("installed copy could not be read back") }

        val plugin = InstalledPlugin(
            id = id,
            name = scan.name,
            kind = scan.kind,
            sourceSha256 = scan.sha256,
            installedSha256 = installedSha,
            sizeBytes = scan.sizeBytes,
            installedAtEpochMs = now,
            sourceLabel = sourceLabel,
            installedUnderPolicy = policy.name,
            enabled = false,
            modules = scan.pythonModules,
        )
        write(before.filterNot { it.id == id } + plugin)
        return InstallResult.Installed(plugin)
    }

    /**
     * Records where a newer version of [id] is looked for, or forgets it ([upstream] null), and the
     * version of it that is installed when that is known.
     */
    fun setUpstream(id: String, upstream: String?, version: String? = null) {
        write(
            indexForChange().map {
                if (it.id != id) {
                    it
                } else {
                    it.copy(upstream = upstream, upstreamVersion = version.takeIf { upstream != null })
                }
            },
        )
    }

    fun setEnabled(id: String, enabled: Boolean) {
        write(indexForChange().map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    /** Turns every plugin off in one write. Returns the ones that were on. */
    fun turnAllOff(): List<InstalledPlugin> {
        val all = indexForChange()
        val wasOn = all.filter { it.enabled }
        if (wasOn.isNotEmpty()) write(all.map { it.copy(enabled = false) })
        return wasOn
    }

    fun remove(id: String) {
        val remaining = indexForChange().filterNot { it.id == id }
        File(pluginsDir, id).deleteRecursively()
        write(remaining)
        keepDir(id)?.deleteRecursively()
    }

    // -- replacing, and going back ---------------------------------------------------------

    private fun keepDir(id: String): File? = keepRoot?.let { File(it, id) }

    /** The plugin a replace set aside, as it was added, or null when there is none to go back to. */
    fun previous(id: String): InstalledPlugin? {
        val dir = keepDir(id) ?: return null
        if (File(dir, PENDING).exists() || File(dir, SWAP).exists() || !File(dir, FILES).exists()) return null
        return readRecord(File(dir, PREVIOUS))
    }

    private fun readRecord(file: File): InstalledPlugin? =
        runCatching { InstalledPlugin.fromJson(Json.parse(file.readText()) as Json.Obj) }.getOrNull()

    /**
     * Replaces the added plugin [id] with [candidate], keeping what it replaces to go back to.
     *
     * Everything [install] checks is checked here, and nothing is touched until it passes. The
     * order after that: a note of the old record is written (so a killed process knows what to
     * undo), the old files are moved to the kept folder, the new ones are moved in, and the index
     * with the new record is written, which is the commit. [recover] finishes or undoes whichever
     * step a kill landed in. The replacement starts off, like any new plugin: approving a file is
     * not approving what it now runs. One earlier copy is kept; the one before it is deleted.
     */
    fun replace(
        id: String,
        candidate: File,
        policy: PluginPolicy,
        sourceLabel: String,
        now: Long = System.currentTimeMillis(),
    ): ReplaceResult {
        val keep = keepDir(id) ?: return ReplaceResult.Failed("there is nowhere to keep the earlier copy")
        if (!candidate.exists()) return ReplaceResult.Failed("that file is no longer there")
        val before = try {
            indexForChange()
        } catch (damaged: PluginIndexDamaged) {
            return ReplaceResult.Failed(damaged.message.orEmpty())
        }
        val old = before.firstOrNull { it.id == id } ?: return ReplaceResult.Failed("that plugin is not added")
        val scan = runCatching { PluginPreflight.scan(candidate) }
            .getOrElse { return ReplaceResult.Failed(it.message ?: "could not be read") }
        when (val verdict = policy.judge(scan)) {
            is PluginVerdict.Rejected -> return ReplaceResult.Refused(verdict, scan)
            PluginVerdict.Allowed -> Unit
        }
        if (scan.sha256 == old.sourceSha256) return ReplaceResult.Same

        val target = File(pluginsDir, id)
        val staging = File(pluginsDir, "$id.installing")
        staging.deleteRecursively()
        staging.mkdirs()
        val copied = runCatching { copyInto(scan.kind, candidate, staging) }
        if (copied.isFailure) {
            staging.deleteRecursively()
            return ReplaceResult.Failed(copied.exceptionOrNull()?.message ?: "could not be copied")
        }
        val newSha = runCatching { PluginPreflight.scan(staging).sha256 }.getOrNull()
        // Judged on the folder as staged, which is what will run, so that what is hashed below is
        // what verify() will hash later: a plugin is hashed where it sits, not where it came from.
        if (newSha == null) {
            staging.deleteRecursively()
            return ReplaceResult.Failed("the copy could not be read back")
        }

        keep.deleteRecursively()
        keep.mkdirs()
        File(keep, PENDING).writeText(old.toJson().write())
        if (target.exists() && !target.renameTo(File(keep, FILES))) {
            keep.deleteRecursively()
            staging.deleteRecursively()
            return ReplaceResult.Failed("could not set the plugin aside, so it is as it was")
        }
        if (!staging.renameTo(target)) {
            File(keep, FILES).renameTo(target)
            keep.deleteRecursively()
            staging.deleteRecursively()
            return ReplaceResult.Failed("could not move the new file into place, so the plugin is as it was")
        }
        val installedSha = runCatching { PluginPreflight.scan(target).sha256 }.getOrDefault(newSha)
        val plugin = old.copy(
            name = scan.name,
            kind = scan.kind,
            sourceSha256 = scan.sha256,
            installedSha256 = installedSha,
            sizeBytes = scan.sizeBytes,
            installedAtEpochMs = now,
            sourceLabel = sourceLabel,
            installedUnderPolicy = policy.name,
            enabled = false,
            modules = scan.pythonModules,
        )
        write(before.map { if (it.id == id) plugin else it })
        File(keep, PREVIOUS).writeText(old.toJson().write())
        File(keep, PENDING).delete()
        return ReplaceResult.Replaced(plugin)
    }

    /**
     * Brings back the copy [replace] set aside, and drops the one that replaced it.
     *
     * The kept files are hashed first and must be what was approved; a copy that is not is refused.
     * The folders are exchanged, and a kill part-way is undone by [recover].
     */
    fun goBack(id: String): ReplaceResult {
        val keep = keepDir(id) ?: return ReplaceResult.Failed("there is nowhere the earlier copy is kept")
        val old = previous(id) ?: return ReplaceResult.Failed("there is no earlier copy to go back to")
        val before = try {
            indexForChange()
        } catch (damaged: PluginIndexDamaged) {
            return ReplaceResult.Failed(damaged.message.orEmpty())
        }
        val kept = File(keep, FILES)
        val keptSha = runCatching { PluginPreflight.scan(kept).sha256 }.getOrNull()
        if (keptSha != old.installedSha256) {
            return ReplaceResult.Failed("the earlier copy has changed since it was set aside, so it is not used")
        }
        val target = File(pluginsDir, id)
        val swap = File(keep, SWAP)
        File(keep, SWAP_NOTE).writeText("1")
        if (target.exists() && !target.renameTo(swap)) {
            File(keep, SWAP_NOTE).delete()
            return ReplaceResult.Failed("could not set the current plugin aside, so it is as it was")
        }
        if (!kept.renameTo(target)) {
            swap.renameTo(target)
            File(keep, SWAP_NOTE).delete()
            return ReplaceResult.Failed("could not bring the earlier copy back, so the plugin is as it was")
        }
        write(before.map { if (it.id == id) old else it })
        keep.deleteRecursively()
        return ReplaceResult.Replaced(old)
    }

    /**
     * Finishes or undoes a replace or a go-back that a killed process left half done. Run when a
     * project opens, before anything is handed to the engine.
     *
     * The index is what decides: if it already holds the new record the step is finished, and if
     * it still holds the old one the step is undone and the plugin is as it was.
     */
    fun recover() {
        val root = keepRoot ?: return
        root.listFiles().orEmpty().filter { it.isDirectory }.forEach { keep ->
            val id = keep.name
            val target = File(pluginsDir, id)
            val index = readIndex() ?: return
            val current = index.firstOrNull { it.id == id }
            File(pluginsDir, "$id.installing").deleteRecursively()
            val pending = File(keep, PENDING)
            if (pending.exists()) {
                val old = readRecord(pending)
                if (old != null && current != null && current.installedSha256 == old.installedSha256) {
                    // The index never moved: undo, so the plugin is the one that was added.
                    target.deleteRecursively()
                    File(keep, FILES).renameTo(target)
                    keep.deleteRecursively()
                } else {
                    pending.copyTo(File(keep, PREVIOUS), overwrite = true)
                    pending.delete()
                }
            } else if (File(keep, SWAP_NOTE).exists()) {
                val old = readRecord(File(keep, PREVIOUS))
                if (old != null && current != null && current.installedSha256 == old.installedSha256) {
                    keep.deleteRecursively() // the go-back had committed
                } else {
                    // Undo: the kept copy goes back to the kept folder, the current plugin to its place.
                    val kept = File(keep, FILES)
                    if (!kept.exists() && target.exists()) target.renameTo(kept)
                    val swap = File(keep, SWAP)
                    if (swap.exists() && !target.exists()) swap.renameTo(target)
                    swap.deleteRecursively()
                    File(keep, SWAP_NOTE).delete()
                }
            }
        }
    }

    /**
     * Re-reads what is on disk and compares it with what the user approved.
     *
     * This is not tamper-proofing — anything that can rewrite the plugin can rewrite the
     * index. It catches the ordinary case: a file edited or replaced since it was approved,
     * which the user should be told about before it runs again.
     */
    fun verify(plugin: InstalledPlugin): PluginIntegrity {
        val installed = File(pluginsDir, plugin.id)
        if (!installed.exists()) return PluginIntegrity.Missing
        val now = runCatching { PluginPreflight.scan(installed).sha256 }
            .getOrElse { return PluginIntegrity.Missing }
        return if (now == plugin.installedSha256) {
            PluginIntegrity.Unchanged
        } else {
            PluginIntegrity.Changed(now)
        }
    }

    private fun write(plugins: List<InstalledPlugin>) {
        pluginsDir.mkdirs()
        val json = Json.Obj(
            mapOf(
                "schema" to Json.Num(1.0),
                "plugins" to Json.Arr(plugins.sortedBy { it.id }.map { it.toJson() }),
            ),
        )
        val tmp = File(pluginsDir, "installed.json" + BackupArchive.TEMP_SUFFIX)
        // Synced before the rename: the index is the commit point of a replace, and a name that
        // points at bytes that never reached the disk is a plugin that is gone after a power cut.
        java.io.FileOutputStream(tmp).use { out ->
            out.write((json.write() + "\n").toByteArray())
            out.fd.sync()
        }
        if (!tmp.renameTo(indexFile)) {
            tmp.copyTo(indexFile, overwrite = true)
            tmp.delete()
        }
    }

    private fun copyInto(kind: PluginKind, candidate: File, staging: File) {
        when (kind) {
            PluginKind.SOURCE_FILE -> candidate.copyTo(File(staging, candidate.name))
            PluginKind.DIRECTORY -> candidate.copyRecursively(File(staging, candidate.name))
            PluginKind.ARCHIVE -> extract(candidate, staging)
        }
    }

    private fun extract(archive: File, into: File) {
        java.util.zip.ZipFile(archive).use { zip ->
            for (entry in zip.entries()) {
                val name = entry.name.replace('\\', '/')
                // Already refused by the scan; checked again because this is the step where
                // a path escape would actually write somewhere it should not.
                check(!PluginPreflight.escapesRoot(name)) { "refusing to extract $name" }
                val out = File(into, name)
                if (entry.isDirectory) {
                    out.mkdirs()
                    continue
                }
                out.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }

    private companion object {
        const val FILES = "files"
        const val PREVIOUS = "previous.json"
        const val PENDING = "pending.json"
        const val SWAP = "swap"
        const val SWAP_NOTE = "swap.note"
    }

    /** A folder name derived from the plugin, safe on every filesystem the app touches. */
    private fun identifierFor(name: String): String =
        name.removeSuffix(".py")
            .map { if (it.isLetterOrDigit() || it == '-' || it == '_' || it == '.') it else '-' }
            .joinToString("")
            .trim('.', '-')
            .take(64)
            .ifEmpty { "plugin" }
}
