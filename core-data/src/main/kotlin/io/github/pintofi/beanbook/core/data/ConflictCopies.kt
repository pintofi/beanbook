package io.github.pintofi.beanbook.core.data

import java.io.File

/** The `<file>.conflict-<time>` copies a mirror pass keeps beside a file while a conflict waits. */
object ConflictCopies {
    /**
     * Whether a copy of [path] with exactly these [bytes] is already there. A conflict that stays open is seen
     * again on every pass; keeping a new copy each time filled the Undo history and the folder with the same file.
     */
    fun alreadyKept(projectDir: File, path: String, bytes: ByteArray): Boolean {
        val file = File(projectDir, path)
        val prefix = file.name + MARK
        return file.parentFile?.listFiles { _, name -> name.startsWith(prefix) }.orEmpty()
            .any { it.isFile && it.length() == bytes.size.toLong() && it.readBytes().contentEquals(bytes) }
    }

    /** The name part that marks a conflict copy. */
    const val MARK = ".conflict-"
}
