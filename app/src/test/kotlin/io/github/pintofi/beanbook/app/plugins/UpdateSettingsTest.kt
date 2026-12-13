package io.github.pintofi.beanbook.app.plugins

import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateSettingsTest {
    private val dir = createTempDirectory("updates").toFile()

    @Test
    fun missingOrGarbageReadsAsOff() {
        assertEquals(UpdateInterval.OFF, UpdateSettings(dir).interval)
        dir.resolve("plugin-updates").writeText("hourly")
        assertEquals(UpdateInterval.OFF, UpdateSettings(dir).interval)
    }

    @Test
    fun savedIntervalSurvivesRestart() {
        UpdateSettings(dir).saveInterval(UpdateInterval.WEEKLY)
        assertEquals(UpdateInterval.WEEKLY, UpdateSettings(dir).interval)
    }

    @Test
    fun announcedKeysAreReplacedNotAccumulated() {
        val s = UpdateSettings(dir)
        s.recordNotified(setOf("a@1", "b@2"))
        assertEquals(setOf("a@1", "b@2"), s.notified())
        s.recordNotified(setOf("b@3"))
        assertEquals(setOf("b@3"), s.notified())
    }

    @Test
    fun installingByThemselvesIsOffUntilChosenAndNeedsAnInterval() {
        val s = UpdateSettings(dir)
        assertEquals(false, s.autoPlugins)
        assertEquals(false, s.autoPackages)
        s.saveAutoPlugins(true)
        s.saveAutoPackages(true)
        assertEquals("with no interval both stay off", false, UpdateSettings(dir).autoPlugins)
        assertEquals(false, UpdateSettings(dir).autoPackages)
        s.saveInterval(UpdateInterval.MONTHLY)
        s.saveAutoPlugins(true)
        assertEquals(true, UpdateSettings(dir).autoPlugins)
        assertEquals("packages are a switch of their own", false, UpdateSettings(dir).autoPackages)
        s.saveAutoPackages(true)
        assertEquals(true, UpdateSettings(dir).autoPackages)
        assertEquals(UpdateInterval.MONTHLY, UpdateSettings(dir).interval)
        s.saveInterval(UpdateInterval.OFF)
        assertEquals("off takes plugins with it", false, UpdateSettings(dir).autoPlugins)
        assertEquals("off takes packages with it", false, UpdateSettings(dir).autoPackages)
        s.saveInterval(UpdateInterval.DAILY)
        assertEquals("turning checks back on does not bring them back", false, UpdateSettings(dir).autoPlugins)
    }

    @Test
    fun changingTheIntervalKeepsTheSwitches() {
        val s = UpdateSettings(dir)
        s.saveInterval(UpdateInterval.WEEKLY)
        s.saveAutoPackages(true)
        s.saveInterval(UpdateInterval.DAILY)
        assertEquals(true, UpdateSettings(dir).autoPackages)
        assertEquals(false, UpdateSettings(dir).autoPlugins)
    }

    @Test
    fun aSwitchWordWithNoIntervalReadsAsOff() {
        dir.resolve("plugin-updates").writeText("hourly auto-plugins auto-packages")
        assertEquals(false, UpdateSettings(dir).autoPlugins)
        assertEquals(false, UpdateSettings(dir).autoPackages)
    }

    @Test
    fun failedKeysAccumulate() {
        val s = UpdateSettings(dir)
        s.recordFailed("a@1")
        s.recordFailed("b@2")
        assertEquals(setOf("a@1", "b@2"), UpdateSettings(dir).failed())
    }
}
