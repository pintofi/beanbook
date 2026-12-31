package io.github.pintofi.beanbook.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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
            // Wired as BackupScreen does it, on a page long enough to scroll.
            var sliding by remember { mutableStateOf(false) }
            Column(Modifier.verticalScroll(rememberScrollState(), enabled = !sliding)) {
                KeepBackups(ScheduleKeep(current, { set += it }) { going }) { sliding = it }
                Spacer(Modifier.height(2000.dp))
            }
        }
    }

    private fun slideTo(value: Int) = compose.onNodeWithContentDescription("Backups to keep")
        .performSemanticsAction(SemanticsActions.SetProgress) { it(value.toFloat()) }

    private fun awaitQuestion() = compose.waitUntil {
        compose.onAllNodes(hasText("old.bcaz")).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun aDragThatStartsUpwardsStillMovesTheThumb() {
        show(12)
        compose.onNodeWithContentDescription("Backups to keep").performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -12f)) }
            repeat(20) { moveBy(Offset(12f, 0f)) }
            up()
        }
        compose.waitUntil { set.size == 1 }
    }

    @Test fun theThumbFollowsASmallMoveOfTheFinger() {
        show(12)
        val slider = compose.onNodeWithContentDescription("Backups to keep")
        // Well inside the distance Android usually waits before it calls a touch a drag.
        slider.performTouchInput {
            down(center)
            moveBy(Offset(6.dp.toPx(), 0f))
        }
        compose.onNodeWithText("12").assertDoesNotExist()
        slider.performTouchInput { up() }
        compose.waitUntil { set.size == 1 }
    }

    @Test fun anyNumberCanBeSet() {
        show(12)
        slideTo(13)
        compose.waitUntil { set.size == 1 }
        compose.onNodeWithText("13").assertIsDisplayed()
        assertEquals(listOf<Int?>(13), set)
    }

    @Test fun onePastTheLargestIsAll() {
        show(100)
        slideTo(101)
        compose.onNodeWithText("All").assertIsDisplayed()
        assertEquals(listOf<Int?>(null), set)
    }

    @Test fun cancellingTheQuestionKeepsTheOldNumber() {
        show(5, going = listOf("old.bcaz"))
        slideTo(4)
        awaitQuestion()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("5").assertIsDisplayed()
        assertEquals(emptyList<Int?>(), set)
    }

    @Test fun confirmingSetsTheNumber() {
        show(5, going = listOf("old.bcaz"))
        slideTo(4)
        awaitQuestion()
        compose.onNodeWithText("Keep 4").performClick()
        assertEquals(listOf<Int?>(4), set)
    }
}
