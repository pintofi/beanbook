package io.github.pintofi.beanbook.app.mirror

import android.content.ContentResolver
import androidx.documentfile.provider.DocumentFile
import io.github.pintofi.beanbook.app.storage.TreeLinkedSource
import io.github.pintofi.beanbook.core.data.MirrorPlan
import io.github.pintofi.beanbook.core.data.rebaseLinkedPath
import io.github.pintofi.beanbook.core.domain.LedgerLinks
import io.github.pintofi.beanbook.core.domain.LinkedSource
import io.github.pintofi.beanbook.core.domain.PluginPreflight
import java.util.concurrent.CancellationException

/**
 * The files of the mirror folder that belong to a project: the ones the project has, looked up by path, and
 * the ones its ledger files there now link to.
 *
 * A project holds exactly the files its ledger links to, so the folder beside it may hold much more (a
 * repository, other ledgers, scans). Those are never listed, hashed or offered: the mirror looks up the
 * paths it knows, and follows a link added on the other side (a new `include`, a new document) to the file
 * it names, which then arrives as an ordinary pull-in. A folder's entries are read only for the folders
 * that hold a project file or a linked one, and only the names that are needed are kept.
 */
class ExternalFiles(private val resolver: ContentResolver) {

    /** [known] project paths, and the files the ledger in the folder now links to, by project path. */
    fun find(root: DocumentFile, known: Collection<String>, main: String): Map<String, DocumentFile> {
        val found = known(root, known)
        for ((path, document) in linked(root, main)) found.putIfAbsent(path, document)
        return found
    }

    /** Just the [known] paths, looked up; the folder's other files are not asked about. */
    fun known(root: DocumentFile, known: Collection<String>): MutableMap<String, DocumentFile> =
        lookUp(root, known.filter { allowed(it) })

    /** One file by its project path, or null when it is not there. */
    fun findOne(root: DocumentFile, path: String): DocumentFile? =
        if (allowed(path)) lookUp(root, listOf(path))[path] else null

    /** Paths looked up as a group, so a folder with many project files is listed once. */
    private fun lookUp(root: DocumentFile, paths: Collection<String>): MutableMap<String, DocumentFile> {
        val found = linkedMapOf<String, DocumentFile>()
        val byFolder = paths.groupBy { it.substringBeforeLast('/', missingDelimiterValue = "") }
        val folders = HashMap<String, DocumentFile?>()
        fun folder(path: String): DocumentFile? = folders.getOrPut(path) {
            if (path.isEmpty()) {
                root
            } else {
                folder(path.substringBeforeLast('/', missingDelimiterValue = ""))
                    ?.findFile(path.substringAfterLast('/'))?.takeIf { it.isDirectory }
            }
        }
        for ((path, members) in byFolder) {
            val directory = folder(path) ?: continue
            val wanted = members.map { it.substringAfterLast('/') }.toSet()
            for (child in directory.listFiles()) {
                val name = child.name ?: continue
                if (name in wanted && !child.isDirectory) found[if (path.isEmpty()) name else "$path/$name"] = child
            }
        }
        return found
    }

    /**
     * What the project's main file, as it is in the folder, links to. Empty when it is not there.
     *
     * A ledger file that cannot be opened is still returned, so it is read on its own and named, and is added
     * to [unopened]: what it links to is not known, so the walk has to be run again.
     */
    fun linked(
        root: DocumentFile,
        main: String,
        unopened: MutableSet<String> = mutableSetOf(),
    ): Map<String, DocumentFile> {
        val chain = main.split('/').dropLast(1)
        val source = PerFile(TreeLinkedSource(resolver, root, chain), unopened)
        val ledger = LedgerLinks(source, maxUp = chain.size).walk(main.substringAfterLast('/'))
        val paths = (ledger.files.map { it.path } + unopened)
            .map { rebaseLinkedPath(it, chain) }
            .filter { allowed(it) }
        return lookUp(root, paths)
    }

    /** One file that cannot be opened reads as absent and is noted; the folder being gone still ends the walk. */
    private class PerFile(private val source: LinkedSource, private val unopened: MutableSet<String>) :
        LinkedSource by source {
        @Suppress("TooGenericExceptionCaught", "ThrowsCount") // any one file may fail in any way
        override fun read(path: String): ByteArray? = try {
            source.read(path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            throw e
        } catch (e: Exception) {
            if (e.message?.contains("no longer reachable") == true) throw e
            unopened += path
            null
        }
    }

    private fun allowed(path: String): Boolean =
        MirrorPlan.isMirrored(path) &&
            // The names come from a provider this app does not control and are joined into a path under the
            // project: a name with ".." must never get that far.
            !PluginPreflight.escapesRoot(path)
}
