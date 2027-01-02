package io.github.pintofi.beanbook.core.data

/** The name a person gives a file or folder made in Files: one name, never a path. */
object FileName {
    enum class Problem { EMPTY, BAD_CHARACTER, DOTS, TOO_LONG, RESERVED, EXISTS }

    private const val BAD = "/\\:*?\"<>|"
    private const val LONGEST_BYTES = 255
    private val TEMPORARY = listOf(".tmp", ".restore", ".part", BackupArchive.TEMP_SUFFIX)

    /**
     * What is wrong with [name], or null when it is fine. [siblings] are the names already in the folder,
     * compared without regard to case because the mirror folder may live on storage that does not tell
     * `Notes.txt` from `notes.txt`.
     */
    fun check(name: String, siblings: Collection<String>): Problem? = when {
        name.isBlank() -> Problem.EMPTY
        name.any { it.isISOControl() || it in BAD } -> Problem.BAD_CHARACTER
        name == "." || name == ".." || name.endsWith(".") || name.endsWith(" ") -> Problem.DOTS
        name.toByteArray(Charsets.UTF_8).size > LONGEST_BYTES -> Problem.TOO_LONG
        reserved(name) -> Problem.RESERVED
        siblings.any { it.equals(name, ignoreCase = true) } -> Problem.EXISTS
        else -> null
    }

    /** Names the app owns: its working folders, and what an interrupted write or a conflict leaves behind. */
    private fun reserved(name: String): Boolean =
        name in BackupArchive.EXCLUDED_DIRECTORIES || name in BackupArchive.EXCLUDED_NAMES ||
            ConflictCopies.MARK in name || TEMPORARY.any { name.endsWith(it) }
}
