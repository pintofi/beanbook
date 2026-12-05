package io.github.pintofi.beanbook.core.domain

/**
 * Checks the name a person gives a new ledger file, before an `include` line for it is shown.
 *
 * The name is a path **relative to the folder of the main file**, because that is what an `include`
 * in the main file means. Nothing is assumed about what the files are called: any name works.
 * What is refused is what would put the file somewhere the project does not own, or make the
 * written `include` line mean something else (a quote, a glob character).
 */
object NewLedgerFile {

    sealed interface Result {
        data class Ok(val path: String) : Result
        data class Problem(val message: String) : Result
    }

    /**
     * @param existing the paths, relative to the main file's folder, that the ledger already reads
     * (the main file included), compared without regard to case.
     */
    fun check(input: String, existing: Collection<String>): Result {
        val path = input.trim()
        if (path.isEmpty()) return Result.Problem("Give the file a name.")
        if (path.any { it.isISOControl() || it in "\"\\*?[]" }) {
            return Result.Problem("Leave out quotes, backslashes and the characters * ? [ ].")
        }
        if (path.startsWith("/") || Regex("^[A-Za-z]:").containsMatchIn(path)) {
            return Result.Problem("Write the place from the main file's folder, not from the root.")
        }
        val parts = path.split('/')
        if (path.endsWith("/") || parts.any { it.isEmpty() || it == "." || it == ".." }) {
            return Result.Problem("Use a file name, with folders from the main file's folder; no \"..\".")
        }
        if (existing.any { it.equals(path, ignoreCase = true) }) {
            return Result.Problem("The ledger already reads this file. Pick it from the list.")
        }
        return Result.Ok(path)
    }
}
