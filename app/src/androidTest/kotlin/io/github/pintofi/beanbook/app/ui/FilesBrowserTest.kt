package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.app.engine.EditorChecks
import io.github.pintofi.beanbook.core.data.FolderEntry
import io.github.pintofi.beanbook.core.domain.LedgerError
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Files page as a folder browser: what it lists, how it moves, and how a file that is not Beancount is edited. */
@RunWith(AndroidJUnit4::class)
class FilesBrowserTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun entry(path: String, folder: Boolean = false, size: Long = 12) =
        FolderEntry(path.substringAfterLast('/'), path, folder, size, 1_700_000_000_000)

    private val top = FolderView(
        "",
        listOf(
            FolderRow(entry("files", folder = true)),
            FolderRow(entry("main.beancount"), isMain = true, mirror = MirrorBadge.MIRRORED),
            FolderRow(entry("notes.txt"), mirror = MirrorBadge.NOT_YET),
        ),
    )
    private val files = FolderView(
        "files",
        listOf(
            FolderRow(entry("files/beangrow.pbtxt"), mirror = MirrorBadge.NOT_YET),
            FolderRow(entry("files/accounts.beancount"), readByLedger = true, mirror = MirrorBadge.MIRRORED),
        ),
    )

    private val shown = mutableListOf<String>()
    private val opened = mutableListOf<String>()

    private fun show(
        state: EditorState = EditorState.Idle,
        folders: Map<String, FolderView> = mapOf("" to top, "files" to files),
        text: String? = null,
    ) {
        compose.setContent {
            MaterialTheme {
                var path by rememberSaveable { mutableStateOf("") }
                RawEditorScreen(
                    state = state,
                    errors = emptyList(),
                    message = text,
                    onOpen = { opened += it.relativePath },
                    onClose = {},
                    onTextChanged = {},
                    onSave = {},
                    onDiscardDraft = {},
                    folder = folders[path] ?: FolderView(path, emptyList(), gone = true),
                    onShowFolder = { shown += it; path = it },
                )
            }
        }
    }

    @Test fun theTopListsFoldersFirstWithWhatIsKnownAboutEachFile() {
        show()

        compose.onNodeWithText("Ledger folder").assertIsDisplayed()
        compose.onNodeWithText("files").assertIsDisplayed()
        compose.onNodeWithText("main.beancount").assertIsDisplayed()
        compose.onAllNodesWithText("12 B", substring = true)[0].assertIsDisplayed()
        compose.onAllNodesWithText("Main file", substring = true)[0].assertIsDisplayed()
        compose.onAllNodesWithText("Changed since last mirrored", substring = true)[0].assertIsDisplayed()
    }

    @Test fun aFolderOpensAndTheBreadcrumbGoesBack() {
        show()

        compose.onNodeWithContentDescription("Open folder files", substring = true).performClick()
        compose.onNodeWithText("beangrow.pbtxt").assertIsDisplayed()
        compose.onNodeWithText("accounts.beancount").assertIsDisplayed()

        compose.onNodeWithContentDescription("Go to Ledger folder").performClick()
        compose.onNodeWithText("notes.txt").assertIsDisplayed()
        assertEquals("", shown.last())
        assertEquals("files", shown.first { it.isNotEmpty() })
    }

    @Test fun aFileThatIsNotTheLedgersIsListedAndCanBeOpened() {
        show()
        compose.onNodeWithContentDescription("Open folder files", substring = true).performClick()

        compose.onNodeWithContentDescription("Open beangrow.pbtxt", substring = true).performClick()

        assertEquals(listOf("files/beangrow.pbtxt"), opened)
    }

    @Test fun anEmptyFolderSaysSo() {
        show(folders = mapOf("" to FolderView("", emptyList())))

        compose.onNodeWithText("This folder is empty.").assertIsDisplayed()
    }

    @Test fun aFileThatCannotBeEditedShowsItsDetailsAndWhy() {
        show(state = EditorState.Details(entry("files/scan.bin", size = 2_500_000), DetailsReason.NOT_TEXT))

        compose.onNodeWithText("scan.bin").assertIsDisplayed()
        compose.onNodeWithText("Beanbook can't edit this file, because it is not UTF-8 text and saving would change it.").assertIsDisplayed()
        compose.onNodeWithText("Back to the list").assertIsDisplayed()
    }

    @Test fun aFileBeancountDoesNotReadIsEditedWithoutLedgerChecks() {
        var saved = 0
        val file = EditableFile("files/beangrow.pbtxt", "/x/beangrow.pbtxt", 10, ledger = false)
        compose.setContent {
            MaterialTheme {
                RawEditorScreen(
                    state = EditorState.Editing(
                        file, "group { name: \"x\" }", "sha", restoredDraft = false, draftIsStale = false,
                    ),
                    errors = emptyList(),
                    message = null,
                    onOpen = {},
                    onClose = {},
                    onTextChanged = {},
                    onSave = { saved++ },
                    onDiscardDraft = {},
                    // Errors the ledger check would have raised for this text, were it Beancount.
                    checks = EditorChecks(listOf(LedgerError("Invalid token", "files/beangrow.pbtxt", 1, "Syntax"))),
                )
            }
        }

        compose.onNodeWithText("Save").performClick()

        assertEquals("saved at once, with no \"Save with errors?\" question", 1, saved)
        assertEquals(0, compose.onAllNodesWithText("Save with errors?").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Line 1: Invalid token", substring = true).fetchSemanticsNodes().size)
    }
}
