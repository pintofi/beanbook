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
}
