package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.grantNotifications
import io.github.pintofi.beanbook.core.data.DueReminder
import io.github.pintofi.beanbook.core.domain.EntryTemplate
import io.github.pintofi.beanbook.core.domain.ReminderWindow
import io.github.pintofi.beanbook.core.domain.Repeat
import io.github.pintofi.beanbook.core.domain.RepeatUnit
import io.github.pintofi.beanbook.core.domain.TemplatePosting
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Setting a reminder on a template, and the Home card that lists what is due. */
@RunWith(AndroidJUnit4::class)
class RemindersUiTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val rent = EntryTemplate(
        name = "Rent",
        currency = "EUR",
        postings = listOf(TemplatePosting("Expenses:Rent"), TemplatePosting("Assets:Bank")),
    )

    @Before fun allow() = grantNotifications()

    private var saved: Repeat? = null
    private var saves = 0
    private var dismissed = false

    private fun dialog(existing: Repeat? = null) {
        saved = null
        saves = 0
        compose.setContent {
            MaterialTheme {
                RepeatDialog(
                    "Rent", existing, onSave = { saved = it; saves++ }, onDismiss = { dismissed = true },
                    askForNotifications = false,
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun theQuickChoicesAreOfferedAndTheFirstIsChosen() {
        dialog()
        compose.onNodeWithText("Every month").assertIsDisplayed()
        compose.onNodeWithText("Every 3 months").assertIsDisplayed()
        compose.onNodeWithText("Every 6 months").assertIsDisplayed()
        compose.onNodeWithText("Every year").assertIsDisplayed()
        compose.onNodeWithText("Custom").assertIsDisplayed()
        compose.onNodeWithText("Remind me").performClick()
        assertEquals(RepeatUnit.MONTHS, saved?.unit)
        assertEquals(1, saved?.every)
        assertEquals(LocalDate.now(), saved?.first)
    }

    @Test fun everySixMonthsIsSaved() {
        dialog()
        compose.onNodeWithText("Every 6 months").performClick()
        compose.onNodeWithText("Remind me").performClick()
        assertEquals(RepeatUnit.MONTHS to 6, saved?.let { it.unit to it.every })
    }

    @Test fun aCustomIntervalOfDaysIsSaved() {
        dialog()
        compose.onNodeWithText("Custom").performClick()
        compose.onNodeWithText("Every").performTextClearance()
        compose.onNodeWithText("Every").performTextInput("10")
        compose.onNodeWithText("Every 10 days").performClick()
        compose.onNodeWithText("Remind me").performClick()
        assertEquals(RepeatUnit.DAYS to 10, saved?.let { it.unit to it.every })
    }

    @Test fun aWeekCountOverTheLimitIsNotTaken() {
        dialog()
        compose.onNodeWithText("Custom").performClick()
        compose.onNodeWithText("Every 10 weeks").performClick()
        compose.onNodeWithText("Every").performTextClearance()
        compose.onNodeWithText("Every").performTextInput("53")
        compose.onNodeWithText("Remind me").performClick()
        // 53 is outside 1 to 52, so the box kept its last good number; it never saves a reminder of 53 weeks.
        assertTrue(saved == null || saved!!.every in 1..52)
    }

    @Test fun aDayBeforeTodayIsRefusedAndTheNextDatesAreShown() {
        dialog()
        compose.onNodeWithText("Remind me").assertIsDisplayed()
        compose.onNodeWithText("First due").performTextClearance()
        compose.onNodeWithText("First due").performTextInput("2020-01-01")
        compose.onNodeWithText("Pick a day from today on.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Remind me").assertIsNotEnabled()
    }

    @Test fun anExistingReminderCanBeStopped() {
        dialog(Repeat(RepeatUnit.MONTHS, 1, LocalDate.now().plusDays(3)))
        compose.onNodeWithText("Stop reminding").performScrollTo().performClick()
        assertEquals(1, saves)
        assertNull(saved)
    }

    private val firstDay = reminderDate(LocalDate.parse("2027-01-01"))

    private fun due(vararg days: Long) =
        DueReminder("p", rent, days.map { LocalDate.parse("2027-01-01").plusDays(it) })

    private var entered: DueReminder? = null
    private var done: Pair<DueReminder, Boolean>? = null

    private fun card(reminders: List<DueReminder>, titles: Map<String, String> = emptyMap()) {
        entered = null
        done = null
        compose.setContent {
            MaterialTheme {
                DueEntriesCard(reminders, titles, onEnter = { entered = it }, onMarkDone = { r, all -> done = r to all })
            }
        }
        compose.waitForIdle()
    }

    @Test fun nothingDueShowsNothing() {
        card(emptyList())
        compose.onNodeWithText("Due").assertDoesNotExist()
    }

    @Test fun aDueEntryCanBeEntered() {
        card(listOf(due(0)))
        compose.onNodeWithText("Rent").assertIsDisplayed()
        compose.onNodeWithContentDescription("Enter Rent, due $firstDay").performClick()
        assertEquals("Rent", entered?.template?.name)
    }

    @Test fun markDoneWithOneWaitingIsImmediate() {
        card(listOf(due(0)))
        compose.onNodeWithContentDescription("Mark Rent for $firstDay done without entering it").performClick()
        assertEquals(false, done?.second)
    }

    @Test fun markDoneWithSeveralWaitingAsksWhetherToMarkAll() {
        card(listOf(due(0, 31, 59)))
        compose.onNodeWithText("2 more after this one").assertIsDisplayed()
        compose.onNodeWithContentDescription("Mark Rent for $firstDay done without entering it").performClick()
        compose.onNodeWithText("Mark all 3").performClick()
        assertEquals(true, done?.second)
    }

    @Test fun theProjectIsNamedWhenThereIsMoreThanOne() {
        card(listOf(due(0)), mapOf("p" to "Household"))
        compose.onNodeWithText("In Household").assertIsDisplayed()
    }

    private var sectionSaved: EntryTemplate? = null
    private var sectionDeleted: String? = null

    private fun section(templates: List<EntryTemplate>) {
        sectionSaved = null
        sectionDeleted = null
        compose.setContent {
            MaterialTheme {
                TemplatesSectionContent(templates, onSave = { sectionSaved = it }, onDelete = { sectionDeleted = it })
            }
        }
        compose.waitForIdle()
    }

    @Test fun theTemplatesPageSaysWhenThereAreNone() {
        section(emptyList())
        compose.onNodeWithText("No templates yet", substring = true).assertIsDisplayed()
    }

    @Test fun theTemplatesPageListsEachTemplateWithItsReminder() {
        val monthly = Repeat(RepeatUnit.MONTHS, 1, LocalDate.parse("2027-01-01"))
        section(listOf(rent.copy(repeat = monthly), rent.copy(name = "Gym")))
        compose.onNodeWithText("Rent").assertIsDisplayed()
        compose.onNodeWithText("Gym").assertIsDisplayed()
        compose.onNodeWithContentDescription("Change the reminder for Rent, Every month").assertIsDisplayed()
        compose.onNodeWithContentDescription("Set a reminder for Gym").assertIsDisplayed()
    }

    @Test fun aReminderIsSetFromTheTemplatesPage() {
        section(listOf(rent))
        compose.onNodeWithContentDescription("Set a reminder for Rent").performClick()
        compose.onNodeWithText("Every 3 months").performClick()
        compose.onNodeWithText("Remind me").performClick()
        assertEquals(3, sectionSaved?.repeat?.every)
        assertEquals("Rent", sectionSaved?.name)
    }

    @Test fun aTemplateIsDeletedFromTheTemplatesPage() {
        section(listOf(rent))
        compose.onNodeWithContentDescription("Delete the template Rent").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertEquals("Rent", sectionDeleted)
    }

    private var hours: ReminderWindow? = null

    private fun hoursDialog(window: ReminderWindow = ReminderWindow()) {
        hours = null
        compose.setContent {
            MaterialTheme { ReminderHoursDialog(window, onSave = { hours = it }, onDismiss = {}) }
        }
        compose.waitForIdle()
    }

    @Test fun theHoursDialogSavesAnOvernightWindowAndSaysSo() {
        hoursDialog()
        compose.onNodeWithText("From hour (0 to 23)").performTextClearance()
        compose.onNodeWithText("From hour (0 to 23)").performTextInput("22")
        compose.onNodeWithText("Until hour (1 to 24)").performTextClearance()
        compose.onNodeWithText("Until hour (1 to 24)").performTextInput("6")
        compose.onNodeWithText("Overnight", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Save hours").performClick()
        assertEquals(ReminderWindow(22, 6), hours)
    }

    @Test fun theHoursDialogRefusesTwoEqualHours() {
        hoursDialog(ReminderWindow(8, 22))
        compose.onNodeWithText("Until hour (1 to 24)").performTextClearance()
        compose.onNodeWithText("Until hour (1 to 24)").performTextInput("8")
        compose.onNodeWithText("Choose two different hours.").assertIsDisplayed()
        compose.onNodeWithText("Save hours").assertIsNotEnabled()
    }
}
