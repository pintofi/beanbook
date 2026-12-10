package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.SharedProjectChoice
import io.github.pintofi.beanbook.core.data.ProjectSummary
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The question asked when text is shared and there is more than one project: the person chooses. */
@RunWith(AndroidJUnit4::class)
class SharedProjectChoiceTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val chosen = mutableListOf<String>()
    private var cancelled = 0

    private fun project(id: String, title: String) = ProjectSummary(id, title, File("$id/main.beancount"), 1, 1L, 0L)

    private fun show(forAdd: Boolean = false) = compose.setContent {
        MaterialTheme {
            SharedProjectChoice(
                projects = listOf(project("a", "Household"), project("b", "Cabin")),
                activeId = "b",
                onCancel = { cancelled++ },
                forAdd = forAdd,
                onChoose = { chosen += it },
            )
        }
    }

    @Test fun it_names_the_projects_and_says_which_is_open() {
        show()
        compose.onNodeWithText("Add this to which project?").assertIsDisplayed()
        compose.onNodeWithText("Cabin (open now)").assertIsDisplayed()
        compose.onNodeWithText("Household").assertIsDisplayed()
    }

    @Test fun a_request_to_add_an_entry_asks_in_its_own_words() {
        show(forAdd = true)
        compose.onNodeWithText("Add an entry to which project?").assertIsDisplayed()
    }

    @Test fun choosing_a_project_reports_its_id() {
        show()
        compose.onNodeWithText("Household").performClick()
        assertEquals(listOf("a"), chosen)
    }

    @Test fun cancel_drops_the_share() {
        show()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancelled)
        assertEquals(emptyList<String>(), chosen)
    }
}
