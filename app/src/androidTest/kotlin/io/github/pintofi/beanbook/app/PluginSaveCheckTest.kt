package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.core.data.InstallResult
import io.github.pintofi.beanbook.core.data.PluginStore
import io.github.pintofi.beanbook.core.data.WriteResult
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A save through the app's own writer is checked with the plugins of the ledger being saved, also while another
 * ledger is the open one.
 */
@RunWith(AndroidJUnit4::class)
class PluginSaveCheckTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as BeancountApplication
    private val saved = "plugin-save-${System.nanoTime()}"
    private val open = "plugin-open-${System.nanoTime()}"

    @After
    fun tearDown() {
        listOf(saved, open).forEach { app.workspace.projectDir(it).deleteRecursively() }
    }

    private fun ledger(module: String, body: String): File {
        app.workspace.createProject(open, title = "Open")
        app.workspace.createProject(saved, title = "Saved")
        app.pluginsState.openProject(app.workspace.projectDir(open))
        val candidate = File(context.cacheDir, "$module.py").apply { writeText(body.trimIndent() + "\n") }
        val store = PluginStore(app.workspace.projectDir(saved))
        val installed = store.install(candidate, currentPluginPolicy(), "test")
        assertTrue("$installed", installed is InstallResult.Installed)
        store.setEnabled((installed as InstallResult.Installed).plugin.id, true)
        return app.workspace.mainFile(saved).apply {
            writeText("plugin \"$module\"\n2026-01-01 open Assets:Cash\n2026-01-01 open Expenses:Food\n")
        }
    }

    private fun save(main: File, account: String, amount: Int): WriteResult = runBlocking {
        app.writer.append(saved, main, "\n2026-02-01 * \"Shop\"\n  $account  $amount USD\n  Assets:Cash\n")
    }

    @Test
    fun an_account_a_plugin_opens_does_not_refuse_the_save() {
        val main = ledger(
            "open_fees_plugin",
            """
            from beancount.core import data
            __plugins__ = ("open_fees",)

            def open_fees(entries, options_map):
                accounts = {p.account for e in entries if isinstance(e, data.Transaction) for p in e.postings}
                opened = [data.Open(data.new_metadata("plugin", 0), entries[0].date, a, None, None)
                          for a in sorted(accounts) if a.startswith("Expenses:Fees:")]
                return opened + list(entries), []
            """,
        )

        val result = save(main, "Expenses:Fees:Card", 3)

        assertTrue("$result", result is WriteResult.Committed && result.warnings.isEmpty())
        // And again: the first load must not have left the plugin reading as changed.
        val again = save(main, "Expenses:Fees:Card", 4)
        assertTrue("$again", again is WriteResult.Committed && again.warnings.isEmpty())
    }

    @Test
    fun a_plugins_rule_refuses_the_save_that_breaks_it() {
        val main = ledger(
            "cap_plugin",
            """
            import collections
            from beancount.core import data
            __plugins__ = ("cap",)
            Error = collections.namedtuple("Error", "source message entry")

            def cap(entries, options_map):
                return entries, [Error(e.meta, "Cash payment over 100", e)
                                 for e in entries if isinstance(e, data.Transaction)
                                 for p in e.postings if p.account == "Assets:Cash" and p.units.number < -100]
            """,
        )
        val before = main.readText()

        val result = save(main, "Expenses:Food", 500)

        assertTrue("$result", result !is WriteResult.Committed)
        assertTrue(main.readText() == before)
    }
}
