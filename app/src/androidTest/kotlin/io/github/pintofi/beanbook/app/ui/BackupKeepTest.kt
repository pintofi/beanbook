package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The limit on scheduled backups: any number, and a question before anything is marked for deletion. */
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

    @Test fun eachStepSetsTheNextNumber() {
        show(12)
        compose.onNodeWithContentDescription("Keep more").performClick()
        compose.waitUntil { set.size == 1 }
        compose.onNodeWithText("13").assertIsDisplayed()
        assertEquals(listOf<Int?>(13), set)
    }

    @Test fun onePastTheLargestIsAll() {
        show(100)
        compose.onNodeWithContentDescription("Keep more").performClick()
        compose.onNodeWithText("All").assertIsDisplayed()
        compose.onNodeWithContentDescription("Keep more").assertIsNotEnabled()
        assertEquals(listOf<Int?>(null), set)
    }

    @Test fun cancellingTheQuestionKeepsTheOldNumber() {
        show(5, going = listOf("old.bcaz"))
        compose.onNodeWithContentDescription("Keep fewer").performClick()
        compose.waitUntil { compose.onAllNodes(androidx.compose.ui.test.hasText("old.bcaz"))
            .fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("5").assertIsDisplayed()
        assertEquals(emptyList<Int?>(), set)
    }

    @Test fun confirmingSetsTheNumber() {
        show(5, going = listOf("old.bcaz"))
        compose.onNodeWithContentDescription("Keep fewer").performClick()
        compose.waitUntil { compose.onAllNodes(androidx.compose.ui.test.hasText("old.bcaz"))
            .fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Keep 4").performClick()
        assertEquals(listOf<Int?>(4), set)
    }
}
