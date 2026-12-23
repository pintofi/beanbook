package io.github.pintofi.beanbook.benchmark

import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import org.junit.Test

/**
 * Cold start, and frames while the first page is scrolled. Times whatever ledger the installed build already
 * has, so set one up in it first; with none it times the welcome page.
 */
class StartupBenchmark {
    @get:Rule val benchmark = MacrobenchmarkRule()

    @Test fun coldStart() = benchmark.measureRepeated(
        packageName = APP,
        metrics = listOf(StartupTimingMetric()),
        iterations = RUNS,
        startupMode = StartupMode.COLD,
    ) {
        pressHome()
        startActivityAndWait()
    }

    @Test fun scrollFrames() = benchmark.measureRepeated(
        packageName = APP,
        metrics = listOf(FrameTimingMetric()),
        iterations = RUNS,
        startupMode = StartupMode.WARM,
        setupBlock = { startActivityAndWait() },
    ) {
        val x = device.displayWidth / 2
        val low = device.displayHeight * 3 / 4
        val high = device.displayHeight / 4
        repeat(SWIPES) { device.swipe(x, low, x, high, SWIPE_STEPS) }
    }

    private companion object {
        const val APP = "io.github.pintofi.beanbook.expert.benchmark"
        const val RUNS = 10
        const val SWIPES = 3
        const val SWIPE_STEPS = 20
    }
}
