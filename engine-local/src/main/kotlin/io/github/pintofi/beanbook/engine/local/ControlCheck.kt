package io.github.pintofi.beanbook.engine.local

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Asks Beancount's parser whether new text adds or alters lines that point at files or code: `include`,
 * `plugin`, `option`, `document` and Fava's own settings. The same comparison a shared edit goes through.
 */
class ControlCheck(
    private val context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val connection: EngineConnection = EngineConnection(context),
) {
    /** True also when it cannot be told, so that nothing is brought in unasked while the engine is away. */
    suspend fun changes(current: ByteArray?, incoming: ByteArray, file: File): Boolean = withContext(io) {
        val before = connection.payloadFile("control-before")
        val after = connection.payloadFile("control-after")
        try {
            before.writeBytes(current ?: ByteArray(0))
            after.writeBytes(incoming)
            connection.withEngine { it.controlChange(before.path, after.path, file.path) }.getOrNull() != "no"
        } finally {
            before.delete()
            after.delete()
        }
    }
}
