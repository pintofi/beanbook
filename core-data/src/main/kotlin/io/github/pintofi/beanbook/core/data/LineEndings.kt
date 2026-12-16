package io.github.pintofi.beanbook.core.data

/** Keeps a file's line endings when it is edited by hand, since the keyboard types a bare line feed. */
object LineEndings {
    private val bareLineFeed = Regex("(?<!\r)\n")

    /** [edited] with every line ending made CRLF when [original] used CRLF throughout; otherwise unchanged. */
    fun matching(original: String, edited: String): String {
        val crlfThroughout = original.contains("\r\n") && !bareLineFeed.containsMatchIn(original)
        return if (crlfThroughout) bareLineFeed.replace(edited, "\r\n") else edited
    }
}
