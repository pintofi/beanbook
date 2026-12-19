package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.CapturedEntry
import io.github.pintofi.beanbook.core.domain.Direction
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Home card for bank messages that were read, and the page that lists them all. */
@RunWith(AndroidJUnit4::class)
class CapturedEntriesCardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val item = CapturedEntry(
        "a1", "home", 1_800_000_000_000L, "HDFC UPI", Direction.OUT, "INR", "Assets:Bank", BigDecimal("450.00"),
        "zomato@upi", LocalDate.of(2026, 12, 12),
    )

    @Test fun oneWaitingMessageShowsItsFieldsAndAnAddAndADismissButton() {
        val added = mutableListOf<String>()
        val dismissed = mutableListOf<String>()
        compose.setContent {
            CapturedEntriesCard(
                listOf(item), emptyMap(), onAdd = { added += it.id }, onDismiss = { dismissed += it.id },
                onShowAll = {},
            )
        }
        compose.onNodeWithText("Ready to add").assertIsDisplayed()
        compose.onNodeWithText("zomato@upi").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add the entry read from the bank message of zomato@upi").performClick()
        compose.onNodeWithContentDescription("Dismiss the bank message of zomato@upi without adding it").performClick()
        assertEquals(listOf("a1"), added)
        assertEquals(listOf("a1"), dismissed)
    }

    @Test fun severalWaitingMessagesShowACountAndShowAllInsteadOfARowEach() {
        var shown = 0
        compose.setContent {
            CapturedEntriesCard(
                listOf(item, item.copy(id = "a2", payee = null, receivedAt = item.receivedAt + 1)),
                emptyMap(), onAdd = {}, onDismiss = {}, onShowAll = { shown++ },
            )
        }
        compose.onNodeWithText("2 entries wait to be checked").assertIsDisplayed()
        compose.onNodeWithText("Add").assertDoesNotExist()
        compose.onNodeWithText("Show all").performClick()
        assertEquals(1, shown)
    }

    @Test fun thePageListsEveryMessageWithAddAndDismiss() {
        val order = mutableListOf<String>()
        val dismissed = mutableListOf<String>()
        compose.setContent {
            CapturedEntriesPage(
                listOf(item, item.copy(id = "a2", payee = null)), mapOf("home" to "Household"),
                onAdd = { order += "add ${it.id}" }, onDismiss = { dismissed += it.id }, onClose = { order += "close" },
            )
        }
        assertEquals(2, compose.onAllNodesWithText("450.00 INR", substring = true).fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Add the entry read from the bank message of zomato@upi").performClick()
        compose.onNodeWithContentDescription("Dismiss the bank message of HDFC UPI without adding it").performClick()
        assertEquals(listOf("add a1"), order)
        assertEquals(listOf("a2"), dismissed)
    }

    @Test fun nothingWaitingShowsNothing() {
        compose.setContent { CapturedEntriesCard(emptyList(), emptyMap(), onAdd = {}, onDismiss = {}, onShowAll = {}) }
        compose.onNodeWithText("Ready to add").assertDoesNotExist()
    }
}
