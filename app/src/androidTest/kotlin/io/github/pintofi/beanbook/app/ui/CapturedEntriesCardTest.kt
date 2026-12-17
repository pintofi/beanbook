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

/** The Home card for bank messages that were read. */
@RunWith(AndroidJUnit4::class)
class CapturedEntriesCardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val item = CapturedEntry(
        "a1", "home", 1_800_000_000_000L, "HDFC UPI", Direction.OUT, "INR", "Assets:Bank", BigDecimal("450.00"),
        "zomato@upi", LocalDate.of(2026, 12, 12),
    )

    @Test fun eachWaitingMessageHasItsFieldsAndAnAddAndADismissButton() {
        val added = mutableListOf<String>()
        val dismissed = mutableListOf<String>()
        compose.setContent {
            CapturedEntriesCard(
                listOf(item, item.copy(id = "a2", payee = null)), mapOf("home" to "Household"),
                onAdd = { added += it.id }, onDismiss = { dismissed += it.id },
            )
        }
        compose.onNodeWithText("Ready to add").assertIsDisplayed()
        compose.onNodeWithText("zomato@upi").assertIsDisplayed()
        compose.onNodeWithText("HDFC UPI").assertIsDisplayed()
        assertEquals(2, compose.onAllNodesWithText("450.00 INR", substring = true).fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Add the entry read from the bank message of zomato@upi").performClick()
        compose.onNodeWithContentDescription("Dismiss the bank message of HDFC UPI without adding it").performClick()
        assertEquals(listOf("a1"), added)
        assertEquals(listOf("a2"), dismissed)
    }

    @Test fun nothingWaitingShowsNothing() {
        compose.setContent { CapturedEntriesCard(emptyList(), emptyMap(), onAdd = {}, onDismiss = {}) }
        compose.onNodeWithText("Ready to add").assertDoesNotExist()
    }
}
