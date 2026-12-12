package io.github.pintofi.beanbook.core.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TourRecordTest {

    @get:Rule val folder = TemporaryFolder()

    private fun record() = TourRecord(File(folder.root, "state"))

    @Test
    fun a_missing_file_is_not_due() = assertFalse(record().isDue())

    @Test
    fun setting_up_makes_it_due_and_closing_it_makes_it_seen() {
        val r = record()
        r.markDue()
        assertTrue(r.isDue())
        r.markSeen()
        assertFalse(r.isDue())
    }

    @Test
    fun a_seen_tour_never_becomes_due_again() {
        val r = record()
        r.markSeen()
        r.markDue()
        assertFalse(r.isDue())
    }

    @Test
    fun a_file_that_is_not_ours_is_not_due() {
        File(folder.root, "state").mkdirs()
        File(folder.root, "state/tour").writeText("\u0000\u0001garbage")
        assertFalse(record().isDue())
    }

    @Test
    fun it_is_one_short_line() {
        record().markDue()
        assertEquals("due\n", File(folder.root, "state/tour").readText())
    }
}
