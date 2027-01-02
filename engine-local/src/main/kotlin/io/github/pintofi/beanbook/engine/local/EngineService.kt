package io.github.pintofi.beanbook.engine.local

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import io.github.pintofi.beanbook.core.domain.bestEffort
import java.io.File

/** What the engine's Python calls when Fava writes a file; answers "ok" or "error: …". */
fun interface SourceSink {
    fun commit(filePath: String, contentPath: String, expectedSha: String, operation: String, viaShare: Boolean): String
}

/**
 * The engine, in its own process.
 *
 * Declared with `android:process=":engine"`, so CPython, Beancount and Fava run at arm's
 * length from the Compose UI. Two reasons, both real:
 *
 *  1. **Licensing.** Beancount is GPL-2.0-only; AndroidX and Compose are
 *     Apache-2.0, which cannot be combined with GPLv2. Communicating with Beancount as a
 *     separate program is materially different from linking it into a binary full of
 *     Apache-2.0 code. This does not make the position airtight — same APK, same UID — and
 *     docs/dev/architecture.md §7.1 says so rather than claiming victory.
 *  2. **Crash isolation.** Expert-edition plugins are unsandboxed by design. A plugin that
 *     brings down the interpreter now takes the engine process only; the UI survives and
 *     can offer safe mode.
 *
 * This class is deliberately thin: it owns no policy, holds no state beyond the Python
 * modules, and never writes to a project: the file editor's save is handed to the app
 * ([SourceSink]). Journalling, snapshots and the atomic rename all
 * stay in `ProjectWriter`, in the UI process, where they were tested.
 */
class EngineService : Service() {

    override fun onBind(intent: Intent?): IBinder = binder

    // A filter keeps the loaded ledger in memory so the next one is quick. Give it back when the
    // system is short of memory; the next filter loads again, which is only slower.
    // Android 13 and earlier still send this level.
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            bestEffort { python().getModule("ledger").callAttr("drop_entry_cache") }
        }
    }

    private val binder = object : IEngineService.Stub() {

        override fun startEngine(
            ledgerPath: String,
            token: String,
            pluginDirs: String,
        ): String = guarded {
            python().getModule("engine")
                .callAttr("start", ledgerPath, token, true, pluginDirs)
                .toString()
        }

        override fun setWriteSink(sink: IFavaWriteSink?) {
            // Python calls `save` on this object, so the method has to be public on a public type.
            val route = sink?.let { target ->
                SourceSink { file, content, sha, operation, viaShare ->
                    target.commit(file, content, sha, operation, viaShare)
                }
            }
            python().getModule("engine").callAttr("set_source_sink", route)
        }

        override fun stopEngine(): String = guarded {
            python().getModule("engine").callAttr("stop").toString()
        }

        override fun startSharing(
            host: String,
            port: Int,
            username: String,
            passwordHash: String,
            allowEdits: Boolean,
        ): String = guarded {
            python().getModule("engine")
                .callAttr("share_start", host, port, username, passwordHash, allowEdits)
                .toString()
        }

        override fun stopSharing(): String = guarded {
            python().getModule("engine").callAttr("share_stop").toString()
        }

        /**
         * Ends this process, after asking the server to stop.
         *
         * The blunt instrument is the point: the interpreter's module cache is what makes a
         * newly fetched package invisible, and no API unloads Python modules safely. The
         * connection rebinds on the next call, which starts a fresh process.
         */
        override fun quitProcess() {
            bestEffort { python().getModule("engine").callAttr("stop") }
            Log.i(TAG, "ending the engine process at the app's request")
            android.os.Process.killProcess(android.os.Process.myPid())
        }

        override fun processPid(): Int = android.os.Process.myPid()

        override fun engineVersions(): String = guarded {
            python().getModule("engine").callAttr("versions").toString()
        }

        override fun inspectToFile(
            ledgerPath: String,
            journalLimit: Int,
            outPath: String,
            pluginDirs: String,
            allowBridge: Boolean,
            dateFrom: String?,
            dateTo: String?,
        ): String =
            guarded {
                val json = python().getModule("ledger")
                    .callAttr(
                        "inspect",
                        ledgerPath,
                        journalLimit,
                        pluginDirs,
                        allowBridge,
                        dateFrom.orEmpty(),
                        dateTo.orEmpty(),
                    )
                    .toString()
                writeOut(outPath, json)
                "ok"
            }

        override fun filterToFile(
            ledgerPath: String,
            outPath: String,
            pluginDirs: String,
            allowBridge: Boolean,
            dateFrom: String?,
            dateTo: String?,
            filter: String,
        ): String =
            guarded {
                val json = python().getModule("ledger")
                    .callAttr(
                        "matching_transactions",
                        ledgerPath,
                        filter,
                        pluginDirs,
                        allowBridge,
                        dateFrom.orEmpty(),
                        dateTo.orEmpty(),
                    )
                    .toString()
                writeOut(outPath, json)
                "ok"
            }

        override fun viewToFile(
            ledgerPath: String,
            outPath: String,
            pluginDirs: String,
            allowBridge: Boolean,
            time: String,
            text: String,
            tags: String,
            amount: String,
        ): String =
            guarded {
                val json = python().getModule("ledger")
                    .callAttr(
                        "view", ledgerPath, time, text, tags, amount,
                        pluginDirs, allowBridge,
                    )
                    .toString()
                writeOut(outPath, json)
                "ok"
            }

        override fun loadPlugins(
            pluginDir: String,
            modules: String,
            allowBridge: Boolean,
            journalPath: String,
            journalLabel: String,
        ): String = guarded {
            python().getModule("plugins").callAttr(
                "load_plugins",
                pluginDir,
                modules,
                allowBridge,
                emptyArray<String>(),
                journalPath,
                journalLabel,
            ).toString()
        }

        override fun probePlugins(pluginDir: String, modules: String, allowBridge: Boolean): String = guarded {
            python().getModule("plugins").callAttr("probe_plugins", pluginDir, modules, allowBridge).toString()
        }

        override fun runScript(
            scriptPath: String,
            ledgerPath: String,
            timeoutSeconds: Double,
            allowBridge: Boolean,
            handle: String,
            pluginDirs: String?,
            liveDir: String?,
        ): String = guarded {
            python().getModule("plugins").callAttr(
                "run_script",
                scriptPath,
                ledgerPath,
                timeoutSeconds,
                allowBridge,
                emptyArray<String>(),
                handle,
                pluginDirs.orEmpty(),
                liveDir.orEmpty(),
            ).toString()
        }

        override fun cancelScript(handle: String) {
            bestEffort { python().getModule("plugins").callAttr("cancel_script", handle) }
        }

        override fun validate(mainFile: String, pluginDirs: String?, allowBridge: Boolean): String = guarded {
            python().getModule("writer").callAttr("validate", mainFile, pluginDirs.orEmpty(), allowBridge).toString()
        }

        override fun controlChange(beforePath: String, afterPath: String, filename: String): String = guarded {
            python().getModule("writer").callAttr("control_change", beforePath, afterPath, filename).toString()
        }

        override fun checkSourceToFile(
            textPath: String,
            reportFilename: String,
            mainFile: String,
            outPath: String,
        ): String = guarded {
            python().getModule("writer").callAttr("check_source", textPath, reportFilename, mainFile, outPath)
            "ok"
        }

        override fun transformToFile(
            op: String,
            filePath: String,
            fromLine: Int,
            toLine: Int,
            newText: String?,
            outPath: String,
        ): String = guarded {
            val module = python().getModule("writer")
            val json = when (op) {
                "replace" -> module.callAttr(
                    "replace_lines", filePath, fromLine, toLine, newText.orEmpty(),
                ).toString()
                "delete" -> module.callAttr("delete_lines", filePath, fromLine, toLine).toString()
                else -> return@guarded "error: unknown op $op"
            }
            val root = org.json.JSONObject(json)
            if (!root.optBoolean("ok")) return@guarded "error: ${root.optString("error")}"
            writeOut(outPath, root.getString("content"))
            "ok"
        }
    }

    private fun python() = PythonRuntime.ensureStarted(this)

    /**
     * A crash in the engine process must arrive at the caller as a message, not as a dead
     * Binder: the UI has to be able to say *why* it failed.
     */
    private inline fun guarded(block: () -> String): String =
        try {
            block()
        } catch (error: Throwable) {
            Log.w(TAG, "engine call failed", error)
            "error: ${error.message ?: error.javaClass.simpleName}"
        }

    private fun writeOut(path: String, content: String) {
        val file = File(path)
        file.parentFile?.mkdirs()
        // Large payloads travel via the app's own cache rather than Binder, whose ~1 MB
        // transaction limit a 7.7 MB ledger would blow instantly.
        file.writeText(content)
    }

    private companion object {
        const val TAG = "EngineService"
    }
}
