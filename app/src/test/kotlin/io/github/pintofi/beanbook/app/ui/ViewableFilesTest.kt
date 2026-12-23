package io.github.pintofi.beanbook.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewableFilesTest {
    @Test fun `pdfs and common pictures open in the viewer, whatever the case`() {
        listOf("a.pdf", "scan.PDF", "x.jpg", "x.JPEG", "p.png", "w.webp").forEach { assertTrue(it, isViewable(it)) }
    }

    @Test fun `other files and names without an extension do not`() {
        listOf("notes.txt", "data.csv", "pdf", "archive.zip", "a.pdf.bak").forEach { assertFalse(it, isViewable(it)) }
    }
}
