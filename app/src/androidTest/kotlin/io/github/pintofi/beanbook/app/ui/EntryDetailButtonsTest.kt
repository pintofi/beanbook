package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.JournalEntry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** View and Share beside a linked document are a clear gap apart, not touching. */
@RunWith(AndroidJUnit4::class)
class EntryDetailButtonsTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun viewAndShareDoNotTouch() {
        val entry = JournalEntry(
            date = "2026-09-12", flag = "*", payee = "Corner grocer", narration = "Weekly shop",
            tags = emptyList(), links = emptyList(), postings = emptyList(), file = null, line = null,
            metadata = mapOf("document" to "documents/receipt.pdf"),
        )
        compose.setContent {
            MaterialTheme {
                EntryDetailScreen(
                    entry = entry,
                    onClone = {},
                    onClose = {},
                    onOpenDocument = {},
                    fileForDocument = { File(it) },
                )
            }
        }
        val view = compose.onNodeWithContentDescription("View receipt.pdf").getUnclippedBoundsInRoot()
        val share = compose.onNodeWithContentDescription("Share receipt.pdf").getUnclippedBoundsInRoot()
        assertTrue("View and Share are ${share.left - view.right} apart", share.left - view.right >= 8.dp)
    }
}
