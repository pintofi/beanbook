package io.github.pintofi.beanbook.app.reminders

import io.github.pintofi.beanbook.app.OpenPage
import io.github.pintofi.beanbook.core.data.ProjectWorkspace
import io.github.pintofi.beanbook.core.data.TemplateStore
import io.github.pintofi.beanbook.core.domain.EntryTemplate
import io.github.pintofi.beanbook.core.domain.ReminderWindow
import io.github.pintofi.beanbook.core.domain.Repeat
import io.github.pintofi.beanbook.core.domain.RepeatUnit
import io.github.pintofi.beanbook.core.domain.TemplatePosting
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderCheckTest {
    private val root: File = Files.createTempDirectory("reminders").toFile()
    private val workspace = ProjectWorkspace(File(root, "files"))
    private val store = TemplateStore(workspace)
    private val settings = ReminderSettings(File(root, "state"))
    private val check = ReminderCheck(workspace, store, settings)
    private val zone = ZoneId.of("Europe/Berlin")

    @After fun cleanUp() {
        root.deleteRecursively()
    }

    private fun at(text: String) = ZonedDateTime.of(LocalDateTime.parse(text), zone)

    private val postings = listOf(TemplatePosting("Expenses:Rent"), TemplatePosting("Assets:Bank"))

    private fun template(name: String, repeat: Repeat?) = EntryTemplate(name, "EUR", postings, repeat = repeat)

    private fun monthly(first: String) = Repeat(RepeatUnit.MONTHS, 1, LocalDate.parse(first))

    private fun project(vararg templates: EntryTemplate) {
        workspace.createProject("a", title = "a")
        templates.forEach { store.save("a", it) }
    }

    @Test fun `nothing happens when no template has a reminder`() {
        project(template("Rent", null))
        assertEquals(ReminderOutcome.NoReminders, check.run(at("2027-01-01T10:00")))
    }

    @Test fun `a reminder that is not yet due is idle`() {
        project(template("Rent", monthly("2027-02-01")))
        assertEquals(ReminderOutcome.Idle, check.run(at("2027-01-01T10:00")))
    }

    @Test fun `a due reminder posts once a day, inside the hours`() {
        project(template("Rent", monthly("2027-01-01")))
        val now = at("2027-01-01T10:00")
        assertEquals(ReminderOutcome.Post(listOf("Rent"), 1), check.run(now))
        check.noticed(now)
        assertEquals(ReminderOutcome.Idle, check.run(at("2027-01-01T16:00")))
        // The next occurrence is a new notice.
        assertEquals(ReminderOutcome.Post(listOf("Rent"), 1), check.run(at("2027-02-01T09:00")))
    }

    @Test fun `outside the hours it waits for the window to open`() {
        project(template("Rent", monthly("2027-01-01")))
        val outcome = check.run(at("2027-01-01T23:00"))
        assertEquals(ReminderOutcome.Wait(Duration.ofHours(9).plusMinutes(5)), outcome)
    }

    @Test fun `the hours are the person's`() {
        project(template("Rent", monthly("2027-01-01")))
        settings.saveWindow(ReminderWindow.of(22, 6)!!)
        assertTrue(check.run(at("2027-01-01T23:00")) is ReminderOutcome.Post)
        assertTrue(check.run(at("2027-01-01T12:00")) is ReminderOutcome.Wait)
    }

    @Test fun `a clock set back does not hide later notices`() {
        project(template("Rent", monthly("2027-01-01")))
        settings.recordNotified(LocalDate.parse("2030-01-01"))
        val now = at("2027-01-01T10:00")
        assertEquals(ReminderOutcome.Post(listOf("Rent"), 1), check.run(now))
        check.noticed(now)
        assertEquals(ReminderOutcome.Idle, check.run(at("2027-01-01T16:00")))
        assertEquals(ReminderOutcome.Post(listOf("Rent"), 1), check.run(at("2027-02-01T10:00")))
    }

    @Test fun `a notice names at most three templates and counts them all`() {
        project(*listOf("A", "B", "C", "D", "E").map { template(it, monthly("2027-01-01")) }.toTypedArray())
        val post = check.run(at("2027-01-01T10:00")) as ReminderOutcome.Post
        assertEquals(3, post.names.size)
        assertEquals(5, post.total)
    }

    @Test fun `the hours and the last notice are kept, and damage reads as the default`() {
        settings.saveWindow(ReminderWindow.of(9, 18)!!)
        settings.recordNotified(LocalDate.parse("2027-01-05"))
        val again = ReminderSettings(File(root, "state"))
        assertEquals(ReminderWindow(9, 18), again.window)
        assertEquals(LocalDate.parse("2027-01-05"), again.notifiedOn())
        File(root, "state/reminders-window").writeText("nonsense")
        File(root, "state/reminders-notified").writeText("nonsense")
        val damaged = ReminderSettings(File(root, "state"))
        assertEquals(ReminderWindow(), damaged.window)
        assertNull(damaged.notifiedOn())
    }

    @Test fun `a reminder notice opens a page named only DUE`() {
        assertEquals("DUE", OpenPage.known("DUE"))
        assertEquals("DUE", OpenPage.known("DUE#3"))
        assertNull(OpenPage.known("DUE:project"))
        assertNull(OpenPage.known("DUE-x"))
    }
}
