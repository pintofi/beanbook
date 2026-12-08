package io.github.pintofi.beanbook.app

import io.github.pintofi.beanbook.app.packages.PackagesUi
import io.github.pintofi.beanbook.app.plugins.PluginRow
import io.github.pintofi.beanbook.app.plugins.SavedScript
import io.github.pintofi.beanbook.app.plugins.ScriptOutcome
import io.github.pintofi.beanbook.app.ui.PluginsUi

/** The Plugins and Scripts pages' state and what their buttons do. Kept out of [MainActivity] for size. */
@Suppress("LongParameterList")
internal fun MainActivity.pluginsUi(
    app: BeancountApplication,
    rows: List<PluginRow>,
    safeMode: Boolean,
    message: String?,
    packages: PackagesUi,
    scriptRunning: String?,
    scriptOutcome: ScriptOutcome?,
    scriptMessage: String?,
    savedScripts: List<SavedScript>,
) = PluginsUi(
    rows = rows,
    safeMode = safeMode,
    message = message,
    packages = packages,
    onInstall = { pluginPicker.launch(arrayOf("*/*")) },
    scriptRunning = scriptRunning,
    scriptOutcome = scriptOutcome,
    scriptMessage = scriptMessage,
    onPickScript = { scriptPicker.launch(arrayOf("*/*")) },
    savedScripts = savedScripts,
    onRunSavedScript = { app.scriptRunner.runSaved(it) },
    onForgetSavedScript = { app.scriptRunner.forget(it) },
    onCancelScript = { app.scriptRunner.cancel() },
    onSetEnabled = { id, on -> app.pluginsState.setEnabled(id, on) },
    onRemove = { app.pluginsState.remove(it) },
    onSetSafeMode = { app.pluginsState.setSafeMode(it) },
)
