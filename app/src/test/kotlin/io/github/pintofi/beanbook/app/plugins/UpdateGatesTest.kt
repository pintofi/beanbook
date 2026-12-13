package io.github.pintofi.beanbook.app.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateGatesTest {
    private fun reason(
        front: Boolean = false,
        keeping: Boolean = false,
        save: Boolean = false,
        script: Boolean = false,
        sharing: Boolean = false,
    ) = UpdateGates.reasonNotToInstall(front, keeping, save, script, sharing)

    @Test
    fun aQuietPhoneInstalls() = assertNull(reason())

    @Test
    fun eachBusyThingStopsAnInstall() {
        assertEquals("Beanbook is open", reason(front = true))
        assertEquals("an install or a save is running", reason(keeping = true))
        assertEquals("a save has not finished", reason(save = true))
        assertEquals("a script is running", reason(script = true))
        assertEquals("Share on Wi-Fi is on", reason(sharing = true))
    }

    @Test
    fun theOpenAppIsReportedFirst() = assertEquals("Beanbook is open", reason(front = true, sharing = true))
}
