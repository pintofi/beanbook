package io.github.pintofi.beanbook.app.mirror

import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.ProjectWriter
import io.github.pintofi.beanbook.core.data.WriteResult
import java.io.File
import kotlinx.coroutines.CancellationException

/** Applies a pass's actions one by one, so one file that cannot be handled does not stop the others. */
internal object MirrorApply {

    /**
     * Runs [effect] for each action and returns a line for every one that threw.
     *
     * The folder going away (a revoked grant, an unreachable folder) ends the whole pass, as does cancellation:
     * nothing after it could work either, and the caller reports that as a lost folder.
     */
    @Suppress("TooGenericExceptionCaught", "ThrowsCount") // any one file may fail in any way
    suspend fun <A> each(
        actions: List<A>,
        name: (A) -> String,
        effect: suspend (A) -> Unit,
    ): List<String> {
        val failed = mutableListOf<String>()
        for (action in actions) {
            try {
                effect(action)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                if (e.message?.contains("no longer reachable") == true) throw e
                failed += "${name(action)}: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return failed
    }

    /**
     * The paths of the files a pass mirrors. Throws when the ledger's folder is gone (moved to the trash while
     * the pass waited or walked): read as empty, it would have every synced file removed from the person's folder.
     */
    fun projectFiles(projectDir: File): List<String> {
        val files = projectDir.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(projectDir).path.replace(File.separatorChar, '/') }
            // Runtime state and the conflict copies themselves are ours, not the folder's.
            .filterNot { BackupArchive.isExcluded(it) || it.contains(".conflict-") }
            .toList()
        // Asked after the walk, so a move during it is caught too.
        check(projectDir.isDirectory) { "this ledger is not there any more" }
        return files
    }

    /**
     * Brings the folder's [bytes] into [target]. [planned] is the file's hash as the pass compared it (null when it
     * was not here), not as it is now: an edit made since is refused, and the next pass shows it as a conflict.
     */
    suspend fun pullIn(
        writer: ProjectWriter,
        projectId: String,
        target: File,
        planned: String?,
        bytes: ByteArray,
    ): WriteResult = writer.replaceBytes(
        projectId = projectId,
        file = target,
        expectedSha = planned.orEmpty(),
        newContent = bytes,
        operation = "mirror-pull-in",
    )
}
