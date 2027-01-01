package io.github.pintofi.beanbook.core.data

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/**
 * A ledger file read once, for a rewrite: its text, and the hash of the very bytes the text came from, which the
 * write must still find. Not [rewritable] when the bytes are not UTF-8: writing the text back would change them.
 */
class SourceText private constructor(val text: String, val sha256: String, val rewritable: Boolean) {
    companion object {
        fun of(file: File): SourceText {
            val bytes = file.readBytes()
            val utf8 = try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes))
                true
            } catch (_: CharacterCodingException) {
                false
            }
            return SourceText(String(bytes, Charsets.UTF_8), BackupArchive.sha256(bytes), utf8)
        }

        const val NOT_UTF8 = "Nothing was changed: the file holds bytes that are not UTF-8"
    }
}
