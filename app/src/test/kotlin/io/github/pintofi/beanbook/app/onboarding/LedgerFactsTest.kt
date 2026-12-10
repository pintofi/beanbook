package io.github.pintofi.beanbook.app.onboarding

import java.io.File
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class LedgerFactsTest {
    private fun setup() = NewLedgerSetup(File.createTempFile("setup", ".json").also { it.delete() })

    @Test fun factsArriveForTheLedgerThatFinished() {
        val s = setup()
        s.finished("a", "Imported A.")
        assertTrue((s.creation.value as Creation.Done).factsPending)
        s.factsRead("a", LedgerFacts(3, 10, 4, 0))
        val done = s.creation.value as Creation.Done
        assertEquals(LedgerFacts(3, 10, 4, 0), done.facts)
        assertFalse(done.factsPending)
    }

    @Test fun anAnswerForAnotherLedgerIsIgnored() {
        val s = setup()
        s.finished("a", "Imported A.")
        s.factsRead("b", LedgerFacts(1, 1, 1, 1))
        assertNull((s.creation.value as Creation.Done).facts)
    }

    @Test fun aFailedReadLeavesNoFactsAndStopsWaiting() {
        val s = setup()
        s.finished("a", "Imported A.")
        s.factsRead("a", null)
        val done = s.creation.value as Creation.Done
        assertNull(done.facts)
        assertFalse(done.factsPending)
    }
}
