package io.github.pintofi.beanbook.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.pintofi.beanbook.app.diagnostics.Diagnostics
import io.github.pintofi.beanbook.core.data.Leftovers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Removes what the app or the engine left in the open ledger's folder, each time a ledger is opened: old halves
 * of interrupted writes, Beancount's load cache, `__pycache__`, and conflict copies identical to their file.
 * [Leftovers] lists nothing else, and the run is written to the diagnostics log. An extension for the reason the
 * others here are: `MainActivity` is at detekt's `LargeClass` limit.
 */
@Suppress("UnusedReceiverParameter")
@Composable
internal fun MainActivity.TidyLeftovers(app: BeancountApplication, activeId: String?) {
    LaunchedEffect(activeId) {
        if (activeId == null) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                val folder = app.workspace.projectDir(activeId)
                val items = Leftovers.find(folder)
                if (items.isNotEmpty()) {
                    val removed = Leftovers.remove(folder, items)
                    Diagnostics.i("tidy", "removed $removed of ${items.size} leftovers: " +
                        items.joinToString { it.relativePath }.take(300))
                }
            }.onFailure { Diagnostics.w("tidy", "could not tidy the ledger folder", it) }
        }
    }
}
