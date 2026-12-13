package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import io.github.pintofi.beanbook.app.packages.PackagesStatus
import io.github.pintofi.beanbook.core.data.CatalogueInstaller
import java.io.File
import io.github.pintofi.beanbook.app.plugins.UpdateInstallWorker
import io.github.pintofi.beanbook.app.plugins.UpdateInterval
import io.github.pintofi.beanbook.app.plugins.UpdateSettings
import io.github.pintofi.beanbook.app.plugins.UpdateWorker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The install job as Android runs it: queued with its constraints, started with no Beanbook screen in front,
 * asking the sources, and ending. **Uses the network** (the check asks PyPI and Chaquopy's index), and nothing
 * is installed unless something fetched here is older than upstream, in which case it is updated for real.
 */
@RunWith(AndroidJUnit4::class)
class UpdateInstallWorkerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as BeancountApplication
    private val settings: UpdateSettings get() = app.updateSettings
    private val work get() = WorkManager.getInstance(context)

    @Before
    fun clean() {
        work.cancelAllWork().result.get()
    }

    @After
    fun restore() {
        settings.saveInterval(UpdateInterval.OFF)
        UpdateWorker.apply(context, settings)
        work.cancelAllWork().result.get()
    }

    private fun finalState(): WorkInfo.State {
        repeat(120) {
            val state = work.getWorkInfosForUniqueWork(UpdateInstallWorker.WORK_NAME).get().firstOrNull()?.state
            if (state != null && state.isFinished) return state
            Thread.sleep(1_000)
        }
        return work.getWorkInfosForUniqueWork(UpdateInstallWorker.WORK_NAME).get().first().state
    }

    @Test
    fun withBothSwitchesOnTheJobRunsInTheBackgroundAndEnds() {
        settings.saveInterval(UpdateInterval.WEEKLY)
        settings.saveAutoPlugins(true)
        settings.saveAutoPackages(true)
        UpdateInstallWorker.enqueue(context)
        assertEquals(WorkInfo.State.SUCCEEDED, finalState())
    }

    @Test
    fun withTheSwitchesOffTheJobDoesNothingAndEnds() {
        settings.saveInterval(UpdateInterval.WEEKLY)
        UpdateInstallWorker.enqueue(context)
        assertEquals(WorkInfo.State.SUCCEEDED, finalState())
    }

    @Test
    fun turningTheSwitchesOffCancelsAQueuedInstall() {
        settings.saveInterval(UpdateInterval.WEEKLY)
        settings.saveAutoPlugins(true)
        UpdateInstallWorker.enqueue(context)
        settings.saveAutoPlugins(false)
        UpdateWorker.apply(context, settings)
        val infos = work.getWorkInfosForUniqueWork(UpdateInstallWorker.WORK_NAME).get()
        assertTrue(infos.all { it.state == WorkInfo.State.CANCELLED || it.state.isFinished })
        assertFalse(infos.any { it.state == WorkInfo.State.ENQUEUED })
    }

    /**
     * The whole path with nothing in front: a plugin installed at an older version than PyPI has is updated by
     * the job, the version it replaced is kept, and no trial note is left. This runs the engine probe and the
     * restart marker without an activity, which is how the job runs for real. Needs PyPI to still offer a newer
     * version of `beancount-reds-plugins` with the same files and no new requirement.
     */
    @Test
    fun anOlderPluginIsUpdatedByTheJobAndTheEarlierVersionIsKept() {
        val id = "reds.zerosum"
        val state = app.catalogueState
        val version = File(state.root, "$id/installed-version")
        try {
            state.request(id)
            repeat(120) { if (!version.isFile) Thread.sleep(1_000) }
            assertTrue("the plugin did not install: ${state.message.value}", version.isFile)
            version.writeText("0.1.0")
            settings.saveInterval(UpdateInterval.WEEKLY)
            settings.saveAutoPlugins(true)
            UpdateInstallWorker.enqueue(context)
            assertEquals(WorkInfo.State.SUCCEEDED, finalState())

            assertNotEquals("the job did not update it", "0.1.0", version.readText().trim())
            assertFalse("the trial note was left", File(state.root, ".$id-trial").exists())
            assertEquals("0.1.0", File(state.root, ".$id-previous/installed-version").readText().trim())
        } finally {
            CatalogueInstaller(state.root).remove(id)
        }
    }

    private fun waitUntil(what: String, check: () -> Boolean) {
        repeat(120) { if (!check()) Thread.sleep(1_000) }
        assertTrue(what, check())
    }

    /**
     * The package path with nothing in front: `tabulate` is fetched, made to look like an older version, and
     * the job updates it from PyPI, which switches the packages, restarts the engine and proves the new ones
     * import, all with no activity. The earlier version is kept, and is gone back to by itself. Needs PyPI to still offer
     * a pure-Python `tabulate` wheel newer than 0.1.0.
     */
    @Test
    fun olderPackagesAreUpdatedByTheJobAndCanGoBackOnTheirOwn() {
        val packages = app.packagesState
        val root = packages.root
        try {
            packages.request("tabulate")
            waitUntil("it did not resolve") { packages.status.value is PackagesStatus.Confirming }
            packages.confirm()
            waitUntil("it did not install: ${packages.message.value}") {
                packages.status.value is PackagesStatus.Idle && root.listFiles().orEmpty().any { it.name.startsWith("tabulate-") }
            }
            val dist = root.listFiles().orEmpty().first { it.name.startsWith("tabulate-") && it.name.endsWith(".dist-info") }
            val installedVersion = dist.name.removePrefix("tabulate-").removeSuffix(".dist-info")
            val old = File(root, "tabulate-0.1.0.dist-info")
            assertTrue(dist.renameTo(old))
            val metadata = File(old, "METADATA")
            metadata.writeText(metadata.readLines().joinToString("\n") { if (it.startsWith("Version:")) "Version: 0.1.0" else it })

            settings.saveInterval(UpdateInterval.WEEKLY)
            settings.saveAutoPackages(true)
            UpdateInstallWorker.enqueue(context)
            assertEquals(WorkInfo.State.SUCCEEDED, finalState())

            assertTrue("the job did not update it", File(root, "tabulate-$installedVersion.dist-info").isDirectory)
            assertFalse(old.exists())
            packages.refresh()
            waitUntil("the earlier version was not kept") { packages.kept.value["tabulate"] == "0.1.0" }
            assertFalse("the whole-set copy should be freed once proved", packages.canGoBack.value)

            // Going back to it, on its own: the earlier files return, the newer ones go, nothing is downloaded.
            packages.goBackOne("tabulate")
            waitUntil("it did not go back: ${packages.message.value}") {
                packages.status.value is PackagesStatus.Idle && File(root, "tabulate-0.1.0.dist-info").isDirectory
            }
            assertFalse(File(root, "tabulate-$installedVersion.dist-info").exists())
            assertEquals("Went back to tabulate 0.1.0.", packages.message.value)
            packages.refresh()
            waitUntil("the kept copy should be used up") { packages.kept.value.isEmpty() }
        } finally {
            packages.removeAll()
        }
    }
}
