package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.core.data.HeldCode
import io.github.pintofi.beanbook.core.data.InstallResult
import io.github.pintofi.beanbook.core.data.PluginStore
import io.github.pintofi.beanbook.engine.local.LedgerReader
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real engine runs nothing that came with a held ledger, and does once it is allowed. */
@RunWith(AndroidJUnit4::class)
class HeldCodeDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.cacheDir, "held-${System.nanoTime()}").apply { mkdirs() }

    @After fun clean() {
        dir.deleteRecursively()
    }

    @Test fun aPluginsOwnSwitchWaitsForAllowCode() {
        val app = context.applicationContext as BeancountApplication
        val store = PluginStore(dir)
        val source = File(context.cacheDir, "waits_${System.nanoTime()}.py").apply {
            writeText("__plugins__ = []\n")
        }
        val added = store.install(source, app.pluginPolicy, "test") as InstallResult.Installed
        source.delete()
        HeldCode.hold(dir)
        store.setEnabled(added.plugin.id, true)
        val folder = store.directoryFor(added.plugin).absolutePath

        assertFalse(folder in app.pluginsState.enabledDirectories(dir).split(","))
        HeldCode.allow(dir)
        assertTrue(folder in app.pluginsState.enabledDirectories(dir).split(","))
    }

    @Test fun aHeldLedgerRunsNoCodeUntilAllowed() {
        // A new module name each run: the engine process keeps what it has imported.
        val module = "carried_${System.nanoTime()}"
        val ran = File(dir, "ran")
        File(dir, "$module.py").writeText(
            "open('${ran.absolutePath}', 'w').close()\n__plugins__ = ['go']\n" +
                "def go(entries, options): return entries, []\n",
        )
        val main = File(dir, "main.beancount").apply {
            writeText("option \"insert_pythonpath\" \"true\"\nplugin \"$module\"\n2026-01-01 open Assets:Cash\n")
        }
        HeldCode.hold(dir)

        val reader = LedgerReader(context)
        val held = runBlocking { reader.read(main.absolutePath) }.getOrThrow()
        assertEquals(listOf(module), held.heldCode)
        assertFalse("the ledger's code ran while held", ran.exists())

        HeldCode.allow(dir)
        // No change to the ledger: the kept answer must not stand in for the new one.
        val allowed = runBlocking { reader.read(main.absolutePath) }.getOrThrow()
        assertEquals(emptyList<String>(), allowed.heldCode)
        assertTrue("allowing did not run it", ran.exists())
    }
}
