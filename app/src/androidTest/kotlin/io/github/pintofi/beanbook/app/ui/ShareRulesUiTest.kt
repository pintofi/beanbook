package io.github.pintofi.beanbook.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.ShareRuleSet
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A share rule goes only once the person has said so. */
@RunWith(AndroidJUnit4::class)
class ShareRulesUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aRuleIsDeletedOnlyAfterTheQuestion() {
        var set by mutableStateOf(ShareRuleSet(rules = listOf(ShareRule("coffee", "Expenses:Food"))))
        compose.setContent { MaterialTheme { ShareRulesSection(set) { set = it } } }
        compose.onNodeWithContentDescription("More for Text containing “coffee”").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertEquals(1, set.rules.size)
        compose.onNodeWithText("Delete the rule for coffee?").assertIsDisplayed()
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(0, set.rules.size)
    }

    @Test fun theMenuStillEditsWhileAllRulesAreOff() {
        val set = ShareRuleSet(enabled = false, rules = listOf(ShareRule("coffee", "Expenses:Food")))
        compose.setContent { MaterialTheme { ShareRulesSection(set) {} } }
        compose.onNodeWithContentDescription("More for Text containing “coffee”").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("When the text contains").assertIsDisplayed()
    }
}
