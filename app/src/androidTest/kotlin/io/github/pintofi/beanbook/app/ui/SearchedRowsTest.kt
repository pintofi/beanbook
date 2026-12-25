package io.github.pintofi.beanbook.app.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

/** A long journal is searched off the main thread; what it shows must still follow the search. */
class SearchedRowsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aLongListFollowsTheSearch() {
        var query by mutableStateOf("first")
        compose.setContent { Text(rememberSearched(LONG, query) { "found $query" }) }
        compose.onNodeWithText("found first").assertExists()

        query = "second"

        compose.waitUntil(WAIT_MS) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("found second")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val LONG = 25_000
        const val WAIT_MS = 5_000L
    }
}
