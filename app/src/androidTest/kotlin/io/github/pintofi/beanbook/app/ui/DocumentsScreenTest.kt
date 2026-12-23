package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.domain.CapturedPages
import io.github.pintofi.beanbook.core.domain.DocumentRow
import io.github.pintofi.beanbook.core.domain.DocumentStatus
import io.github.pintofi.beanbook.core.domain.LedgerVocabulary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The scan button's second half, and the menu each document has in Organize. */
@RunWith(AndroidJUnit4::class)
class DocumentsScreenTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val deleted = mutableListOf<String>()

    private fun open(mode: DocumentsMode, hasCamera: Boolean, vararg documents: DocumentRow) {
        compose.setContent {
            MaterialTheme {
                DocumentsScreen(
                    capture = DocumentCaptureHandle(
                        pages = CapturedPages(),
                        captureFile = { java.io.File("unused") },
                        onCapture = {},
                        onRotate = {},
                        onMove = { _, _ -> },
                        onRemovePage = {},
                        onFile = { _, _, _ -> },
                    ),
                    documents = documents.toList(),
                    vocabulary = LedgerVocabulary(
                        accounts = listOf("Expenses:Food"),
                        payees = emptyList(),
                        narrations = emptyList(),
                        currencies = listOf("USD"),
                        tags = emptyList(),
                    ),
                    onSave = { _, _ -> },
                    onDiscard = {},
                    onRefile = { _, _, _ -> },
                    onUnlink = { _, _ -> },
                    onDeleteFile = { deleted += it },
                    onShare = {},
                    hasCamera = hasCamera,
                    mode = mode,
                )
            }
        }
    }

    @Test fun attachingAFileIsInTheScanButtonsMenu() {
        open(DocumentsMode.ADD, hasCamera = true)
        compose.onNodeWithText("Scan pages").assertIsDisplayed()
        compose.onNodeWithContentDescription("More ways to add a document").performClick()
        compose.onNodeWithContentDescription("Attach a file from this phone").assertIsDisplayed()
    }

    @Test fun withoutTheCameraAttachingAFileIsInTheOpen() {
        open(DocumentsMode.ADD, hasCamera = false)
        compose.onNodeWithContentDescription("Attach a file from this phone").assertIsDisplayed()
    }

    @Test fun deletingFromTheMenuStillAsksFirst() {
        val path = "documents/stray.pdf"
        open(DocumentsMode.ORGANIZE, hasCamera = false, DocumentRow(path = path, status = DocumentStatus.UNFILED))
        compose.onNodeWithContentDescription("More actions for $path").performClick()
        compose.onNodeWithContentDescription("Delete the file $path").performClick()
        compose.onNodeWithText("Delete this file?").assertIsDisplayed()
        assertEquals(emptyList<String>(), deleted)
        compose.onNodeWithText("Delete the file").performClick()
        assertEquals(listOf(path), deleted)
    }

    @Test fun aDocumentWithNoFileOffersNoDelete() {
        val path = "documents/gone.pdf"
        open(
            DocumentsMode.ORGANIZE,
            hasCamera = false,
            DocumentRow(path = path, status = DocumentStatus.MISSING, account = "Expenses:Food"),
        )
        compose.onNodeWithContentDescription("More actions for $path").performClick()
        compose.onNodeWithContentDescription("Share $path").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete the file $path").assertDoesNotExist()
    }
}
