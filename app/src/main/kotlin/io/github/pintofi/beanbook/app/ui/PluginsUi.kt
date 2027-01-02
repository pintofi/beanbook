package io.github.pintofi.beanbook.app.ui

import io.github.pintofi.beanbook.app.packages.PackagesUi
import io.github.pintofi.beanbook.app.plugins.PluginRow
import io.github.pintofi.beanbook.app.plugins.SavedScript
import io.github.pintofi.beanbook.app.plugins.ScriptOutcome

/** What the Plugins and Scripts pages need, handed down as one thing: their state, and what each button does. */
data class PluginsUi(
    val rows: List<PluginRow>,
    val safeMode: Boolean,
    val message: String?,
    val packages: PackagesUi,
    val onInstall: () -> Unit,
    val scriptRunning: String?,
    val scriptOutcome: ScriptOutcome?,
    val scriptMessage: String?,
    val onPickScript: () -> Unit,
    val savedScripts: List<SavedScript>,
    val onRunSavedScript: (String) -> Unit,
    val onForgetSavedScript: (String) -> Unit,
    val onCancelScript: () -> Unit,
    val onSetEnabled: (String, Boolean) -> Unit,
    val onRemove: (String) -> Unit,
    val onSetSafeMode: (Boolean) -> Unit,
    /** Allows the code that arrived with the open ledger; the reason it could not, or null. */
    val onAllowCode: () -> String? = { null },
)
