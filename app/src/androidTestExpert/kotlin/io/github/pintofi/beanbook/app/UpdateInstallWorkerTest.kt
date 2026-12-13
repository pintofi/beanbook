package io.github.pintofi.beanbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import io.github.pintofi.beanbook.app.plugins.UpdateInstallWorker
import io.github.pintofi.beanbook.app.plugins.UpdateInterval
import io.github.pintofi.beanbook.app.plugins.UpdateSettings
import io.github.pintofi.beanbook.app.plugins.UpdateWorker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
