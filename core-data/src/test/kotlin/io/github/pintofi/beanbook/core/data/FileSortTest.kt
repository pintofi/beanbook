package io.github.pintofi.beanbook.core.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileSortTest {
    @get:Rule val tmp = TemporaryFolder()

    private val rows = listOf(
        FolderEntry("b.txt", "b.txt", false, 30, 100),
        FolderEntry("A.txt", "A.txt", false, 10, 300),
        FolderEntry("docs", "docs", true, 0, 200),
        FolderEntry("c.txt", "c.txt", false, 20, 200),
    )

    private fun names(sort: FileSort) = sort.apply(rows).map { it.name }

    @Test fun `the default is folders first, then by name ignoring case`() {
        assertEquals(listOf("docs", "A.txt", "b.txt", "c.txt"), names(FileSort()))
    }

    @Test fun `date and size sort the files and reverse flips them`() {
        assertEquals(listOf("docs", "b.txt", "c.txt", "A.txt"), names(FileSort(FileSort.Key.DATE)))
        assertEquals(listOf("docs", "b.txt", "c.txt", "A.txt"), names(FileSort(FileSort.Key.SIZE, reverse = true)))
    }

    @Test fun `folders can be mixed in`() {
        assertEquals(listOf("A.txt", "b.txt", "c.txt", "docs"), names(FileSort(foldersFirst = false)))
    }

    @Test fun `the choice survives a restart, and a damaged file gives the default`() {
        val store = FileSort.Store(File(tmp.root, "state/files-sort"))
        val chosen = FileSort(FileSort.Key.SIZE, reverse = true, foldersFirst = false)
        store.write(chosen)
        assertEquals(chosen, store.read())
        File(tmp.root, "state/files-sort").writeText("garbage")
        assertEquals(FileSort(), store.read())
    }
}
