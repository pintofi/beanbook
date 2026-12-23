package io.github.pintofi.beanbook.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pintofi.beanbook.core.data.FileSort
import io.github.pintofi.beanbook.core.data.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Files toolbar: the buttons that act on the folder shown, and the sort menu's choices. */
@RunWith(AndroidJUnit4::class)
class FilesToolbarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val made = mutableListOf<String>()
    private var searched = 0
    private var trash = 0
    private var sort by mutableStateOf(FileSort())

    private fun actions() = FilesActions(
        onCreateFile = { folder, name -> made += "file:$folder/$name" },
        onCreateFolder = { folder, name -> made += "folder:$folder/$name" },
        onDeleteFile = {},
        onDeleteFolder = {},
        onShare = {},
        fileFor = { java.io.File(it) },
        onInclude = {},
        onRun = {},
        onTransferFolder = { _, _, _ -> },
        sort = sort,
        onSort = { sort = it },
        search = { SearchResult(emptyList(), false) },
        onOpenAt = { _, _ -> },
        onTransfer = { _, _, _, _ -> },
        listFolders = { listOf("") },
        trash = emptyList(),
        onShowTrash = {},
        onRestore = {},
        onDeleteForever = {},
        onEmptyTrash = {},
        problem = null,
        onClearProblem = {},
    )

    private fun show(path: String = "files") {
        compose.setContent {
            MaterialTheme {
                FilesToolbar(path, actions(), onOpenTrash = { trash++ }, onOpenSearch = { searched++ })
            }
        }
    }

    @Test fun searchAndTrashAreReachedFromTheToolbar() {
        show()
        compose.onNodeWithContentDescription("Search in files").performClick()
        compose.onNodeWithContentDescription("Trash").performClick()
        assertEquals(1, searched)
        assertEquals(1, trash)
    }

    @Test fun aNewFileAndANewFolderAreMadeInTheFolderShown() {
        compose.setContent { MaterialTheme { NewInFolderMenu("files", actions()) } }
        compose.onNodeWithContentDescription("New file or folder").performClick()
        compose.onNodeWithText("New file").performClick()
        compose.onNodeWithText("Name").performTextInput("a.txt")
        compose.onNodeWithText("Create").performClick()
        compose.onNodeWithContentDescription("New file or folder").performClick()
        compose.onNodeWithText("New folder").performClick()
        compose.onNodeWithText("Name").performTextInput("sub")
        compose.onNodeWithText("Create").performClick()
        assertEquals(listOf("file:files/a.txt", "folder:files/sub"), made)
    }

    @Test fun theSortMenuShowsTheKeyAsARadioAndTheOthersAsBoxes() {
        show()
        compose.onNodeWithContentDescription("Sort files").performClick()
        compose.onNodeWithText("Name").assertIsSelected()
        compose.onNodeWithText("Reverse order").assertIsOff()
        compose.onNodeWithText("Folders first").assertIsOn()

        compose.onNodeWithText("Size").performClick()
        compose.onNodeWithText("Reverse order").performClick()
        compose.onNodeWithText("Folders first").performClick()

        assertEquals(FileSort(FileSort.Key.SIZE, reverse = true, foldersFirst = false), sort)
    }
}
