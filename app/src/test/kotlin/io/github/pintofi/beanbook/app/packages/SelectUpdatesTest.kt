package io.github.pintofi.beanbook.app.packages

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectUpdatesTest {
    private fun update(name: String, from: String?) =
        PackageUpdate(name, from, "2", Wheel(name, "2", "https://files.pythonhosted.org/x.whl", "0".repeat(64), false))

    private val found = listOf(update("a", "1"), update("b", "1"), update("c", null))

    @Test fun nullAppliesEverything() = assertEquals(found, selectUpdates(found, null))

    @Test fun oneKeepsItAndTheNewPackagesItMayNeed() =
        assertEquals(listOf("a", "c"), selectUpdates(found, "a").map { it.name })

    @Test fun anUnknownNameFallsBackToEverything() = assertEquals(found, selectUpdates(found, "zzz"))
}
