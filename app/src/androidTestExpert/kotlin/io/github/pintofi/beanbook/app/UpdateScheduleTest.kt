package io.github.pintofi.beanbook.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.pintofi.beanbook.app.plugins.UpdateInstallWorker
import io.github.pintofi.beanbook.app.plugins.UpdateInterval
import io.github.pintofi.beanbook.app.plugins.UpdateSettings
import io.github.pintofi.beanbook.app.plugins.UpdateWorker
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The background schedule, on a WorkManager the test drives: what is queued for each choice, and what is not. */
@RunWith(AndroidJUnit4::class)
class UpdateScheduleTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = UpdateSettings(File(context.cacheDir, "schedule-test").apply { deleteRecursively(); mkdirs() })
    private val work get() = WorkManager.getInstance(context)

    @Before fun testDriver() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
    }

    private fun live(name: String) = work.getWorkInfosForUniqueWork(name).get().filter { !it.state.isFinished }

    @Test
    fun weeklyQueuesOneCheckEverySevenDaysWhenOnlineAndTheBatteryIsNotLow() {
        settings.saveInterval(UpdateInterval.WEEKLY)
        UpdateWorker.apply(context, settings)

        val queued = live(UpdateWorker.WORK_NAME).single()
        assertEquals(WorkInfo.State.ENQUEUED, queued.state)
        assertEquals(TimeUnit.DAYS.toMillis(7), queued.periodicityInfo?.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, queued.constraints.requiredNetworkType)
        assertTrue(queued.constraints.requiresBatteryNotLow())
    }

    @Test
    fun askingAgainKeepsTheOneJobAndChangingTheChoiceChangesItsInterval() {
        settings.saveInterval(UpdateInterval.WEEKLY)
        UpdateWorker.apply(context, settings)
        UpdateWorker.apply(context, settings)
        assertEquals(1, live(UpdateWorker.WORK_NAME).size)

        settings.saveInterval(UpdateInterval.DAILY)
        UpdateWorker.apply(context, settings)

        val queued = live(UpdateWorker.WORK_NAME).single()
        assertEquals(TimeUnit.DAYS.toMillis(1), queued.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun offCancelsTheCheck() {
        settings.saveInterval(UpdateInterval.WEEKLY)
        UpdateWorker.apply(context, settings)
        settings.saveInterval(UpdateInterval.OFF)
        UpdateWorker.apply(context, settings)

        assertTrue(live(UpdateWorker.WORK_NAME).isEmpty())
    }

    @Test
    fun theInstallWaitsForAnUnmeteredNetworkAndGoesWhenBothSwitchesAreOff() {
        settings.saveInterval(UpdateInterval.WEEKLY)
        settings.saveAutoPlugins(true)
        UpdateWorker.apply(context, settings)
        UpdateInstallWorker.enqueue(context)
        val install = live(UpdateInstallWorker.WORK_NAME).single()
        assertEquals(NetworkType.UNMETERED, install.constraints.requiredNetworkType)

        settings.saveAutoPlugins(false)
        UpdateWorker.apply(context, settings)

        assertTrue(live(UpdateInstallWorker.WORK_NAME).isEmpty())
        assertEquals("the check itself stays on", 1, live(UpdateWorker.WORK_NAME).size)
    }
}
