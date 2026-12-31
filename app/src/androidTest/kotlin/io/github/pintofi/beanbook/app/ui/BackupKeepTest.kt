package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The limit on scheduled backups: stops five apart, and a question before anything is marked for deletion. */
@RunWith(AndroidJUnit4::class)
class BackupKeepTest {
    @get:Rule val compose = createComposeRule()

    private val set = mutableListOf<Int?>()

    private fun show(current: Int?, going: List<String> = emptyList()) {
        compose.setContent {
            androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState())) {
                KeepBackups(ScheduleKeep(current, { set += it }) { going })
            }
        }
    }

    /** Slides to stop [at]: 0 is 1, then 5, 10 and so on to 100 at 20; 21 is all. */
    private fun slideTo(at: Int) = compose.onNodeWithContentDescription("Backups to keep")
        .performSemanticsAction(SemanticsActions.SetProgress) { it(at.toFloat()) }

    private fun awaitQuestion() = compose.waitUntil {
        compose.onAllNodes(hasText("old.bcaz")).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun aSavedNumberBetweenStopsIsShownAndTheNextStopCanBeSet() {
        show(12)
        compose.onNodeWithText("12").assertIsDisplayed()
        slideTo(3)
        compose.waitUntil { set.size == 1 }
        compose.onNodeWithText("15").assertIsDisplayed()
        assertEquals(listOf<Int?>(15), set)
    }

    @Test fun onePastTheLargestIsAll() {
        show(100)
        slideTo(21)
        compose.onNodeWithText("All").assertIsDisplayed()
        assertEquals(listOf<Int?>(null), set)
    }

    @Test fun cancellingTheQuestionKeepsTheOldNumber() {
        show(5, going = listOf("old.bcaz"))
        slideTo(0)
        awaitQuestion()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("5").assertIsDisplayed()
        assertEquals(emptyList<Int?>(), set)
    }

    @Test fun confirmingSetsTheNumber() {
        show(5, going = listOf("old.bcaz"))
        slideTo(0)
        awaitQuestion()
        compose.onNodeWithText("Keep 1").performClick()
        assertEquals(listOf<Int?>(1), set)
    }
}
