package io.github.pintofi.beanbook.app.backup

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.BeancountApplication
import io.github.pintofi.beanbook.app.plugins.CatalogueState
import io.github.pintofi.beanbook.app.ui.ValuationPreference
import io.github.pintofi.beanbook.app.ui.theme.Comfort
import io.github.pintofi.beanbook.app.ui.theme.ThemeChoice
import io.github.pintofi.beanbook.core.data.AppDataGroup
import io.github.pintofi.beanbook.core.data.AppDataPayload
import io.github.pintofi.beanbook.core.data.BackupArchive
import io.github.pintofi.beanbook.core.data.CatalogueInstaller
import io.github.pintofi.beanbook.core.data.MirrorState
import io.github.pintofi.beanbook.core.domain.Valuation
import java.io.File
import java.net.URL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Backup screen's own controller, in the running app: a backup written to a file, a restore through the
 * same staging and apply steps the screen uses, and what the app shows afterwards.
 */
@RunWith(AndroidJUnit4::class)
class BackupRestoreEndToEndTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as BeancountApplication
    private val dir = File(context.cacheDir, "e2e-${System.nanoTime()}").apply { mkdirs() }

    @After fun cleanUp() = dir.deleteRecursively().let { }

    private fun waitFor(what: String, timeoutMs: Long = 120_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > end) error("timed out waiting for $what")
            Thread.sleep(200)
        }
    }

    @Test fun restoredPreferencesShowAtOnceAndAreNotWrittenOverByTheNextChange() {
        val id = "e2e-prefs"
        app.workspace.createProject(id, title = "E2E")
        app.themeSettings.setChoice(ThemeChoice.DARK)
        ValuationPreference(context).write(Valuation.COST)
        val controller = app.backupController
        val file = File(dir, "prefs.bcaz")
        controller.appDataForNextBackup = setOf("pref:appearance", "pref:balances-basis")
        controller.backupTo(context.contentResolver, Uri.fromFile(file), id)
        waitFor("the backup") { controller.message.value?.startsWith("Backed up") == true }

        app.themeSettings.setChoice(ThemeChoice.LIGHT)
        ValuationPreference(context).write(Valuation.VALUE)
        controller.stageRestore(context.contentResolver, Uri.fromFile(file), id)
        waitFor("the staged restore") { controller.pendingRestore.value != null }
        val preview = controller.appDataUi(id).restoreItems
        assertEquals(setOf("pref:appearance", "pref:balances-basis"), preview.map { it.key }.toSet())
        controller.acceptRestore(id, preview.map { it.key }.toSet(), Clash.KEEP_MINE) {}
        waitFor("the restore") { controller.message.value?.startsWith("Restored") == true }

        assertEquals(ThemeChoice.DARK, app.themeSettings.choice.value)
        assertEquals(Valuation.COST, ValuationPreference(context).read())
        // A change made after the restore must not bring the old theme back from memory.
        app.themeSettings.setComfort(Comfort(highContrast = true))
        assertTrue(File(context.filesDir, "state/appearance").readText().contains("theme=DARK"))
        assertEquals(ThemeChoice.DARK, app.themeSettings.choice.value)
    }

    @Test fun aRestoreWaitsForASaveThatIsRunning() {
        val id = "e2e-busy-${System.nanoTime()}"
        app.workspace.createProject(id, title = "E2E busy")
        val file = File(dir, "busy.bcaz")
        file.outputStream().use { BackupArchive(app.workspace).write(id, it, appVersion = "1.0.6") }
        val controller = app.backupController
        controller.stageRestore(context.contentResolver, Uri.fromFile(file), id)
        waitFor("the staged restore") { controller.pendingRestore.value != null }
        val save = CompletableDeferred<Unit>()
        // Unconfined: the writer's lock is held by the time this returns.
        CoroutineScope(Dispatchers.Unconfined).launch { app.writer.exclusive { save.await() } }

        try {
            controller.acceptRestore(id, emptySet(), Clash.KEEP_MINE) {}
            Thread.sleep(3_000)
            assertEquals("Restoring…", controller.message.value)
        } finally {
            save.complete(Unit)
        }
        waitFor("the restore") { controller.message.value?.startsWith("Restored") == true }
        app.workspace.projectDir(id).deleteRecursively()
    }

    @Test fun aBackupNamesTheFilesItLeftOut() {
        val id = "e2e-left-${System.nanoTime()}"
        app.workspace.createProject(id, title = "E2E left out")
        File(app.workspace.projectDir(id), "half.bbtmp").writeText("x")
        val controller = app.backupController
        controller.appDataForNextBackup = emptySet()

        controller.backupTo(context.contentResolver, Uri.fromFile(File(dir, "left.bcaz")), id)
        waitFor("the backup") { controller.message.value?.startsWith("Backed up") == true }

        assertTrue(controller.message.value, "half.bbtmp" in controller.message.value.orEmpty())
        app.workspace.projectDir(id).deleteRecursively()
    }

    @Test fun aPreviewNeverReplacesAnotherLedger() {
        val staged = "e2e-staged-${System.nanoTime()}"
        val other = "e2e-other-${System.nanoTime()}"
        app.workspace.createProject(staged, title = "Staged")
        app.workspace.createProject(other, title = "Other")
        val kept = File(app.workspace.projectDir(other), "kept.txt").apply { writeText("kept") }
        val file = File(dir, "staged.bcaz")
        file.outputStream().use { BackupArchive(app.workspace).write(staged, it, appVersion = "1.0.6") }
        val controller = app.backupController
        controller.stageRestore(context.contentResolver, Uri.fromFile(file), staged)
        waitFor("the staged restore") { controller.pendingRestore.value != null }

        controller.acceptRestore(other, emptySet(), Clash.KEEP_MINE) {}
        waitFor("the answer") { controller.message.value?.startsWith("That backup") == true }

        assertTrue(kept.isFile)
        controller.discardRestore(staged)
        app.workspace.projectDir(staged).deleteRecursively()
        app.workspace.projectDir(other).deleteRecursively()
    }

    /** The app's own wiring, not the controller's seam: a restore must not be copied on into the mirror folder. */
    @Test fun anAcceptedRestoreTurnsMirrorOffAndForgetsWhatWasSynced() {
        val id = "e2e-mirror-${System.nanoTime()}"
        app.workspace.createProject(id, title = "E2E mirror")
        val file = File(dir, "mirrored.bcaz")
        file.outputStream().use { BackupArchive(app.workspace).write(id, it, appVersion = "1.0.6") }
        val settings = app.mirrorSettings
        val previous = settings.project
        try {
            settings.use(id)
            settings.setFolder("file://${dir.path}/folder")
            settings.setEnabled(true)
            val record = MirrorState(app.workspace)
            record.write(id, mapOf("main.beancount" to "as synced"))
            val controller = app.backupController
            controller.stageRestore(context.contentResolver, Uri.fromFile(file), id)
            waitFor("the staged restore") { controller.pendingRestore.value != null }

            controller.acceptRestore(id, emptySet(), Clash.KEEP_MINE) {}
            waitFor("the restore") { controller.message.value?.startsWith("Restored") == true }

            assertFalse(settings.enabled())
            assertTrue(controller.message.value, "Mirroring is now off" in controller.message.value.orEmpty())
            assertTrue(record.read(id).isEmpty())
        } finally {
            settings.setFolder(null)
            settings.setEnabled(false)
            previous?.let(settings::use)
            app.workspace.projectDir(id).deleteRecursively()
        }
    }

    @Test fun installAgainInstallsTheCataloguePluginAListedBackupNamed() {
        val catalogue: CatalogueState = app.catalogueState
        assumeTrue("this edition cannot install from the catalogue", catalogue.canInstall)
        val online = runCatching { URL("https://pypi.org").openConnection().apply { connectTimeout = 8000 }.connect() }
        assumeTrue("no network", online.isSuccess)
        val plugin = "beancount-balexpr"
        val installer = CatalogueInstaller(CatalogueState.rootOf(context))
        assumeTrue("already installed here", plugin !in installer.installed())
        val id = "e2e-install"
        app.workspace.createProject(id, title = "E2E install")
        val file = File(dir, "listed.bcaz")
        file.outputStream().use {
            BackupArchive(app.workspace).write(
                id, it, appVersion = "1.0.6",
                appData = listOf(
                    AppDataPayload(
                        AppDataGroup.CATALOGUE, "catalogue.json",
                        "{\"plugins\":[{\"id\":\"$plugin\",\"version\":\"0.5.0\"}]}\n".toByteArray(),
                    ),
                ),
            )
        }
        val controller = app.backupController
        controller.stageRestore(context.contentResolver, Uri.fromFile(file), id)
        waitFor("the staged restore") { controller.pendingRestore.value != null }
        controller.acceptRestore(id, emptySet(), Clash.KEEP_MINE) {}
        waitFor("the restore") { controller.message.value?.startsWith("Restored") == true }

        val ui = controller.appDataUi(id)
        assertEquals(listOf(plugin), ui.reinstall)
        assertNotNull(ui.installAgain)
        ui.installAgain!!.invoke()
        waitFor("the install", timeoutMs = 420_000) { plugin in installer.installed() }
        assertTrue(controller.appDataUi(id).reinstall.isEmpty())
    }
}
