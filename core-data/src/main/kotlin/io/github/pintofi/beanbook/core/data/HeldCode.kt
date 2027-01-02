package io.github.pintofi.beanbook.core.data

import java.io.File

/**
 * The mark on a ledger that arrived by import or restore: the engine runs none of the code that came with it
 * until the person allows it (docs/dev/threat-model.md 3.6a). It lives in the ledger's folder, so it arrives in
 * the same move as the files and follows them to the trash and back. It is never in a backup or an export.
 */
object HeldCode {
    const val NAME = "code-held"

    private fun mark(projectRoot: File) = File(projectRoot, "plugins/$NAME")

    fun hold(projectRoot: File) {
        val mark = mark(projectRoot)
        check(!mark.parentFile.isFile) { "This ledger has a file named plugins, so it cannot be brought in." }
        // Whatever arrived under this name is not a mark made here.
        if (mark.isDirectory) mark.deleteRecursively()
        mark.parentFile?.mkdirs()
        mark.writeText("")
    }

    fun allow(projectRoot: File) {
        val mark = mark(projectRoot)
        check(mark.delete() || !mark.exists()) { "The mark could not be removed." }
    }

    fun isHeld(projectRoot: File): Boolean = mark(projectRoot).isFile
}
