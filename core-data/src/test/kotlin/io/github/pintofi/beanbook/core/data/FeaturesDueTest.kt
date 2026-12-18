package io.github.pintofi.beanbook.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeaturesDueTest {
    @Test fun noPageShowsNothing() = assertNull(WhatsNew.featuresDue(null, "1.0.8", "1.1.0"))

    @Test fun pageNewerThanTheInstalledVersionWaits() = assertNull(WhatsNew.featuresDue("1.2.0", "1.1.0", "1.1.5"))

    @Test fun updateOverThePageShowsIt() = assertEquals("1.1.0", WhatsNew.featuresDue("1.1.0", "1.0.8", "1.1.0"))

    @Test fun alreadySeenNeverRepeats() {
        assertNull(WhatsNew.featuresDue("1.1.0", "1.1.0", "1.1.1"))
        assertNull(WhatsNew.featuresDue("1.1.0", "1.1.3", "1.1.4"))
    }

    @Test fun patchInsideTheMinorAfterTheSeenPageShowsNothing() =
        assertNull(WhatsNew.featuresDue("1.1.0", "1.1.0", "1.1.2"))

    @Test fun jumpFromOldVersionToAPatchOfThePageMinorShowsIt() =
        assertEquals("1.1.0", WhatsNew.featuresDue("1.1.0", "1.0.8", "1.1.2"))

    @Test fun aStalePageNeverShowsInALaterMinor() = assertNull(WhatsNew.featuresDue("1.1.0", "1.0.8", "1.2.0"))

    @Test fun theSameVersionAgainShowsNothing() = assertNull(WhatsNew.featuresDue("1.1.0", "1.1.0", "1.1.0"))

    @Test fun noRecordShowsOnceForAnUpdate() = assertEquals("1.1.0", WhatsNew.featuresDue("1.1.0", null, "1.1.0"))
}
